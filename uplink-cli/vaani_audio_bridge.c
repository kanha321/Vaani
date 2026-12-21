// allow-large-file (reason: cohesive PAL full-duplex bridge, TX/RX test modes, 48k->16k RX decimation, and socket framing)
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <getopt.h>
#include <pthread.h>
#include <signal.h>
#include <stdarg.h>
#include <stdatomic.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/system_properties.h>
#include <sys/un.h>
#include <unistd.h>
#include <time.h>
#include "realme_xt_audio.h"

#define PAL_LIB_PATH "/vendor/lib64/libpalclient.so"
#define PAL_STREAM_VOICE_CALL_MUSIC 7
#define PAL_STREAM_VOICE_CALL_RECORD 11
#define PAL_AUDIO_OUTPUT 1
#define PAL_AUDIO_INPUT 2
#define PAL_AUDIO_FMT_PCM_S16_LE 1
#define REC_DIR_DL_ONLY 2
#define REC_DIR_UL_DL_MONO 3

#define TX_SR 48000
#define TX_CHUNK_BYTES ((TX_SR / 50) * 2)              /* 20ms @ 48k mono S16_LE = 1920B */
#define RX_HW_SR 48000                                 /* taro PAL VOICE_CALL_RECORD requires 48kHz */
#define RX_HW_CHUNK_BYTES ((RX_HW_SR / 50) * 2)        /* 20ms @ 48k mono = 1920B */
#define RX_OUT_CHUNK_BYTES (((RX_HW_SR / 3) / 50) * 2) /* 20ms @ 16k mono = 640B */
#define TX_RING_CAP (TX_SR * 2 * 8)

#define MSG_TX_PCM 0x01
#define MSG_RX_PCM 0x02
#define MSG_FLUSH  0x03
#define MSG_STOP   0x04
#define MSG_ERROR  0x05
#define MSG_READY  0x06
#define MSG_READY_LEGACY_MUTE 0x0a
#define MSG_SET_LEGACY_MUTE 0x08
#define MSG_LEGACY_MUTE_STATE 0x09

#define MODE_DUPLEX 0
#define MODE_TX     1
#define MODE_RX     2

#pragma pack(push, 1)
struct pal_channel_info { uint16_t channels; uint8_t ch_map[64]; };
struct pal_media_config {
    uint32_t sample_rate, bit_width, aud_fmt_id;
    struct pal_channel_info ch_info;
    uint16_t pad;
};
struct pal_stream_attributes {
    uint32_t type;
    uint8_t info[0x2c];
    uint32_t flags, direction;
    struct pal_media_config in_media_config, out_media_config;
};
struct pal_buffer {
    uint8_t *buffer;
    size_t size, offset;
    struct timespec *ts;
    uint32_t flags, pad;
    size_t metadata_size;
    uint8_t *metadata;
    int32_t alloc_handle;
    uint32_t alloc_size, alloc_offset, pad2;
};
struct pal_volume_data {
    uint32_t no_of_volpair;
    struct { uint32_t channel_mask; float vol; } volume_pair[2];
};
#pragma pack(pop)

typedef int (*fn_pal_init)(void);
typedef void (*fn_pal_deinit)(void);
typedef int (*fn_pal_stream_open)(struct pal_stream_attributes *, uint32_t, void *, uint32_t, void *, void *, uint64_t, uint64_t **);
typedef int (*fn_pal_stream_start)(uint64_t *);
typedef ssize_t (*fn_pal_stream_write)(uint64_t *, struct pal_buffer *);
typedef ssize_t (*fn_pal_stream_read)(uint64_t *, struct pal_buffer *);
typedef int (*fn_pal_stream_set_volume)(uint64_t *, struct pal_volume_data *);
typedef int (*fn_pal_stream_stop)(uint64_t *);
typedef int (*fn_pal_stream_close)(uint64_t *);
typedef int (*fn_android_log)(int, const char *, const char *, ...);

static fn_pal_init p_init;
static fn_pal_deinit p_deinit;
static fn_pal_stream_open p_open;
static fn_pal_stream_start p_start;
static fn_pal_stream_write p_write;
static fn_pal_stream_read p_read;
static fn_pal_stream_set_volume p_vol;
static fn_pal_stream_stop p_stop;
static fn_pal_stream_close p_close;
static fn_android_log p_alog;

