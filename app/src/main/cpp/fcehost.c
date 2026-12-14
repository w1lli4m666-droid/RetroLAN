/* SPDX-License-Identifier: GPL-2.0-or-later
 * A deliberately small, single-player Libretro frontend for FCEUmm.
 */
#include "fcehost.h"
#include <libretro.h>
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <zlib.h>

TvFrame tv;
static unsigned buttons;
static bool loaded, failed, negotiated;
static char save_path[1024];
static void *last_save;
static size_t save_length;
static bool gba;
static void *module;
static uint8_t *state_plain, *state_packet, *state_backup, *state_battery;
static size_t plain_capacity, packet_capacity, backup_capacity, battery_capacity;
typedef struct {
    unsigned (*api_version)(void);
    void (*set_environment)(retro_environment_t);
    void (*set_video_refresh)(retro_video_refresh_t);
    void (*set_audio_sample)(retro_audio_sample_t);
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t);
    void (*set_input_poll)(retro_input_poll_t);
    void (*set_input_state)(retro_input_state_t);
    void (*init)(void);
    void (*deinit)(void);
    bool (*load_game)(const struct retro_game_info *);
    void (*unload_game)(void);
    void (*set_controller_port_device)(unsigned, unsigned);
    void (*get_system_av_info)(struct retro_system_av_info *);
    void *(*get_memory_data)(unsigned);
    size_t (*get_memory_size)(unsigned);
    void (*run)(void);
    size_t (*serialize_size)(void);
    bool (*serialize)(void *, size_t);
    bool (*unserialize)(const void *, size_t);
} Core;
static Core core;
#define CORE_FUNCTIONS(X) X(api_version) X(set_environment) X(set_video_refresh) X(set_audio_sample) \
    X(set_audio_sample_batch) X(set_input_poll) X(set_input_state) X(init) X(deinit) X(load_game) \
    X(unload_game) X(set_controller_port_device) X(get_system_av_info) X(get_memory_data) X(get_memory_size) X(run) X(serialize_size) X(serialize) X(unserialize)

static void release_module(void) {
    if (module) dlclose(module);
    module = NULL;
    memset(&core, 0, sizeof core);
}
static bool select_core(const char *gba_library) {
    if (gba_library) {
        module = dlopen(gba_library, RTLD_NOW | RTLD_LOCAL);
        if (!module) return false;
#define RESOLVE(fn) do { \
            core.fn = (__typeof__(core.fn))dlsym(module, "retro_" #fn); \
            if (!core.fn) { release_module(); return false; } \
        } while (0);
        CORE_FUNCTIONS(RESOLVE)
#undef RESOLVE
    } else {
#define BIND(fn) core.fn = retro_ ## fn;
        CORE_FUNCTIONS(BIND)
#undef BIND
    }
    if (core.api_version() == RETRO_API_VERSION) return true;
    release_module();
    return false;
}

static bool environment(unsigned command, void *data) {
    switch (command) {
    case RETRO_ENVIRONMENT_GET_CAN_DUPE:
        *(bool *)data = true;
        return true;
    case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
        *(bool *)data = false;
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE: {
        struct retro_variable *v = data;
        v->value = NULL;
        /* Uncropped view; cheap audio path, no extra filtering. */
        if (!strcmp(v->key, "fceumm_palette")) v->value = "default";
        else if (!strcmp(v->key, "fceumm_sndquality")) v->value = "Low";
        else if (!strcmp(v->key, "fceumm_sndrate_hint")) v->value = "48KHz";
        else if (!strcmp(v->key, "fceumm_turbo_delay")) v->value = "3";
        else if (!strncmp(v->key, "fceumm_overscan_", 16)) v->value = "0";
        else if (!strcmp(v->key, "mgba_use_bios")) v->value = "OFF";
        else if (!strcmp(v->key, "mgba_skip_bios")) v->value = "ON";
        else if (!strcmp(v->key, "mgba_idle_optimization")) v->value = "Remove Known";
        else if (!strcmp(v->key, "mgba_frameskip")) v->value = "0";
        return v->value != NULL;
    }
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        negotiated = (*(enum retro_pixel_format *)data == RETRO_PIXEL_FORMAT_RGB565);
        return negotiated;
    case RETRO_ENVIRONMENT_GET_CURRENT_SOFTWARE_FRAMEBUFFER: {
        struct retro_framebuffer *fb = data;
        if (!negotiated || fb->width != tv.width || fb->height != tv.height) return false;
        fb->data = tv.pixels;
        fb->pitch = tv.width * sizeof(uint16_t);
        fb->format = RETRO_PIXEL_FORMAT_RGB565;
        fb->memory_flags = RETRO_MEMORY_TYPE_CACHED;
        return true;
    }
    case RETRO_ENVIRONMENT_SHUTDOWN:
        failed = true;
        return true;
    default:
        return false;
    }
}
static void poll(void) {}
static int16_t state(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port || device != RETRO_DEVICE_JOYPAD || index) return 0;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)buttons;
    return id < 16 ? ((buttons >> id) & 1u) : 0;
}
static void video(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data) return;
    if (w != tv.width || h != tv.height || pitch < w * sizeof(uint16_t)) { failed = true; return; }
    if (data != tv.pixels) {
        for (unsigned y = 0; y < h; y++)
            memcpy(tv.pixels + y*w, (const uint8_t *)data + y*pitch, w * sizeof(uint16_t));
    }
    tv.video = true;
}
static size_t audio(const int16_t *data, size_t n) {
    if (!data || !n) return 0;
    size_t fit = (PCM_CAP - tv.sample_count) / 2;
    if (n > fit) n = fit;
    memcpy(tv.pcm + tv.sample_count, data, n * 2 * sizeof(int16_t));
    tv.sample_count += (int)(n * 2);
    return n;
}
static void sample(int16_t left, int16_t right) {
    int16_t pair[2] = { left, right };
    audio(pair, 1);
}

