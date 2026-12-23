package com.emad.handyandroid.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.emad.handyandroid.data.Prefs
import java.io.File
import java.util.concurrent.Executors

data class TranscriptResult(val text: String, val lang: String, val audioSeconds: Float, val millis: Long)

/**
 * محرك التعرّف المحلي. كل الاستدعاءات تمر على خيط واحد، فلا يُحمَّل النموذج أو يُستخدم من خيطين معًا.
 * النموذج يبقى محمَّلًا في الذاكرة لتسريع الإملاءات التالية.
 */
class WhisperEngine private constructor(context: Context) {
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "whisper").apply { priority = Thread.MAX_PRIORITY } }
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ctx = 0L
    @Volatile private var loadedPath: String? = null
    @Volatile var busy = false; private set

    val loadedModelName: String? get() = loadedPath?.let { File(it).name }

    /** يحمّل النموذج النشط مسبقًا (مثلًا عند فتح لوحة المفاتيح) لتقليل زمن أول إملاء. */
    fun preload() {
        val f = ModelManager(app).activeFile() ?: return
        worker.execute { ensureLoaded(f) }
    }

    fun unload() = worker.execute {
        if (ctx != 0L) WhisperNative.nativeFree(ctx)
        ctx = 0L; loadedPath = null
    }

    fun abort() = WhisperNative.nativeAbort()

    fun transcribe(samples: FloatArray, onResult: (TranscriptResult) -> Unit, onError: (String) -> Unit) {
        val model = ModelManager(app).activeFile()
        if (model == null) { onError("لا يوجد نموذج مثبّت. نزّل أو استورد نموذجًا من شاشة النماذج."); return }
        val prefs = Prefs(app)
        busy = true
        worker.execute {
            try {
                if (!ensureLoaded(model)) {
                    post { busy = false; onError("تعذّر تحميل النموذج ${model.name} (ذاكرة غير كافية أو ملف تالف).") }
                    return@execute
                }
                val t0 = SystemClock.elapsedRealtime()
                val lang = if (prefs.language == "auto") "auto" else prefs.language
                val raw = WhisperNative.nativeTranscribe(
                    ctx, samples, lang, prefs.threads, prefs.initialPrompt, prefs.translateToEnglish
                ).toString(Charsets.UTF_8)
                val nl = raw.indexOf('\n')
                val detected = if (nl >= 0) raw.substring(0, nl) else ""
                val text = TextCleaner.clean(if (nl >= 0) raw.substring(nl + 1) else raw)
                val res = TranscriptResult(text, detected, samples.size / 16000f, SystemClock.elapsedRealtime() - t0)
                post { busy = false; onResult(res) }
            } catch (e: Throwable) {
                post { busy = false; onError("خطأ في التعرّف: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    private fun ensureLoaded(model: File): Boolean {
        if (ctx != 0L && loadedPath == model.absolutePath) return true
        if (ctx != 0L) { WhisperNative.nativeFree(ctx); ctx = 0L; loadedPath = null }
        val c = WhisperNative.nativeInit(model.absolutePath)
        if (c == 0L) return false
        ctx = c; loadedPath = model.absolutePath
        return true
    }

    private fun post(r: () -> Unit) { main.post(r) }

    fun systemInfo(): String = try { WhisperNative.nativeSystemInfo() } catch (_: Throwable) { "" }

    companion object {
        @Volatile private var instance: WhisperEngine? = null
        fun get(context: Context): WhisperEngine =
            instance ?: synchronized(this) { instance ?: WhisperEngine(context).also { instance = it } }
    }
}

/** تنظيف مخرجات Whisper: وسوم الصمت والموسيقى، والمسافات الزائدة. */
object TextCleaner {
    private val tags = Regex("""\[(?:BLANK_AUDIO|MUSIC|Music|music|SILENCE|silence|NOISE|noise|inaudible|Inaudible)[^\]]*]|\((?:music|Music|موسيقى|applause|laughs?)[^)]*\)|♪+""")
    private val spaces = Regex("""[ \t]{2,}""")
    private val spaceBeforePunct = Regex("""\s+([,.!?؟،؛:])""")

    fun clean(s: String): String =
        s.replace(tags, " ")
            .replace(spaces, " ")
            .replace(spaceBeforePunct, "$1")
            .trim()
}
