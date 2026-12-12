#include <jni.h>
#include <algorithm>
#include <cstring>
#include <memory>
#include <mutex>
#include <string>
#include <sys/stat.h>
#include <unistd.h>

#include "core.h"
#include "settings.h"

static std::unique_ptr<Core> g_core;
static std::mutex g_mutex;

extern "C" JNIEXPORT jstring JNICALL
Java_org_threebeans_android_MainActivity_nativeStart(JNIEnv *env, jclass,
        jstring filesDir, jstring cartPath) {
    const char *dirChars = env->GetStringUTFChars(filesDir, nullptr);
    const char *cartChars = env->GetStringUTFChars(cartPath, nullptr);
    std::string dir(dirChars ? dirChars : "");
    std::string cart(cartChars ? cartChars : "");
    if (dirChars) env->ReleaseStringUTFChars(filesDir, dirChars);
    if (cartChars) env->ReleaseStringUTFChars(cartPath, cartChars);

    std::lock_guard<std::mutex> lock(g_mutex);
    g_core.reset();
    try {
        Settings::load(dir);
        Settings::boot11Path = dir + "/boot11.bin";
        Settings::boot9Path = dir + "/boot9.bin";
        Settings::nandPath = dir + "/nand.bin";
        Settings::sdPath = dir + "/sd.img";
        g_core.reset(new Core(cart));
        return env->NewStringUTF("READY — core created. Initial boot may take time; system firmware compatibility is not guaranteed.");
    }
    catch (int error) {
        return env->NewStringUTF("Core initialization failed: required firmware or NAND data could not be initialized.");
    }
    catch (...) {
        return env->NewStringUTF("Core initialization failed with an unexpected native error.");
    }
}

extern "C" JNIEXPORT void JNICALL
Java_org_threebeans_android_MainActivity_nativeStop(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_core.reset();
}

extern "C" JNIEXPORT void JNICALL
Java_org_threebeans_android_MainActivity_nativeFrame(JNIEnv *env, jclass, jobject buffer) {
    if (!buffer) return;
    void *pixels = env->GetDirectBufferAddress(buffer);
    jlong capacity = env->GetDirectBufferCapacity(buffer);
    if (!pixels || capacity < 400 * 480 * 4) return;

    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_core) {
        std::memset(pixels, 0, 400 * 480 * 4);
        return;
    }

    g_core->running.store(true);
    g_core->runFrame();
    uint32_t *frame = g_core->pdc.getFrame();
    if (frame) {
        std::memcpy(pixels, frame, 400 * 480 * sizeof(uint32_t));
        delete[] frame;
    }
    else {
        std::memset(pixels, 0, 400 * 480 * 4);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_org_threebeans_android_MainActivity_nativeKey(JNIEnv *, jclass, jint key, jboolean down) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_core || key < 0 || key >= 12) return;
    if (down) g_core->input.pressKey(key);
    else g_core->input.releaseKey(key);
}

extern "C" JNIEXPORT void JNICALL
Java_org_threebeans_android_MainActivity_nativeTouch(JNIEnv *, jclass, jint x, jint y, jboolean down) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_core) return;
    if (down) g_core->input.pressScreen(x, y);
    else g_core->input.releaseScreen();
}
