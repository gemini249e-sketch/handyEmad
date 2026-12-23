package com.emad.handyandroid.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.emad.handyandroid.audio.AudioRecorder
import com.emad.handyandroid.audio.RecorderListener
import com.emad.handyandroid.data.History
import com.emad.handyandroid.data.HistoryItem
import com.emad.handyandroid.data.Prefs

enum class DictationState { IDLE, RECORDING, TRANSCRIBING }

interface DictationListener {
    fun onState(state: DictationState)
    fun onLevel(level: Float, seconds: Float) {}
    fun onText(result: TranscriptResult)
    fun onError(message: String)
}

/** منطق الإملاء المشترك بين التطبيق ولوحة المفاتيح ونافذة الإدخال الصوتي للنظام. */
class DictationController(context: Context, private val listener: DictationListener) {
    private val app = context.applicationContext
    private val engine = WhisperEngine.get(app)
    private var recorder: AudioRecorder? = null
    var state = DictationState.IDLE; private set

    fun hasMicPermission() =
        app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasModel() = ModelManager(app).activeFile() != null

    fun toggle() = when (state) {
        DictationState.IDLE -> start()
        DictationState.RECORDING -> stopAndTranscribe()
        DictationState.TRANSCRIBING -> Unit
    }

    fun start() {
        if (state != DictationState.IDLE) return
        if (!hasMicPermission()) { listener.onError("امنح إذن الميكروفون من داخل التطبيق أولًا."); return }
        if (!hasModel()) { listener.onError("لا يوجد نموذج مثبّت. افتح التطبيق ← النماذج."); return }
        engine.preload()
        val prefs = Prefs(app)
        val rec = AudioRecorder(object : RecorderListener {
            override fun onLevel(level: Float, seconds: Float) = listener.onLevel(level, seconds)
            override fun onAutoStop() = stopAndTranscribe()
            override fun onError(message: String) { setState(DictationState.IDLE); listener.onError(message) }
        }, prefs.autoStopOnSilence, prefs.silenceSeconds.toFloat())
        recorder = rec
        if (rec.start()) setState(DictationState.RECORDING) else recorder = null
    }

    fun stopAndTranscribe() {
        val rec = recorder ?: return
        if (state != DictationState.RECORDING) return
        recorder = null
        val hadSpeech = rec.speechDetected
        val samples = rec.stop()
        if (samples.size < AudioRecorder.SAMPLE_RATE / 3 || !hadSpeech) {
            setState(DictationState.IDLE)
            listener.onError("لم يُلتقط كلام. اقترب من الميكروفون وأعد المحاولة.")
            return
        }
        setState(DictationState.TRANSCRIBING)
        engine.transcribe(samples, { res ->
            setState(DictationState.IDLE)
            if (res.text.isBlank()) { listener.onError("لم يُتعرّف على نص."); return@transcribe }
            if (Prefs(app).saveHistory) History(app).add(HistoryItem(System.currentTimeMillis(), res.text, res.lang, res.audioSeconds))
            listener.onText(res)
        }, { err ->
            setState(DictationState.IDLE); listener.onError(err)
        })
    }

    /** إلغاء دون تحويل */
    fun cancel() {
        when (state) {
            DictationState.RECORDING -> { recorder?.cancel(); recorder = null; setState(DictationState.IDLE) }
            DictationState.TRANSCRIBING -> engine.abort()
            DictationState.IDLE -> Unit
        }
    }

    private fun setState(s: DictationState) { state = s; listener.onState(s) }
}
