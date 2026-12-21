// allow-large-file (reason: cohesive TinyALSA ABI and reversible Realme XT SIM 1 audio routing)
#include "realme_xt_audio.h"

#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define SIM1_VSID 0x11c05000
#define TX_ROUTE "Incall_Music Audio Mixer MultiMedia9"
#define RX_ROUTE "MultiMedia1 Mixer VOC_REC_DL"
#define RECORD_UL "MultiMedia1 Mixer VOC_REC_UL"
#define SIM1_ROUTE_PREFIX "VoiceMMode1_Tx Mixer "
#define SIM2_ROUTE_PREFIX "VoiceMMode2_Tx Mixer "

struct pcm_config {
    unsigned int channels, rate, period_size, period_count;
    int format;
    unsigned int start_threshold, stop_threshold, silence_threshold, silence_size;
    int avail_min;
};
_Static_assert(sizeof(struct pcm_config) == 40, "Realme XT TinyALSA layout");

struct xt_stream {
    void *library;
    void *mixer;
    void *pcm;
    int capture;
    int microphone_muted;
    void (*close_mixer)(void *);
    int (*close_pcm)(void *);
    int (*set)(void *, unsigned int, int);
    int (*transfer)(void *, void *, unsigned int);
    struct {
        void *control;
        int original;
    } changes[3];
    size_t change_count;
};

static void *load_tinyalsa(void) {
    return dlopen("/system/lib64/libtinyalsa.so", RTLD_NOW | RTLD_LOCAL);
}

int xt_audio_check(void) {
    void *lib = load_tinyalsa();
    if (!lib) return -1;
    void *(*open_mixer)(unsigned int) = dlsym(lib, "mixer_open");
    void (*close_mixer)(void *) = dlsym(lib, "mixer_close");
    void *(*find)(void *, const char *) = dlsym(lib, "mixer_get_ctl_by_name");
    void *mixer = open_mixer && close_mixer && find ? open_mixer(0) : NULL;
    int ready = mixer && find(mixer, TX_ROUTE) && find(mixer, RX_ROUTE) &&
        find(mixer, RECORD_UL) && find(mixer, "Voc VSID") &&
        dlsym(lib, "mixer_get_ctl") && dlsym(lib, "mixer_get_num_ctls") &&
        dlsym(lib, "mixer_ctl_get_name") && dlsym(lib, "mixer_ctl_get_value") &&
        dlsym(lib, "mixer_ctl_set_value") && dlsym(lib, "pcm_open") &&
        dlsym(lib, "pcm_is_ready") && dlsym(lib, "pcm_close") &&
        dlsym(lib, "pcm_read") && dlsym(lib, "pcm_write") &&
        access("/dev/snd/pcmC0D27p", W_OK) == 0 && access("/dev/snd/pcmC0D0c", R_OK) == 0;
    if (mixer) close_mixer(mixer);
    dlclose(lib);
    return ready ? 0 : -1;
}

static int sim1_active(void *lib, void *mixer, int (*get)(void *, unsigned int)) {
    unsigned int (*count)(void *) = dlsym(lib, "mixer_get_num_ctls");
    void *(*control_at)(void *, unsigned int) = dlsym(lib, "mixer_get_ctl");
    const char *(*name_of)(void *) = dlsym(lib, "mixer_ctl_get_name");
    if (!count || !control_at || !name_of) return 0;
    int sim1 = 0;
    unsigned int controls = count(mixer);
    for (unsigned int i = 0; i < controls; i++) {
        void *control = control_at(mixer, i);
        const char *name = control ? name_of(control) : NULL;
        if (!name) continue;
        if (strncmp(name, SIM2_ROUTE_PREFIX, sizeof(SIM2_ROUTE_PREFIX) - 1) == 0 &&
            get(control, 0) == 1) return 0;
        if (strncmp(name, SIM1_ROUTE_PREFIX, sizeof(SIM1_ROUTE_PREFIX) - 1) == 0 &&
            get(control, 0) == 1) sim1 = 1;
    }
    return sim1;
}

static int set_control(struct xt_stream *stream, void *control, int previous, int value) {
    if (previous == value) return 0;
    if (stream->set(control, 0, value) != 0) return -1;
    size_t change = stream->change_count++;
    stream->changes[change].control = control;
    stream->changes[change].original = previous;
    return 0;
}

