#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <getopt.h>
#include <math.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

#define PAL_LIB_PATH "/vendor/lib64/libpalclient.so"
#define PAL_STREAM_VOICE_CALL_MUSIC 7
#define PAL_AUDIO_OUTPUT 1
#define PAL_AUDIO_FMT_PCM_S16_LE 1

#pragma pack(push, 1)
struct pal_channel_info {
    uint16_t channels;
    uint8_t ch_map[64];
};

struct pal_media_config {
    uint32_t sample_rate;
    uint32_t bit_width;
    uint32_t aud_fmt_id;
    struct pal_channel_info ch_info;
    uint16_t pad;
};

struct pal_stream_attributes {
    uint32_t type;
    uint8_t info[0x2c];
    uint32_t flags;
    uint32_t direction;
    struct pal_media_config in_media_config;
    struct pal_media_config out_media_config;
};

struct pal_buffer {
    uint8_t *buffer;
    size_t size;
    size_t offset;
    struct timespec *ts;
    uint32_t flags;
    uint32_t pad;
    size_t metadata_size;
    uint8_t *metadata;
    int32_t alloc_handle;
    uint32_t alloc_size;
    uint32_t alloc_offset;
    uint32_t pad2;
};

struct pal_volume_data {
    uint32_t no_of_volpair;
    struct {
        uint32_t channel_mask;
        float vol;
    } volume_pair[2];
};
#pragma pack(pop)

typedef int (*fn_pal_init)(void);
typedef void (*fn_pal_deinit)(void);
typedef int (*fn_pal_stream_open)(struct pal_stream_attributes *, uint32_t,
                                  void *, uint32_t, void *, void *, uint64_t,
                                  uint64_t **);
typedef int (*fn_pal_stream_start)(uint64_t *);
typedef ssize_t (*fn_pal_stream_write)(uint64_t *, struct pal_buffer *);
typedef int (*fn_pal_stream_set_volume)(uint64_t *, struct pal_volume_data *);
typedef int (*fn_pal_stream_stop)(uint64_t *);
typedef int (*fn_pal_stream_close)(uint64_t *);

static volatile sig_atomic_t g_stop = 0;

static void on_signal(int sig) {
    (void)sig;
    g_stop = 1;
}

static uint16_t read_le16(const uint8_t *p) {
    return (uint16_t)p[0] | ((uint16_t)p[1] << 8);
}

static uint32_t read_le32(const uint8_t *p) {
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) |
           ((uint32_t)p[3] << 24);
}

struct wav_info {
    uint32_t sample_rate;
    uint16_t channels;
    uint16_t bits_per_sample;
    uint32_t data_size;
    long data_offset;
};

/* Parse a RIFF/WAVE stream up to the start of its 'data' chunk. */
static int parse_wav_header(FILE *fp, struct wav_info *out) {
    uint8_t hdr[12];
    if (fread(hdr, 1, 12, fp) != 12) return -1;
    if (memcmp(hdr, "RIFF", 4) != 0 || memcmp(hdr + 8, "WAVE", 4) != 0) {
        fprintf(stderr, "Error: input is not a valid RIFF/WAVE file (use --raw for raw PCM)\n");
        return -1;
    }

    int have_fmt = 0;
    uint16_t audio_fmt = 0;
    memset(out, 0, sizeof(*out));

    while (1) {
        uint8_t chdr[8];
        if (fread(chdr, 1, 8, fp) != 8) {
            fprintf(stderr, "Error: unexpected EOF while scanning WAV chunks\n");
            return -1;
        }
        uint32_t sz = read_le32(chdr + 4);
        if (memcmp(chdr, "fmt ", 4) == 0) {
            if (sz < 16 || sz > 1024) {
                fprintf(stderr, "Error: invalid WAV fmt chunk size (%u)\n", sz);
                return -1;
            }
            uint8_t fmt[1024];
            if (fread(fmt, 1, sz, fp) != sz) return -1;
            audio_fmt = read_le16(fmt + 0);
            out->channels = read_le16(fmt + 2);
            out->sample_rate = read_le32(fmt + 4);
            out->bits_per_sample = read_le16(fmt + 14);
            if (sz & 1) (void)fgetc(fp);
            have_fmt = 1;
        } else if (memcmp(chdr, "data", 4) == 0) {
            if (!have_fmt) {
                fprintf(stderr, "Error: WAV 'data' chunk appeared before 'fmt '\n");
                return -1;
            }
            if (audio_fmt != 1 || out->bits_per_sample != 16 ||
                (out->channels != 1 && out->channels != 2)) {
                fprintf(stderr,
                        "Error: unsupported WAV format (fmt=%u, ch=%u, bits=%u); "
                        "need uncompressed 16-bit PCM mono/stereo (1/2 ch).\n",
                        audio_fmt, out->channels, out->bits_per_sample);
                return -1;
            }
            out->data_size = sz;
            out->data_offset = ftell(fp);
            return 0;
        } else {
            long skip = (long)sz + (sz & 1);
            if (fseek(fp, skip, SEEK_CUR) != 0) {
                /* Support non-seekable streams (stdin) when skipping unknown chunks. */
                for (long i = 0; i < skip; i++) {
                    if (fgetc(fp) == EOF) return -1;
                }
            }
        }
    }
}