bool tv_open(const char *path, const char *save_file) {
    return tv_open_core(path, save_file, NULL);
}

bool tv_open_core(const char *path, const char *save_file, const char *gba_library) {
    if (loaded || !path || !save_file || strlen(save_file) >= sizeof save_path ||
            !select_core(gba_library)) return false;
    gba = gba_library != NULL;
    strcpy(save_path, save_file);
    memset(&tv, 0, sizeof tv);
    tv.width = gba ? 240 : TV_W;
    tv.height = gba ? 160 : TV_H;
    negotiated = failed = false;
    buttons = 0;
    core.set_environment(environment);
    core.set_video_refresh(video);
    core.set_audio_sample(sample);
    core.set_audio_sample_batch(audio);
    core.set_input_poll(poll);
    core.set_input_state(state);
    core.init();
    struct retro_game_info game = { .path = path };
    if (!core.load_game(&game)) {
        core.deinit();
        release_module();
        return false;
    }
    core.set_controller_port_device(0, RETRO_DEVICE_SUBCLASS(RETRO_DEVICE_JOYPAD, 1));
    struct retro_system_av_info info = {0};
    core.get_system_av_info(&info);
    if (!negotiated || failed || info.geometry.base_width != tv.width || info.geometry.base_height != tv.height ||
            !(info.timing.fps > 45 && info.timing.fps < 65) ||
            !(info.timing.sample_rate >= 32000 && info.timing.sample_rate <= 48000)) {
        core.unload_game();
        core.deinit();
        release_module();
        return false;
    }
    tv.sample_rate = (unsigned)(info.timing.sample_rate + 0.5);
    tv.fps = info.timing.fps;
    loaded = true;
    /* The pinned mGBA core always backs GBA save RAM with a 128 KiB
       ff-initialized buffer, even if Autodetect later reports a smaller type. */
    save_length = gba ? 128 * 1024 : core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    void *p = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (save_length && p) {
        last_save = malloc(save_length);
        if (!last_save) {
            loaded = false;
            core.unload_game();
            core.deinit();
            release_module();
            return false;
        }
        FILE *f = fopen(save_file, "rb");
        if (f) {
            if (fread(last_save, 1, save_length, f) == save_length && fgetc(f) == EOF)
                memcpy(p, last_save, save_length);
            fclose(f);
        }
        memcpy(last_save, p, save_length);
    }
    return true;
}

bool tv_step(unsigned mask) {
    if (!loaded || failed) return false;
    buttons = mask & (gba ? 0xdfdu : 0x1fdu); /* A/B, Select/Start, D-pad; GBA also L/R. */
    tv.sample_count = 0;
    core.run();
    return !failed;
}

bool tv_save(void) {
    if (!loaded || !last_save) return true;
    void *p = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (!p || (!gba && core.get_memory_size(RETRO_MEMORY_SAVE_RAM) != save_length)) return false;
    if (!memcmp(last_save, p, save_length)) return true;
    char tmp[sizeof(save_path) + 5];
    snprintf(tmp, sizeof tmp, "%s.tmp", save_path);
    FILE *f = fopen(tmp, "wb");
    if (!f) return false;
    bool ok = fwrite(p, 1, save_length, f) == save_length && !fflush(f) && !fsync(fileno(f));
    if (fclose(f)) ok = false;
    if (!ok || rename(tmp, save_path)) {
        unlink(tmp);
        return false;
    }
    memcpy(last_save, p, save_length);
    return true;
}