static volatile sig_atomic_t g_stop = 0;
static atomic_int g_tx_done = 1;
static atomic_int g_rx_done = 1;
static int g_rec_dir = REC_DIR_DL_ONLY;
static int g_xt;
static int g_devnull = -1;
static int g_sock = -1;
static pthread_mutex_t g_sock_mu = PTHREAD_MUTEX_INITIALIZER;

static void vlog(int prio, const char *fmt, ...) {
    char msg[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(msg, sizeof(msg), fmt, ap);
    va_end(ap);
    fprintf(stderr, "%s\n", msg);
    if (p_alog) p_alog(prio, "VaaniBridge", "%s", msg);
}

static long long monotonic_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (long long)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}

static void on_sig(int sig) { (void)sig; g_stop = 1; }

static void fill_cfg(struct pal_media_config *c, uint32_t sr) {
    memset(c, 0, sizeof(*c));
    c->sample_rate = sr;
    c->bit_width = 16;
    c->aud_fmt_id = PAL_AUDIO_FMT_PCM_S16_LE;
    c->ch_info.channels = 1;
    c->ch_info.ch_map[0] = 1;
}

static pthread_mutex_t g_rb_mu = PTHREAD_MUTEX_INITIALIZER;
static uint8_t g_rb[TX_RING_CAP];
static size_t g_rb_head = 0, g_rb_tail = 0, g_rb_count = 0;

static void rb_flush(void) {
    pthread_mutex_lock(&g_rb_mu);
    g_rb_head = g_rb_tail = g_rb_count = 0;
    pthread_mutex_unlock(&g_rb_mu);
}

static void rb_push(const uint8_t *data, size_t len) {
    pthread_mutex_lock(&g_rb_mu);
    if (len >= TX_RING_CAP) {
        data += (len - TX_RING_CAP);
        len = TX_RING_CAP;
        g_rb_head = g_rb_tail = g_rb_count = 0;
    } else if (g_rb_count + len > TX_RING_CAP) {
        size_t drop = (g_rb_count + len) - TX_RING_CAP;
        g_rb_head = (g_rb_head + drop) % TX_RING_CAP;
        g_rb_count -= drop;
    }
    size_t first = TX_RING_CAP - g_rb_tail;
    if (first > len) first = len;
    memcpy(g_rb + g_rb_tail, data, first);
    if (len > first) memcpy(g_rb, data + first, len - first);
    g_rb_tail = (g_rb_tail + len) % TX_RING_CAP;
    g_rb_count += len;
    pthread_mutex_unlock(&g_rb_mu);
}

static size_t rb_pop_or_silence(uint8_t *out, size_t len) {
    pthread_mutex_lock(&g_rb_mu);
    size_t take = (g_rb_count < len) ? g_rb_count : len;
    if (take > 0) {
        size_t first = TX_RING_CAP - g_rb_head;
        if (first > take) first = take;
        memcpy(out, g_rb + g_rb_head, first);
        if (take > first) memcpy(out + first, g_rb, take - first);
        g_rb_head = (g_rb_head + take) % TX_RING_CAP;
        g_rb_count -= take;
    }
    size_t remaining = g_rb_count;
    pthread_mutex_unlock(&g_rb_mu);
    if (take < len) memset(out + take, 0, len - take);
    return remaining;
}

static int read_all(int fd, uint8_t *buf, size_t len) {
    size_t off = 0;
    while (off < len && !g_stop) {
        ssize_t r = read(fd, buf + off, len - off);
        if (r > 0) off += (size_t)r;
        else if (r == 0 || errno != EINTR) return -1;
    }
    return (off == len) ? 0 : -1;
}

static int write_all_raw(int fd, const uint8_t *buf, size_t len) {
    size_t off = 0;
    while (off < len) {
        ssize_t w = write(fd, buf + off, len - off);
        if (w > 0) off += (size_t)w;
        else if (!(w < 0 && errno == EINTR)) return -1;
    }
    return 0;
}