static size_t read_exact(FILE *fp, uint8_t *buf, size_t max_bytes) {
    size_t total = 0;
    while (total < max_bytes && !g_stop) {
        size_t n = fread(buf + total, 1, max_bytes - total, fp);
        if (n > 0) {
            total += n;
        } else {
            if (ferror(fp) && errno == EINTR) {
                clearerr(fp);
                continue;
            }
            break;
        }
    }
    return total;
}

static void fill_media_cfg(struct pal_media_config *c, uint32_t sr, uint16_t ch) {
    memset(c, 0, sizeof(*c));
    c->sample_rate = sr;
    c->bit_width = 16;
    c->aud_fmt_id = PAL_AUDIO_FMT_PCM_S16_LE;
    c->ch_info.channels = ch;
    c->ch_info.ch_map[0] = 1; /* PAL_CHMAP_CHANNEL_FL */
    if (ch > 1) c->ch_info.ch_map[1] = 2; /* PAL_CHMAP_CHANNEL_FR */
}

static void print_usage(const char *prog) {
    fprintf(stderr,
            "Usage:\n"
            "  %s [options] <file.wav | ->\n"
            "  %s --tone <hz> [options]\n\n"
            "Injects audio into Qualcomm PAL_STREAM_VOICE_CALL_MUSIC (Incall_Music TX/uplink).\n"
            "Must run as root (su).\n\n"
            "Options:\n"
            "  --raw               Treat input as raw signed 16-bit LE PCM (no WAV header)\n"
            "  -r, --rate <hz>     Sample rate for --raw or --tone (default: 48000)\n"
            "  -c, --channels <n>  Channels for --raw, 1 or 2 (default: 1)\n"
            "  -v, --volume <f>    Stream gain 0.0..1.0 (default: 1.0)\n"
            "  -l, --loop <n>      Loop playback N times, 0 = infinite (file input only; default: 1)\n"
            "  --chunk-ms <ms>     Write chunk duration in ms, 10..200 (default: 20)\n"
            "  --tone <hz>         Play a generated sine tone instead of reading a file\n"
            "  -d, --duration <s>  Duration in seconds for --tone, 0 = infinite (default: 3.0)\n"
            "  -q, --quiet         Suppress progress logs\n"
            "  -h, --help          Show this help\n",
            prog, prog);
}

