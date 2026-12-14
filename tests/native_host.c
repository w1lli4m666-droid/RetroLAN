/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "fcehost.h"
#include <libretro.h>
#include <dlfcn.h>
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static void frames(int n, unsigned mask) {
    while (n--) assert(tv_step(mask));
    assert(tv.video && tv.sample_count > 0 && tv.sample_count <= 4096);
}
static void image(const char *dir, const char *name) {
    char path[2048];
    snprintf(path, sizeof path, "%s/%s.ppm", dir, name);
    FILE *f = fopen(path,"wb");
    assert(f);
    fprintf(f, "P6\n%u %u\n255\n", tv.width, tv.height);
    for (unsigned i = 0; i < tv.width*tv.height; ++i) {
        unsigned p = tv.pixels[i];
        fputc((p>>11)*255/31, f);
        fputc(((p>>5)&63)*255/63, f);
        fputc((p&31)*255/31, f);
    }
    fclose(f);
}

/* Verify the screen displays only the pressed key(s), and GBA SRAM survives reload. */
static void gba_check(const char *rom, const char *lib, const char *dir) {
    char save[2048], bad[2048];
    snprintf(save, sizeof save, "%s/fixture.gba.srm", dir);
    snprintf(bad, sizeof bad, "%s/none.gba", dir);
    unlink(save);
    /* Keep mGBA loaded to also exercise its explicit unload/deinit cleanup. */
    void *module = dlopen(lib, RTLD_NOW | RTLD_LOCAL);
    assert(module);
    void *(*memory)(unsigned) = (__typeof__(memory))dlsym(module, "retro_get_memory_data");
    assert(memory);
    assert(!tv_open_core(bad, save, lib));
    assert(tv_open_core(rom, save, lib));
    assert(tv.width == 240 && tv.height == 160 && tv.sample_rate == 32768 && tv.fps > 59 && tv.fps < 61);
    frames(60, 0);
    image(dir, "gba-idle");
    uint16_t idle[240*160];
    memcpy(idle, tv.pixels, sizeof idle);
    /* A, B, Select, Start, Right, Left, Up, Down, R, L; see KEYINPUT in the ROM. */
    const unsigned bits[] = {256,1,4,8,128,64,16,32,2048,1024};
    const unsigned x[] = {193,164,99,126,63,17,40,40,167,19};
    const unsigned y[] = {91,99,114,114,94,94,72,116,56,56};
    for (int i = 0; i < 10; ++i) {
        frames(6,bits[i]);
        for (int j = 0; j < 10; ++j) {
            unsigned p = (y[j]+3)*240+x[j]+9;
            assert((idle[p] != tv.pixels[p]) == (i == j));
        }
        frames(6,0);
        assert(!memcmp(idle,tv.pixels,sizeof idle));
    }
    frames(24, 1024 | 2048 | 256);
    image(dir, "gba-pressed");
    int amp = 0;
    for (int i = 0; i < tv.sample_count; ++i) if (abs(tv.pcm[i]) > amp) amp = abs(tv.pcm[i]);
    assert(amp > 50);
    assert(tv_close());
    assert(!tv_open_core(bad, save, lib));
    assert(tv_open_core(rom, save, lib));
    /* Check RAM before the freshly booted test ROM can overwrite it. */
    const uint8_t *data = memory(RETRO_MEMORY_SAVE_RAM);
    assert(data && data[0] == 1 && data[1] == 3);
    frames(60, 1024 | 2048 | 256);
    assert(tv_close());
    dlclose(module);
    puts("PASS GBA: BIOS-free init, 10-key UI, simultaneous L+R+A, release, audio PCM, SRAM, failure/reload");
}

