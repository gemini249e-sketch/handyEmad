package com.emad.handyandroid.engine

/** ربط JNI مباشر مع whisper.cpp (libhandy_jni.so). */
object WhisperNative {
    init { System.loadLibrary("handy_jni") }

    @JvmStatic external fun nativeInit(modelPath: String): Long
    @JvmStatic external fun nativeFree(ctx: Long)
    @JvmStatic external fun nativeAbort()
    @JvmStatic external fun nativeTranscribe(
        ctx: Long, samples: FloatArray, language: String,
        threads: Int, prompt: String, translate: Boolean
    ): ByteArray
    @JvmStatic external fun nativeSystemInfo(): String
}
