/* SPDX-License-Identifier: GPL-2.0-or-later */
#ifndef RETROLAN_FCEHOST_H
#define RETROLAN_FCEHOST_H

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

enum { TV_W = 256, TV_H = 240, PCM_CAP = 4096,
       STATE_CORE_MAX = 1024 * 1024, STATE_PACKET_MAX = 1200 * 1024 };
typedef struct {
    uint16_t pixels[TV_W * TV_H];
    int16_t pcm[PCM_CAP];   /* Interleaved signed 16-bit left and right. */
    unsigned width, height, sample_rate;
    double fps;
    int sample_count;       /* Samples, not frames. */
    bool video;
} TvFrame;

extern TvFrame tv;
/* Single-threaded: all functions are called by the same emulation worker. */
bool tv_open(const char *path, const char *save_file);
/* The GNU/Linux or Android mGBA shared library is optional. NES is statically linked. */
bool tv_open_core(const char *path, const char *save_file, const char *gba_library);
bool tv_step(unsigned mask);
bool tv_save(void);
bool tv_close(void);
bool tv_state_supported(void);
/* The returned packet is owned by the host and valid until the next capture/close. */
const uint8_t *tv_state_capture(size_t *size);
bool tv_state_restore(const uint8_t *packet, size_t size);
#endif
