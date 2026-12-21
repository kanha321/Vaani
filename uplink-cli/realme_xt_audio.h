#ifndef VAANI_REALME_XT_AUDIO_H
#define VAANI_REALME_XT_AUDIO_H

#include <stddef.h>
#include <sys/types.h>

enum xt_audio_mode { XT_TX, XT_RX, XT_RECORD };
struct xt_stream;

int xt_audio_check(void);
struct xt_stream *xt_audio_open(enum xt_audio_mode mode);
ssize_t xt_audio_transfer(struct xt_stream *stream, void *buffer, size_t size);
int xt_audio_set_microphone_muted(struct xt_stream *stream, int muted);
void xt_audio_restore_routes(struct xt_stream *stream);
void xt_audio_close(struct xt_stream *stream);

#endif
