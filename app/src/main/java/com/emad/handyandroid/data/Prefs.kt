package com.emad.handyandroid.data

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("handy_prefs", Context.MODE_PRIVATE)

    /** auto / ar / en */
    var language: String
        get() = sp.getString("language", "auto") ?: "auto"
        set(v) = sp.edit().putString("language", v).apply()

    /** 0 = تلقائي */
    var threads: Int
        get() = sp.getInt("threads", 0)
        set(v) = sp.edit().putInt("threads", v).apply()

    /** كلمات/مصطلحات تُوجّه النموذج (أسماء، مصطلحات تخصصية). */
    var initialPrompt: String
        get() = sp.getString("prompt", "") ?: ""
        set(v) = sp.edit().putString("prompt", v).apply()

    var translateToEnglish: Boolean
        get() = sp.getBoolean("translate", false)
        set(v) = sp.edit().putBoolean("translate", v).apply()

    var autoStopOnSilence: Boolean
        get() = sp.getBoolean("auto_stop", true)
        set(v) = sp.edit().putBoolean("auto_stop", v).apply()

    /** مدة الصمت (ثوانٍ) قبل الإيقاف التلقائي */
    var silenceSeconds: Int
        get() = sp.getInt("silence_sec", 2)
        set(v) = sp.edit().putInt("silence_sec", v).apply()

    var trailingSpace: Boolean
        get() = sp.getBoolean("trailing_space", true)
        set(v) = sp.edit().putBoolean("trailing_space", v).apply()

    var saveHistory: Boolean
        get() = sp.getBoolean("save_history", true)
        set(v) = sp.edit().putBoolean("save_history", v).apply()

    var keyboardVibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()

    /** اسم ملف النموذج النشط داخل مجلد models */
    var activeModel: String
        get() = sp.getString("active_model", "") ?: ""
        set(v) = sp.edit().putString("active_model", v).apply()
}