static bool state_reserve(uint8_t **s, size_t *capacity, size_t need) {
    if (*capacity >= need) return true;
    uint8_t *p = realloc(*s, need);
    if (!p) return false;
    *s = p;
    *capacity = need;
    return true;
}

static uint32_t state_len(const uint8_t *p) {
    return ((uint32_t)p[0] << 24) | ((uint32_t)p[1] << 16) | ((uint32_t)p[2] << 8) | p[3];
}

static void state_put_len(uint8_t *p, size_t len) {
    p[0] = len >> 24;
    p[1] = len >> 16;
    p[2] = len >> 8;
    p[3] = len;
}

static size_t state_video_size(void) {
    return tv.width * tv.height * sizeof(uint16_t);
}

static size_t core_state_size(void) {
    if (!loaded || failed || save_length > 512 * 1024) return 0;
    size_t size = core.serialize_size();
    return size <= STATE_CORE_MAX ? size : 0;
}

bool tv_state_supported(void) {
    return core_state_size() != 0;
}

const uint8_t *tv_state_capture(size_t *size) {
    *size = 0;
    if (!tv.video) return NULL;
    size_t len = core_state_size();
    if (!len) return NULL;
    size_t pixels = state_video_size();
    size_t raw = 4 + len + pixels;
    uLongf zipped = compressBound(raw);
    if (zipped > STATE_PACKET_MAX ||
        !state_reserve(&state_plain, &plain_capacity, raw) ||
        !state_reserve(&state_packet, &packet_capacity, zipped)) return NULL;

    state_put_len(state_plain, len);
    // Some cores can legally emit fewer bytes than their current serialization bound.
    memset(state_plain + 4, 0, len);
    if (!core.serialize(state_plain + 4, len)) return NULL;
    memcpy(state_plain + 4 + len, tv.pixels, pixels);
    if (compress2(state_packet, &zipped, state_plain, raw, Z_BEST_SPEED) != Z_OK)
        return NULL;
    *size = zipped;
    return state_packet;
}

bool tv_state_restore(const uint8_t *packet, size_t size) {
    if (!loaded || failed || !packet || !size || size > STATE_PACKET_MAX) return false;
    size_t pixels = state_video_size();
    uLongf raw = 4 + STATE_CORE_MAX + pixels;
    if (!state_reserve(&state_plain, &plain_capacity, raw)) return false;
    // Bound decompression, and reject trailing bytes or ambiguous containers.
    z_stream zip = {0};
    zip.next_in = (Bytef *)packet;
    zip.avail_in = (uInt)size;
    zip.next_out = state_plain;
    zip.avail_out = (uInt)raw;
    if (inflateInit(&zip) != Z_OK) return false;
    int finished = inflate(&zip, Z_FINISH);
    raw = zip.total_out;
    bool valid = finished == Z_STREAM_END && zip.avail_in == 0;
    inflateEnd(&zip);
    if (!valid || raw < 4 + pixels) return false;
    size_t len = state_len(state_plain);
    if (!len || len > STATE_CORE_MAX || raw != 4 + len + pixels) return false;

    size_t backup = core_state_size();
    if (!backup || (!gba && len != backup) ||
        !state_reserve(&state_backup, &backup_capacity, backup)) return false;
    // Neither rewind nor the quick slot is allowed to undo a battery-backed save.
    void *battery = last_save ? core.get_memory_data(RETRO_MEMORY_SAVE_RAM) : NULL;
    if (battery && !state_reserve(&state_battery, &battery_capacity, save_length)) return false;
    if (battery) memcpy(state_battery, battery, save_length);
    memset(state_backup, 0, backup);
    if (!core.serialize(state_backup, backup)) return false;
    bool ok = core.unserialize(state_plain + 4, len);
    if (!ok && !core.unserialize(state_backup, backup)) failed = true;
    if (battery) {
        void *after = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
        if (after) memcpy(after, state_battery, save_length);
    }
    if (ok) {
        memcpy(tv.pixels, state_plain + 4 + len, pixels);
        tv.video = true;
    }
    tv.sample_count = 0;
    buttons = 0;
    return ok;
}

static void state_free(void) {
    free(state_plain);
    free(state_packet);
    free(state_backup);
    free(state_battery);
    state_plain = state_packet = state_backup = state_battery = NULL;
    plain_capacity = packet_capacity = backup_capacity = battery_capacity = 0;
}

bool tv_close(void) {
    if (!loaded) return true;
    bool ok = tv_save();
    free(last_save);
    last_save = NULL;
    state_free();
    loaded = false;
    core.unload_game();
    core.deinit();
    release_module();
    return ok;
}
