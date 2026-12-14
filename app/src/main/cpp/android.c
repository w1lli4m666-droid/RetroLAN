/* SPDX-License-Identifier: GPL-2.0-or-later */
#include "fcehost.h"
#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <string.h>
#include <stdlib.h>

#define NES(method) Java_com_retrolan_tv_NesView_ ## method
static ANativeWindow *window;

JNIEXPORT jint JNICALL NES(nativeOpen)(JNIEnv *env, jclass cls, jstring rom, jstring save, jstring gba_library) {
    const char *rom_path = (*env)->GetStringUTFChars(env, rom, NULL);
    if (!rom_path) return 0;
    const char *save_path = (*env)->GetStringUTFChars(env, save, NULL);
    const char *gba_path = (save_path && gba_library) ? (*env)->GetStringUTFChars(env, gba_library, NULL) : NULL;
    bool opened = save_path && (!gba_library || gba_path) && tv_open_core(rom_path, save_path, gba_path);
    if (gba_path) (*env)->ReleaseStringUTFChars(env, gba_library, gba_path);
    if (save_path) (*env)->ReleaseStringUTFChars(env, save, save_path);
    (*env)->ReleaseStringUTFChars(env, rom, rom_path);
    return opened ? (jint)tv.sample_rate : 0;
}
JNIEXPORT jlong JNICALL NES(nativePeriod)(JNIEnv *env, jclass cls) {
    return (jlong)(1000000000.0 / tv.fps + 0.5);
}
JNIEXPORT jboolean JNICALL NES(nativeSurface)(JNIEnv *env, jclass cls, jobject surface) {
    if (window) ANativeWindow_release(window);
    window = surface ? ANativeWindow_fromSurface(env, surface) : NULL;
    return window && ANativeWindow_setBuffersGeometry(window, tv.width, tv.height, WINDOW_FORMAT_RGB_565) == 0;
}
static bool present(void) {
    if (!window) return false;
    if (tv.video) {
        ANativeWindow_Buffer target;
        if (ANativeWindow_lock(window, &target, NULL)) return false;
        int width = (int)tv.width, height = (int)tv.height;
        bool valid = target.width == width && target.height == height &&
                target.stride >= width && target.format == WINDOW_FORMAT_RGB_565;
        if (valid) {
            if (target.stride == width) memcpy(target.bits, tv.pixels, width * height * sizeof(uint16_t));
            else for (int y = 0; y < height; ++y)
                memcpy((uint16_t *)target.bits + y*target.stride, tv.pixels + y*width, width * sizeof(uint16_t));
        }
        if (ANativeWindow_unlockAndPost(window) || !valid) return false;
    }
    return true;
}
JNIEXPORT jint JNICALL NES(nativeStep)(JNIEnv *env, jclass cls, jint buttons, jshortArray pcm) {
    if (!window || !tv_step((unsigned)buttons)) return -1;
    if (!present()) return -2;
    if (pcm && tv.sample_count > 0) {
        if (tv.sample_count > (*env)->GetArrayLength(env, pcm)) return -1;
        (*env)->SetShortArrayRegion(env, pcm, 0, tv.sample_count, tv.pcm);
    }
    return tv.sample_count;
}
JNIEXPORT jboolean JNICALL NES(nativeStateSupported)(JNIEnv *env, jclass cls) {
    return tv_state_supported();
}
JNIEXPORT jbyteArray JNICALL NES(nativeCapture)(JNIEnv *env, jclass cls) {
    size_t len;
    const uint8_t *packet = tv_state_capture(&len);
    if (!packet || !len) return NULL;
    jbyteArray result = (*env)->NewByteArray(env, (jsize)len);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize)len, (const jbyte *)packet);
    return result;
}
JNIEXPORT jboolean JNICALL NES(nativeRestore)(JNIEnv *env, jclass cls, jbyteArray snapshot) {
    if (!snapshot) return false;
    jsize len = (*env)->GetArrayLength(env, snapshot);
    if (len <= 0 || len > STATE_PACKET_MAX) return false;
    jbyte *packet = (*env)->GetByteArrayElements(env, snapshot, NULL);
    if (!packet) return false;
    bool restored = tv_state_restore((const uint8_t *)packet, (size_t)len);
    (*env)->ReleaseByteArrayElements(env, snapshot, packet, JNI_ABORT);
    return restored;
}
JNIEXPORT jboolean JNICALL NES(nativePresent)(JNIEnv *env, jclass cls) {
    return present();
}
JNIEXPORT jboolean JNICALL NES(nativeSave)(JNIEnv *env, jclass cls) {
    return tv_save();
}
JNIEXPORT jboolean JNICALL NES(nativeClose)(JNIEnv *env, jclass cls) {
    if (window) ANativeWindow_release(window);
    window = NULL;
    return tv_close();
}
