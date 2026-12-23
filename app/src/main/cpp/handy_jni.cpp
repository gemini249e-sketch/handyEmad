// JNI bridge: Kotlin <-> whisper.cpp (offline speech recognition)
#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <string>
#include <thread>
#include "whisper.h"

#define TAG "HandyJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

static std::atomic<bool> g_abort{false};

static bool abort_cb(void * /*user*/) { return g_abort.load(); }

static std::string jstr(JNIEnv *env, jstring s) {
    if (!s) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

static jbyteArray to_bytes(JNIEnv *env, const std::string &s) {
    jbyteArray arr = env->NewByteArray((jsize) s.size());
    if (arr && !s.empty()) env->SetByteArrayRegion(arr, 0, (jsize) s.size(), (const jbyte *) s.data());
    return arr;
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_emad_handyandroid_engine_WhisperNative_nativeInit(JNIEnv *env, jclass, jstring jpath) {
    std::string path = jstr(env, jpath);
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path.c_str(), cp);
    if (!ctx) LOGW("failed to load model: %s", path.c_str());
    else LOGI("model loaded: %s", path.c_str());
    return (jlong) ctx;
}

JNIEXPORT void JNICALL
Java_com_emad_handyandroid_engine_WhisperNative_nativeFree(JNIEnv *, jclass, jlong ptr) {
    if (ptr) whisper_free((whisper_context *) ptr);
}

JNIEXPORT void JNICALL
Java_com_emad_handyandroid_engine_WhisperNative_nativeAbort(JNIEnv *, jclass) {
    g_abort.store(true);
}

// Returns UTF-8 bytes: "<lang>\n<text>" (decoded on the Kotlin side to survive split multibyte chars)
JNIEXPORT jbyteArray JNICALL
Java_com_emad_handyandroid_engine_WhisperNative_nativeTranscribe(
        JNIEnv *env, jclass, jlong ptr, jfloatArray jsamples, jstring jlang,
        jint threads, jstring jprompt, jboolean translate) {
    auto *ctx = (whisper_context *) ptr;
    if (!ctx || !jsamples) return to_bytes(env, "\n");

    g_abort.store(false);
    std::string lang = jstr(env, jlang);
    std::string prompt = jstr(env, jprompt);

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads > 0 ? threads : (int) std::max(1u, std::min(4u, std::thread::hardware_concurrency()));
    p.language = lang.empty() ? "auto" : lang.c_str();
    p.detect_language = false;
    p.translate = translate == JNI_TRUE;
    p.no_context = true;
    p.no_timestamps = true;
    p.single_segment = false;
    p.print_special = false;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_timestamps = false;
    p.suppress_blank = true;
    p.suppress_nst = true;
    p.initial_prompt = prompt.empty() ? nullptr : prompt.c_str();
    p.abort_callback = abort_cb;
    p.abort_callback_user_data = nullptr;

    jsize n = env->GetArrayLength(jsamples);
    jfloat *samples = env->GetFloatArrayElements(jsamples, nullptr);
    int rc = whisper_full(ctx, p, samples, n);
    env->ReleaseFloatArrayElements(jsamples, samples, JNI_ABORT);

    if (rc != 0) {
        LOGW("whisper_full failed rc=%d (aborted=%d)", rc, (int) g_abort.load());
        return to_bytes(env, "\n");
    }

    std::string out;
    const int segs = whisper_full_n_segments(ctx);
    for (int i = 0; i < segs; ++i) {
        const char *t = whisper_full_get_segment_text(ctx, i);
        if (t) out += t;
    }
    const char *detected = whisper_lang_str(whisper_full_lang_id(ctx));
    std::string res = std::string(detected ? detected : "") + "\n" + out;
    return to_bytes(env, res);
}

JNIEXPORT jstring JNICALL
Java_com_emad_handyandroid_engine_WhisperNative_nativeSystemInfo(JNIEnv *env, jclass) {
    return env->NewStringUTF(whisper_print_system_info());
}

} // extern "C"