static int send_frame(int fd, uint8_t type, const uint8_t *payload, uint32_t len) {
    if (fd < 0) return -1;
    uint8_t hdr[5] = {
        type,
        (uint8_t)(len & 0xff),
        (uint8_t)((len >> 8) & 0xff),
        (uint8_t)((len >> 16) & 0xff),
        (uint8_t)((len >> 24) & 0xff)
    };
    pthread_mutex_lock(&g_sock_mu);
    int rc = write_all_raw(fd, hdr, 5);
    if (rc == 0 && len > 0) rc = write_all_raw(fd, payload, len);
    pthread_mutex_unlock(&g_sock_mu);
    return rc;
}

static void fail_with_error(const char *msg) {
    vlog(5, "%s", msg);
    if (!g_stop && g_sock >= 0) {
        send_frame(g_sock, MSG_ERROR, (const uint8_t *)msg, (uint32_t)strlen(msg));
    }
    g_stop = 1;
    if (g_sock >= 0) shutdown(g_sock, SHUT_RDWR);
}

static uint32_t downsample_48k_to_16k(const int16_t *in48, uint32_t n48, int16_t *out16) {
    uint32_t n16 = n48 / 3;
    for (uint32_t i = 0; i < n16; i++) {
        int32_t sum = (int32_t)in48[i * 3] + (int32_t)in48[i * 3 + 1] + (int32_t)in48[i * 3 + 2];
        out16[i] = (int16_t)(sum / 3);
    }
    return n16;
}

static void *tx_worker(void *arg) {
    struct xt_stream *xt = arg;
    struct pal_stream_attributes attr;
    memset(&attr, 0, sizeof(attr));
    attr.type = PAL_STREAM_VOICE_CALL_MUSIC;
    attr.direction = PAL_AUDIO_OUTPUT;
    fill_cfg(&attr.in_media_config, TX_SR);
    fill_cfg(&attr.out_media_config, TX_SR);

    uint64_t *st = NULL;
    int rc = g_xt ? 0 : p_open(&attr, 0, NULL, 0, NULL, NULL, 0, &st);
    if (!g_xt && (rc != 0 || !st)) {
        char msg[160];
        snprintf(msg, sizeof(msg), "Uplink open failed (VOICE_CALL_MUSIC rc=%d): is a cellular call active?", rc);
        fail_with_error(msg); g_tx_done = 1; return NULL;
    }
    if (!g_xt && p_vol) {
        struct pal_volume_data vd = { .no_of_volpair = 1, .volume_pair = { { 1, 1.0f }, { 0, 0.0f } } };
        p_vol(st, &vd);
    }
    if (!g_xt && (rc = p_start(st)) != 0) {
        p_close(st);
        char msg[128];
        snprintf(msg, sizeof(msg), "Uplink start failed (VOICE_CALL_MUSIC rc=%d)", rc);
        fail_with_error(msg); g_tx_done = 1; return NULL;
    }
    vlog(4, "tx_worker: %s started (48kHz)", g_xt ? "Realme XT MultiMedia9" : "VOICE_CALL_MUSIC");

    uint8_t pcm[TX_CHUNK_BYTES];
    uint64_t chunks = 0;
    unsigned quiet_frames = 20;
    while (!g_stop) {
        size_t queued = rb_pop_or_silence(pcm, sizeof(pcm));
        int audible = 0;
        for (size_t i = 0; i + 1 < sizeof(pcm); i += 2) {
            int sample = (int16_t)((uint16_t)pcm[i] | ((uint16_t)pcm[i + 1] << 8));
            if (abs(sample) > 128) { audible = 1; break; }
        }
        long long write_ms = monotonic_ms();
        size_t off = 0;
        while (off < sizeof(pcm) && !g_stop) {
            struct pal_buffer buf;
            memset(&buf, 0, sizeof(buf));
            buf.buffer = pcm + off;
            buf.size = sizeof(pcm) - off;
            buf.alloc_handle = g_devnull;
            size_t bytes = buf.size;
            if (g_xt && bytes > 480) bytes = 480;
            ssize_t w = g_xt ? xt_audio_transfer(xt, buf.buffer, bytes) : p_write(st, &buf);
            if (w <= 0) {
                if (!g_stop) fail_with_error("Uplink write ended unexpectedly");
                break;
            }
            off += (size_t)w;
        }
        if (audible && quiet_frames >= 8 && off == sizeof(pcm))
            vlog(4, "uplinkOnset monotonicMs=%lld queueMs=%zu", write_ms, queued / 96);
        quiet_frames = audible ? 0 : (quiet_frames < 20 ? quiet_frames + 1 : 20);
        if (chunks == 0) vlog(4, "tx_worker: first TX chunk written");
        chunks++;
    }
    if (!g_xt) { p_stop(st); p_close(st); }
    vlog(4, "tx_worker: stopped chunks=%llu", (unsigned long long)chunks);
    g_tx_done = 1;
    return NULL;
}