struct xt_stream *xt_audio_open(enum xt_audio_mode mode) {
    struct xt_stream *stream = calloc(1, sizeof(*stream));
    if (!stream) return NULL;
    stream->library = load_tinyalsa();
    void *lib = stream->library;
    if (!lib) goto fail;
    void *(*open_mixer)(unsigned int) = dlsym(lib, "mixer_open");
    void *(*find)(void *, const char *) = dlsym(lib, "mixer_get_ctl_by_name");
    int (*get)(void *, unsigned int) = dlsym(lib, "mixer_ctl_get_value");
    void *(*open_pcm)(unsigned int, unsigned int, unsigned int, const struct pcm_config *) = dlsym(lib, "pcm_open");
    int (*ready)(void *) = dlsym(lib, "pcm_is_ready");
    stream->capture = mode != XT_TX;
    stream->close_mixer = dlsym(lib, "mixer_close");
    stream->close_pcm = dlsym(lib, "pcm_close");
    stream->set = dlsym(lib, "mixer_ctl_set_value");
    stream->transfer = dlsym(lib, stream->capture ? "pcm_read" : "pcm_write");
    if (!open_mixer || !find || !get || !open_pcm || !ready || !stream->close_mixer ||
        !stream->close_pcm || !stream->set || !stream->transfer) goto fail;
    stream->mixer = open_mixer(0);
    if (!stream->mixer || !sim1_active(lib, stream->mixer, get)) goto fail;

    struct pcm_config config = {
        .channels = 1, .rate = 48000, .period_size = stream->capture ? 960 : 240, .period_count = 4
    };
    void *route = find(stream->mixer, stream->capture ? RX_ROUTE : TX_ROUTE);
    if (!route || get(route, 0) != 0) goto fail;
    if (stream->capture) {
        void *uplink = find(stream->mixer, RECORD_UL);
        void *vsid = find(stream->mixer, "Voc VSID");
        if (!uplink || get(uplink, 0) != 0 || !vsid) goto fail;
        if (set_control(stream, vsid, get(vsid, 0), SIM1_VSID) != 0) goto fail;
        if (mode == XT_RECORD && set_control(stream, uplink, 0, 1) != 0) goto fail;
    }
    if (set_control(stream, route, 0, 1) != 0) goto fail;
    stream->pcm = open_pcm(0, stream->capture ? 0 : 27, stream->capture ? 0x10000000 : 0, &config);
    if (!stream->pcm || !ready(stream->pcm)) goto fail;
    return stream;

fail:
    xt_audio_close(stream);
    return NULL;
}

ssize_t xt_audio_transfer(struct xt_stream *stream, void *buffer, size_t size) {
    return stream->transfer(stream->pcm, buffer, (unsigned int)size) == 0 ? (ssize_t)size : -1;
}

static int set_microphone_mute(struct xt_stream *stream, int muted) {
    void *(*find)(void *, const char *) = dlsym(stream->library, "mixer_get_ctl_by_name");
    int (*set_array)(void *, const void *, size_t) = dlsym(stream->library, "mixer_ctl_set_array");
    if (!find || !set_array) return -1;
    void *control = find(stream->mixer, "Voice Tx Device Mute");
    if (!control) return -1;
    // TinyALSA's integer array elements use native long, including on ARM64.
    const long command[] = {muted, SIM1_VSID, 0};
    int result = set_array(control, command, sizeof(command) / sizeof(command[0]));
    if (result != 0) fprintf(stderr, "Realme XT Voice Tx Device Mute write failed (%d)\n", result);
    return result;
}

int xt_audio_set_microphone_muted(struct xt_stream *stream, int muted) {
    if (!stream || stream->capture || set_microphone_mute(stream, muted) != 0) return -1;
    stream->microphone_muted = muted;
    return 0;
}

void xt_audio_restore_routes(struct xt_stream *stream) {
    if (!stream) return;
    if (stream->microphone_muted) {
        if (set_microphone_mute(stream, 0) != 0)
            fprintf(stderr, "Realme XT microphone restore failed\n");
        stream->microphone_muted = 0;
    }
    while (stream->change_count) {
        size_t i = --stream->change_count;
        if (stream->set(stream->changes[i].control, 0, stream->changes[i].original) != 0)
            fprintf(stderr, "Realme XT mixer restore failed\n");
    }
}

void xt_audio_close(struct xt_stream *stream) {
    if (!stream) return;
    if (stream->pcm) stream->close_pcm(stream->pcm);
    xt_audio_restore_routes(stream);
    if (stream->mixer) stream->close_mixer(stream->mixer);
    if (stream->library) dlclose(stream->library);
    free(stream);
}