int main(int argc, char **argv) {
    int is_raw = 0;
    uint32_t raw_rate = 48000;
    uint16_t raw_ch = 1;
    float volume = 1.0f;
    long loops = 1;
    uint32_t chunk_ms = 20;
    double tone_hz = 0.0;
    double tone_dur = 3.0;
    int quiet = 0;

    static const struct option long_opts[] = {
        {"raw", no_argument, NULL, 'R'},
        {"rate", required_argument, NULL, 'r'},
        {"channels", required_argument, NULL, 'c'},
        {"volume", required_argument, NULL, 'v'},
        {"loop", required_argument, NULL, 'l'},
        {"chunk-ms", required_argument, NULL, 'M'},
        {"tone", required_argument, NULL, 'T'},
        {"duration", required_argument, NULL, 'd'},
        {"quiet", no_argument, NULL, 'q'},
        {"help", no_argument, NULL, 'h'},
        {NULL, 0, NULL, 0},
    };

    int opt;
    while ((opt = getopt_long(argc, argv, "r:c:v:l:d:qh", long_opts, NULL)) != -1) {
        switch (opt) {
        case 'R': is_raw = 1; break;
        case 'r': raw_rate = (uint32_t)strtoul(optarg, NULL, 10); break;
        case 'c': raw_ch = (uint16_t)atoi(optarg); break;
        case 'v': volume = strtof(optarg, NULL); break;
        case 'l': loops = strtol(optarg, NULL, 10); break;
        case 'M': chunk_ms = (uint32_t)strtoul(optarg, NULL, 10); break;
        case 'T': tone_hz = strtod(optarg, NULL); break;
        case 'd': tone_dur = strtod(optarg, NULL); break;
        case 'q': quiet = 1; break;
        case 'h': print_usage(argv[0]); return 0;
        default: print_usage(argv[0]); return 2;
        }
    }

    if (volume < 0.0f) volume = 0.0f;
    if (volume > 1.0f) volume = 1.0f;
    if (chunk_ms < 10 || chunk_ms > 200) {
        fprintf(stderr, "Error: --chunk-ms must be between 10 and 200\n");
        return 2;
    }

    const char *input_path = (optind < argc) ? argv[optind] : NULL;
    if (tone_hz <= 0.0 && !input_path) {
        print_usage(argv[0]);
        return 2;
    }
    if (tone_hz > 0.0 && input_path) {
        fprintf(stderr, "Error: cannot combine --tone with an input file\n");
        return 2;
    }

    if (getuid() != 0 && geteuid() != 0) {
        fprintf(stderr, "Error: must run as root (e.g. su -c \"%s ...\")\n", argv[0]);
        return 1;
    }

    /*
     * Binaries outside /data/local/tmp need /vendor/lib64 in LD_LIBRARY_PATH at exec time
     * so Bionic permits dlopen("/vendor/lib64/libpalclient.so") without linker namespace errors.
     */
    const char *old_ld = getenv("LD_LIBRARY_PATH");
    if (!getenv("UPLINK_REEXEC") && (!old_ld || !strstr(old_ld, "/vendor/lib64"))) {
        size_t len = strlen("/vendor/lib64") + (old_ld ? strlen(old_ld) + 2 : 1);
        char *new_ld = malloc(len);
        if (new_ld) {
            if (old_ld && old_ld[0]) {
                snprintf(new_ld, len, "/vendor/lib64:%s", old_ld);
            } else {
                snprintf(new_ld, len, "/vendor/lib64");
            }
            setenv("LD_LIBRARY_PATH", new_ld, 1);
            setenv("UPLINK_REEXEC", "1", 1);
            execv("/proc/self/exe", argv);
            free(new_ld);
        }
    }

    int devnull = open("/dev/null", O_RDONLY);
    if (devnull < 0) {
        fprintf(stderr, "Error: open(/dev/null): %s\n", strerror(errno));
        return 1;
    }

    void *lib = dlopen(PAL_LIB_PATH, RTLD_NOW);
    if (!lib) {
        fprintf(stderr, "Error: dlopen(%s) failed: %s\n", PAL_LIB_PATH, dlerror());
        close(devnull);
        return 1;
    }

    FILE *fp = NULL;
    int is_stdin = 0;
    struct wav_info wav = {0};
    uint32_t sr = raw_rate;
    uint16_t ch = raw_ch;

    if (tone_hz > 0.0) {
        ch = 1;
        if (sr < 8000 || sr > 192000) {
            fprintf(stderr, "Error: invalid sample rate %u\n", sr);
            dlclose(lib);
            close(devnull);
            return 2;
        }
    } else {
        is_stdin = (strcmp(input_path, "-") == 0);
        fp = is_stdin ? stdin : fopen(input_path, "rb");
        if (!fp) {
            fprintf(stderr, "Error: cannot open '%s': %s\n", input_path, strerror(errno));
            dlclose(lib);
            close(devnull);
            return 1;
        }
        if (is_raw) {
            if (ch != 1 && ch != 2) {
                fprintf(stderr, "Error: --channels must be 1 or 2\n");
                dlclose(lib);
                close(devnull);
                if (!is_stdin) fclose(fp);
                return 2;
            }
        } else {
            if (parse_wav_header(fp, &wav) != 0) {
                dlclose(lib);
                close(devnull);
                if (!is_stdin) fclose(fp);
                return 1;
            }
            sr = wav.sample_rate;
            ch = wav.channels;
        }
        if (loops != 1 && is_stdin) {
            fprintf(stderr, "Error: --loop cannot be used with stdin ('-')\n");
            dlclose(lib);
            close(devnull);
            return 2;
        }
    }

    fn_pal_init p_init = (fn_pal_init)dlsym(lib, "pal_init");
    fn_pal_deinit p_deinit = (fn_pal_deinit)dlsym(lib, "pal_deinit");
    fn_pal_stream_open p_open = (fn_pal_stream_open)dlsym(lib, "pal_stream_open");
    fn_pal_stream_start p_start = (fn_pal_stream_start)dlsym(lib, "pal_stream_start");
    fn_pal_stream_write p_write = (fn_pal_stream_write)dlsym(lib, "pal_stream_write");
    fn_pal_stream_set_volume p_vol =
        (fn_pal_stream_set_volume)dlsym(lib, "pal_stream_set_volume");
    fn_pal_stream_stop p_stop = (fn_pal_stream_stop)dlsym(lib, "pal_stream_stop");
    fn_pal_stream_close p_close = (fn_pal_stream_close)dlsym(lib, "pal_stream_close");

    if (!p_init || !p_open || !p_start || !p_write || !p_stop || !p_close) {
        fprintf(stderr, "Error: failed to resolve required PAL symbols from %s\n", PAL_LIB_PATH);
        dlclose(lib);
        close(devnull);
        if (fp && !is_stdin) fclose(fp);
        return 1;
    }

    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_handler = on_signal;
    sigaction(SIGINT, &sa, NULL);
    sigaction(SIGTERM, &sa, NULL);

    int rc = p_init();
    if (rc != 0) {
        fprintf(stderr,
                "Error: pal_init() failed (%d). Check root/SELinux access to IPAL.\n",
                rc);
        dlclose(lib);
        close(devnull);
        if (fp && !is_stdin) fclose(fp);
        return 1;
    }

    struct pal_stream_attributes attr;
    memset(&attr, 0, sizeof(attr));
    attr.type = PAL_STREAM_VOICE_CALL_MUSIC;
    attr.direction = PAL_AUDIO_OUTPUT;
    fill_media_cfg(&attr.in_media_config, sr, ch);
    fill_media_cfg(&attr.out_media_config, sr, ch);

    uint64_t *stream = NULL;
    rc = p_open(&attr, 0, NULL, 0, NULL, NULL, 0, &stream);
    if (rc != 0 || !stream) {
        fprintf(stderr, "Error: pal_stream_open(VOICE_CALL_MUSIC, %uHz, %uch) failed: %d\n",
                sr, ch, rc);
        if (p_deinit) p_deinit();
        dlclose(lib);
        close(devnull);
        if (fp && !is_stdin) fclose(fp);
        return 1;
    }

    if (p_vol) {
        struct pal_volume_data vd;
        memset(&vd, 0, sizeof(vd));
        vd.no_of_volpair = (ch == 2) ? 2 : 1;
        vd.volume_pair[0].channel_mask = 1;
        vd.volume_pair[0].vol = volume;
        if (ch == 2) {
            vd.volume_pair[1].channel_mask = 2;
            vd.volume_pair[1].vol = volume;
        }
        p_vol(stream, &vd);
    }

    rc = p_start(stream);
    if (rc != 0) {
        fprintf(stderr, "Error: pal_stream_start() failed: %d\n", rc);
        p_close(stream);
        if (p_deinit) p_deinit();
        dlclose(lib);
        close(devnull);
        if (fp && !is_stdin) fclose(fp);
        return 1;
    }

    size_t chunk_frames = ((size_t)sr * chunk_ms) / 1000;
    size_t frame_bytes = (size_t)ch * 2;
    size_t chunk_bytes = chunk_frames * frame_bytes;
    uint8_t *pcm = malloc(chunk_bytes);
    if (!pcm) {
        fprintf(stderr, "Error: out of memory\n");
        p_stop(stream);
        p_close(stream);
        if (p_deinit) p_deinit();
        dlclose(lib);
        close(devnull);
        if (fp && !is_stdin) fclose(fp);
        return 1;
    }

    if (!quiet) {
        if (tone_hz > 0.0) {
            fprintf(stderr, "Injecting %.1f Hz tone (%u Hz, %uch, vol=%.2f, chunk=%ums)...\n",
                    tone_hz, sr, ch, volume, chunk_ms);
        } else {
            fprintf(stderr, "Injecting %s (%s, %u Hz, %uch, vol=%.2f, chunk=%ums)...\n",
                    is_stdin ? "<stdin>" : input_path, is_raw ? "raw s16le" : "wav",
                    sr, ch, volume, chunk_ms);
        }
    }

    uint64_t total_bytes_written = 0;
    int write_err = 0;

    if (tone_hz > 0.0) {
        uint64_t max_frames = (tone_dur > 0.0) ? (uint64_t)(tone_dur * sr) : UINT64_MAX;
        uint64_t phase = 0;
        int16_t *samples = (int16_t *)pcm;
        while (phase < max_frames && !g_stop) {
            size_t todo = chunk_frames;
            if (max_frames != UINT64_MAX && phase + todo > max_frames) {
                todo = (size_t)(max_frames - phase);
            }
            for (size_t i = 0; i < todo; i++, phase++) {
                samples[i] = (int16_t)(sin(2.0 * M_PI * tone_hz * (double)phase / sr) * 16000.0);
            }
            if (todo < chunk_frames) {
                memset(samples + todo, 0, (chunk_frames - todo) * sizeof(int16_t));
            }
            struct pal_buffer buf;
            memset(&buf, 0, sizeof(buf));
            buf.buffer = pcm;
            buf.size = todo * frame_bytes;
            buf.alloc_handle = devnull;
            ssize_t w = p_write(stream, &buf);
            if (w <= 0) {
                fprintf(stderr, "Error: pal_stream_write failed: %zd\n", w);
                write_err = 1;
                break;
            }
            total_bytes_written += (uint64_t)w;
        }
    } else {
        long iter = 0;
        while (!g_stop && (loops == 0 || iter < loops)) {
            if (iter > 0) {
                long seek_to = is_raw ? 0L : wav.data_offset;
                if (fseek(fp, seek_to, SEEK_SET) != 0) {
                    fprintf(stderr, "Error: fseek failed during loop: %s\n", strerror(errno));
                    write_err = 1;
                    break;
                }
            }
            uint64_t remaining = (!is_raw && wav.data_size > 0) ? wav.data_size : UINT64_MAX;
            while (!g_stop && remaining > 0) {
                size_t want = chunk_bytes;
                if (remaining < want) want = (size_t)remaining;
                size_t got = read_exact(fp, pcm, want);
                if (got == 0) break;
                if (remaining != UINT64_MAX) remaining -= got;
                /* Ensure complete PCM frames. */
                got -= (got % frame_bytes);
                if (got == 0) break;

                size_t offset = 0;
                while (offset < got && !g_stop) {
                    struct pal_buffer buf;
                    memset(&buf, 0, sizeof(buf));
                    buf.buffer = pcm + offset;
                    buf.size = got - offset;
                    buf.alloc_handle = devnull;
                    ssize_t w = p_write(stream, &buf);
                    if (w <= 0) {
                        fprintf(stderr, "Error: pal_stream_write failed: %zd\n", w);
                        write_err = 1;
                        break;
                    }
                    offset += (size_t)w;
                    total_bytes_written += (uint64_t)w;
                }
                if (write_err) break;
            }
            if (write_err) break;
            iter++;
        }
    }

    p_stop(stream);
    p_close(stream);
    if (p_deinit) p_deinit();

    if (!quiet) {
        double secs = (double)total_bytes_written / (double)(sr * frame_bytes);
        fprintf(stderr, "Done: wrote %llu bytes (%.2fs).\n",
                (unsigned long long)total_bytes_written, secs);
    }

    free(pcm);
    dlclose(lib);
    close(devnull);
    if (fp && !is_stdin) fclose(fp);
    return write_err ? 1 : 0;
}