static void *rx_worker(void *arg) {
    struct xt_stream *xt = arg;
    struct pal_stream_attributes attr;
    memset(&attr, 0, sizeof(attr));
    attr.type = PAL_STREAM_VOICE_CALL_RECORD;
    attr.direction = PAL_AUDIO_INPUT;
    *(uint32_t *)(attr.info + 0x14) = (uint32_t)g_rec_dir;
    fill_cfg(&attr.in_media_config, RX_HW_SR);
    fill_cfg(&attr.out_media_config, RX_HW_SR);

    uint64_t *st = NULL;
    int rc = g_xt ? 0 : p_open(&attr, 0, NULL, 0, NULL, NULL, 0, &st);
    if (!g_xt && (rc != 0 || !st)) {
        char msg[220];
        if (rc == -22) {
            snprintf(msg, sizeof(msg), "Downlink blocked (rc=-22): another call recorder (such as BCR) holds VOICE_CALL_RECORD");
        } else {
            snprintf(msg, sizeof(msg), "Downlink open failed (VOICE_CALL_RECORD rc=%d)", rc);
        }
        fail_with_error(msg); g_rx_done = 1; return NULL;
    }
    if (!g_xt && (rc = p_start(st)) != 0) {
        p_close(st);
        char msg[128];
        snprintf(msg, sizeof(msg), "Downlink start failed (VOICE_CALL_RECORD rc=%d)", rc);
        fail_with_error(msg); g_rx_done = 1; return NULL;
    }
    vlog(4, "rx_worker: %s started (48kHz->16kHz rec_dir=%d)",
         g_xt ? "Realme XT MultiMedia1" : "VOICE_CALL_RECORD", g_rec_dir);

    uint8_t pcm48[RX_HW_CHUNK_BYTES];
    int16_t pcm16[RX_OUT_CHUNK_BYTES / 2];
    uint64_t chunks = 0;
    while (!g_stop) {
        struct pal_buffer buf;
        memset(&buf, 0, sizeof(buf));
        buf.buffer = pcm48;
        buf.size = sizeof(pcm48);
        buf.alloc_handle = g_devnull;
        ssize_t r = g_xt ? xt_audio_transfer(xt, buf.buffer, buf.size) : p_read(st, &buf);
        if (r <= 0) {
            if (!g_stop) fail_with_error("Downlink read ended unexpectedly");
            break;
        }
        uint32_t n16 = downsample_48k_to_16k((const int16_t *)pcm48, (uint32_t)(r / 2), pcm16);
        if (n16 > 0 && !g_stop && send_frame(g_sock, MSG_RX_PCM, (const uint8_t *)pcm16, n16 * 2) != 0) break;
        if (chunks == 0) vlog(4, "rx_worker: first RX chunk read r=%zd out16=%uB", r, n16 * 2);
        chunks++;
    }
    if (!g_xt) { p_stop(st); p_close(st); }
    vlog(4, "rx_worker: stopped chunks=%llu", (unsigned long long)chunks);
    g_rx_done = 1;
    return NULL;
}

static int connect_abstract_socket(const char *name) {
    int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) return -1;
    struct sockaddr_un addr;
    memset(&addr, 0, sizeof(addr));
    addr.sun_family = AF_UNIX;
    addr.sun_path[0] = '\0';
    size_t nlen = strlen(name);
    if (nlen == 0 || nlen >= sizeof(addr.sun_path) - 1) { close(fd); return -1; }
    memcpy(addr.sun_path + 1, name, nlen);
    socklen_t alen = (socklen_t)(offsetof(struct sockaddr_un, sun_path) + 1 + nlen);
    if (connect(fd, (struct sockaddr *)&addr, alen) != 0) { close(fd); return -1; }
    return fd;
}