static void timeline_check(const char *rom, const char *dir, const char *gba_lib) {
    char save[2048];
    snprintf(save, sizeof save, "%s/timeline-%s.srm", dir, gba_lib ? "gba" : "nes");
    unlink(save);
    assert(tv_open_core(rom, save, gba_lib));
    frames(90, 0);
    assert(tv_state_supported());
    size_t oldSize = 0, newSize = 0;
    const uint8_t *p = tv_state_capture(&oldSize);
    assert(p && oldSize && oldSize < STATE_PACKET_MAX);
    uint8_t *oldState = malloc(oldSize+1);
    assert(oldState);
    memcpy(oldState, p, oldSize);
    oldState[oldSize] = 0;
    uint16_t earlier = tv.pixels[(tv.height/2)*tv.width+1];
    frames(6, 256);
    frames(30, 0);
    uint16_t later = tv.pixels[(tv.height/2)*tv.width+1];
    assert(earlier != later);
    p = tv_state_capture(&newSize);
    assert(p && newSize && newSize < STATE_PACKET_MAX);
    uint8_t *newState = malloc(newSize);
    assert(newState);
    memcpy(newState, p, newSize);

    // Invalid data never reaches a core parser, nor replaces the visible frame.
    assert(!tv_state_restore(oldState,oldSize-1));
    assert(!tv_state_restore(oldState,oldSize+1));
    oldState[oldSize-1] ^= 0x80;
    assert(!tv_state_restore(oldState,oldSize));
    oldState[oldSize-1] ^= 0x80;
    assert(tv.pixels[(tv.height/2)*tv.width+1] == later);

    // Preview and subsequent *live* frames return to the old timeline, but
    // battery-backed bytes are independent of the state/rewind facility.
    void *module = gba_lib ? dlopen(gba_lib, RTLD_NOW | RTLD_LOCAL) : NULL;
    void *(*memory)(unsigned) = module
         ? (__typeof__(memory))dlsym(module, "retro_get_memory_data") : retro_get_memory_data;
    assert(memory);
    uint8_t *battery = memory(RETRO_MEMORY_SAVE_RAM);
    assert(battery);
    battery[7] = 0x71;
    assert(tv_state_restore(oldState,oldSize));
    battery = memory(RETRO_MEMORY_SAVE_RAM);
    assert(battery && battery[7] == 0x71);
    if (module) dlclose(module);
    assert(tv.sample_count == 0 && tv.pixels[(tv.height/2)*tv.width+1] == earlier);
    frames(35, 0);
    assert(tv.pixels[(tv.height/2)*tv.width+1] == earlier);
    frames(6, 256);
    frames(30, 0);
    assert(tv.pixels[(tv.height/2)*tv.width+1] == later);
    assert(tv_close());

    // An old foreground slot can be reloaded after reopening the same ROM.
    assert(tv_open_core(rom, save, gba_lib));
    frames(30, 0);
    assert(tv_state_restore(newState,newSize));
    frames(35, 0);
    assert(tv.pixels[(tv.height/2)*tv.width+1] == later);
    assert(tv_close());
    free(oldState);
    free(newState);
    printf("PASS %s timeline: earlier/later machine state, rewind/resume, reload, corrupt/trailing/truncated packet rejection (%zu/%zu compressed bytes)\n",
           gba_lib ? "GBA" : "NES", oldSize, newSize);
}

int main(int argc, char **argv) {
    if (argc >= 4 && !strcmp(argv[1], "--timeline")) {
        timeline_check(argv[2], argv[3], argc == 5 ? argv[4] : NULL);
        return 0;
    }
    assert(argc == 3 || argc == 5);
    char save[2048];
    snprintf(save, sizeof save, "%s/fixture.srm", argv[2]);
    unlink(save);
    assert(!tv_open("/nonexistent/retrolan.nes", save));
    assert(tv_open(argv[1], save));
    assert(tv.sample_rate == 48000 && tv.fps > 59 && tv.fps < 61);
    frames(60, 0);
    image(argv[2], "idle");
    uint16_t idle[TV_W*TV_H];
    memcpy(idle, tv.pixels, sizeof idle);
    uint8_t *ram = retro_get_memory_data(RETRO_MEMORY_SYSTEM_RAM);
    assert(ram);
    const unsigned bits[] = {256,1,4,8,16,32,64,128};
    for (int i=0; i<8; ++i) {
        frames(6, bits[i]);
        for (int j=0; j<8; ++j) assert(ram[j] == (i==j));
        assert(memcmp(idle,tv.pixels,sizeof idle));
        frames(6,0);
        assert(!memcmp(idle,tv.pixels,sizeof idle));
    }
    frames(24, 256 | 128);
    assert(ram[0] && ram[7] && !ram[1]);
    image(argv[2], "pressed");
    int min = 32767, max = -32768;
    for (int i=0; i<tv.sample_count; ++i) {
        int p = tv.pcm[i];
        if (p < min) min = p;
        if (p > max) max = p;
    }
    printf("RGB565 256x240, %.3f fps, %u Hz, %d PCM samples, amplitude %d..%d\n", tv.fps, tv.sample_rate, tv.sample_count, min, max);
    assert(max-min > 100);
    assert(retro_get_memory_size(RETRO_MEMORY_SAVE_RAM) >= 8);
    assert(tv_close());
    assert(tv_open(argv[1], save));
    uint8_t *sram = retro_get_memory_data(RETRO_MEMORY_SAVE_RAM);
    assert(sram && sram[0] && sram[7] && !sram[1]);
    frames(10,0);
    assert(tv_close());
    assert(tv_close());
    puts("PASS: load failure recovery, input 8 keys, diagonal action, video, audio, SRAM reload, repeated close");
    if (argc == 5) {
        gba_check(argv[3], argv[4], argv[2]);
        assert(tv_open(argv[1], save));
        frames(10, 0);
        assert(tv.width == TV_W && tv.height == TV_H && tv_close());
        puts("PASS switching NES -> GBA -> NES");
    }
    return 0;
}