int main(int argc, char **argv) {
    const char *sock_name = NULL;
    int mode = MODE_DUPLEX;
    int legacy_mute = 0;
    int check_only = 0;
    static const struct option opts[] = {
        {"socket", required_argument, NULL, 's'},
        {"mode", required_argument, NULL, 'm'},
        {"check", no_argument, NULL, 'c'},
        {NULL, 0, NULL, 0}
    };
    int opt;
    while ((opt = getopt_long(argc, argv, "s:m:c", opts, NULL)) != -1) {
        if (opt == 's') sock_name = optarg;
        else if (opt == 'c') check_only = 1;
        else if (opt == 'm') {
            if (strcmp(optarg, "tx") == 0) mode = MODE_TX;
            else if (strcmp(optarg, "rx") == 0) { mode = MODE_RX; g_rec_dir = REC_DIR_DL_ONLY; }
            else if (strcmp(optarg, "record") == 0) { mode = MODE_RX; g_rec_dir = REC_DIR_UL_DL_MONO; }
            else if (strcmp(optarg, "duplex-legacy-mute") == 0) legacy_mute = 1;
            else { mode = MODE_DUPLEX; g_rec_dir = REC_DIR_DL_ONLY; }
        } else return 2;
    }
    if (!sock_name && !check_only) return 2;
    if (getuid() != 0 && geteuid() != 0) { fprintf(stderr, "Error: must run as root\n"); return 1; }

    char device[PROP_VALUE_MAX] = {0};
    char platform[PROP_VALUE_MAX] = {0};
    __system_property_get("ro.product.device", device);
    __system_property_get("ro.board.platform", platform);
    g_xt = strcmp(device, "RMX1921") == 0 && strcmp(platform, "sdm710") == 0;
    if (legacy_mute && !g_xt) return 2;
    if (g_xt && check_only) return xt_audio_check() == 0 ? 0 : 1;
    const char *old_ld = getenv("LD_LIBRARY_PATH");
    if (!g_xt && !getenv("UPLINK_REEXEC") && (!old_ld || !strstr(old_ld, "/vendor/lib64"))) {
        size_t len = strlen("/vendor/lib64") + (old_ld ? strlen(old_ld) + 2 : 1);
        char *new_ld = malloc(len);
        if (new_ld) {
            if (old_ld && old_ld[0]) snprintf(new_ld, len, "/vendor/lib64:%s", old_ld);
            else snprintf(new_ld, len, "/vendor/lib64");
            setenv("LD_LIBRARY_PATH", new_ld, 1);
            setenv("UPLINK_REEXEC", "1", 1);
            execv("/proc/self/exe", argv);
            free(new_ld);
        }
    }

    void *loglib = dlopen("liblog.so", RTLD_NOW);
    if (loglib) p_alog = (fn_android_log)dlsym(loglib, "__android_log_print");
    signal(SIGPIPE, SIG_IGN);
    struct sigaction sa = { .sa_handler = on_sig };
    sigaction(SIGINT, &sa, NULL);
    sigaction(SIGTERM, &sa, NULL);

    g_devnull = open("/dev/null", O_RDONLY);
    void *lib = NULL;
    if (!g_xt) {
        lib = dlopen(PAL_LIB_PATH, RTLD_NOW);
        if (g_devnull < 0 || !lib) { vlog(6, "dlopen/devnull failed"); return 1; }

        p_init = dlsym(lib, "pal_init"); p_deinit = dlsym(lib, "pal_deinit");
        p_open = dlsym(lib, "pal_stream_open"); p_start = dlsym(lib, "pal_stream_start");
        p_write = dlsym(lib, "pal_stream_write"); p_read = dlsym(lib, "pal_stream_read");
        p_vol = dlsym(lib, "pal_stream_set_volume"); p_stop = dlsym(lib, "pal_stream_stop");
        p_close = dlsym(lib, "pal_stream_close");
        if (!p_init || !p_open || !p_start || !p_write || !p_read || !p_stop || !p_close || p_init() != 0) {
            vlog(6, "PAL init/dlsym failed"); return 1;
        }
    }
    if (check_only) {
        if (p_deinit) p_deinit();
        close(g_devnull);
        dlclose(lib);
        return 0;
    }

    g_sock = connect_abstract_socket(sock_name);
    if (g_sock < 0) { vlog(6, "connect(%s): %s", sock_name, strerror(errno)); return 1; }

    struct xt_stream *tx = NULL, *rx = NULL;
    if (g_xt) {
        if (mode != MODE_RX) tx = xt_audio_open(XT_TX);
        if (mode != MODE_TX && (mode == MODE_RX || tx))
            rx = xt_audio_open(g_rec_dir == REC_DIR_UL_DL_MONO ? XT_RECORD : XT_RX);
        if ((mode != MODE_RX && !tx) || (mode != MODE_TX && !rx)) {
            xt_audio_close(tx);
            xt_audio_close(rx);
            fail_with_error("Realme XT SIM 1 audio could not open. Close other call audio tools and try again.");
            return 1;
        }
        if (legacy_mute && xt_audio_set_microphone_muted(tx, 1) != 0) {
            xt_audio_close(tx);
            xt_audio_close(rx);
            fail_with_error("Realme XT legacy microphone mute could not be applied.");
            return 1;
        }
        if (legacy_mute) vlog(4, "Realme XT legacy microphone mute applied");
        uint8_t ready_frame = legacy_mute ? MSG_READY_LEGACY_MUTE : MSG_READY;
        if (send_frame(g_sock, ready_frame, NULL, 0) != 0) {
            xt_audio_close(tx);
            xt_audio_close(rx);
            return 1;
        }
    }
    pthread_t tx_th = 0, rx_th = 0;
    int tx_started = 0, rx_started = 0;
    if (mode != MODE_RX) {
        g_tx_done = 0;
        tx_started = pthread_create(&tx_th, NULL, tx_worker, tx) == 0;
        if (!tx_started) { g_tx_done = 1; fail_with_error("Could not start the uplink worker"); }
    }
    if (mode != MODE_TX && !g_stop) {
        g_rx_done = 0;
        rx_started = pthread_create(&rx_th, NULL, rx_worker, rx) == 0;
        if (!rx_started) { g_rx_done = 1; fail_with_error("Could not start the downlink worker"); }
    }

    uint8_t *rx_buf = malloc(128 * 1024);
    uint64_t tx_frames = 0;
    while (!g_stop && rx_buf) {
        uint8_t hdr[5];
        if (read_all(g_sock, hdr, 5) != 0) break;
        uint8_t type = hdr[0];
        uint32_t len = (uint32_t)hdr[1] | ((uint32_t)hdr[2] << 8) |
                       ((uint32_t)hdr[3] << 16) | ((uint32_t)hdr[4] << 24);
        if (len > 128 * 1024) break;
        if (len > 0 && read_all(g_sock, rx_buf, len) != 0) break;
        if (type == MSG_TX_PCM && len > 0) {
            rb_push(rx_buf, len);
            if (tx_frames == 0) vlog(4, "main: first MSG_TX_PCM len=%u", len);
            tx_frames++;
        } else if (type == MSG_FLUSH) {
            rb_flush();
            vlog(4, "ringFlush monotonicMs=%lld", monotonic_ms());
        } else if (type == MSG_SET_LEGACY_MUTE && legacy_mute && len == 1 && rx_buf[0] <= 1) {
            if (xt_audio_set_microphone_muted(tx, rx_buf[0]) != 0) {
                fail_with_error("Realme XT could not change legacy microphone mute.");
                break;
            }
            vlog(4, "Realme XT legacy microphone muted=%d", rx_buf[0]);
            if (send_frame(g_sock, MSG_LEGACY_MUTE_STATE, rx_buf, 1) != 0) break;
        } else if (type == MSG_STOP) {
            g_stop = 1; break;
        }
    }

    g_stop = 1;
    shutdown(g_sock, SHUT_RDWR);
    close(g_sock);
    for (int i = 0; i < 25 && (!g_tx_done || !g_rx_done); i++) usleep(20000);
    if (tx_started && g_tx_done) pthread_join(tx_th, NULL);
    if (rx_started && g_rx_done) pthread_join(rx_th, NULL);
    if (g_tx_done) xt_audio_close(tx);
    else xt_audio_restore_routes(tx);
    if (g_rx_done) xt_audio_close(rx);
    else xt_audio_restore_routes(rx);
    free(rx_buf);
    if (p_deinit) p_deinit();
    if (lib) dlclose(lib);
    if (loglib) dlclose(loglib);
    close(g_devnull);
    return 0;
}
