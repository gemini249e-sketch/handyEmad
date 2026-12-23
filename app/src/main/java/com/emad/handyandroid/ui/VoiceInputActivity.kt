package com.emad.handyandroid.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.emad.handyandroid.engine.DictationController
import com.emad.handyandroid.engine.DictationListener
import com.emad.handyandroid.engine.DictationState
import com.emad.handyandroid.engine.TranscriptResult

/**
 * يستجيب لطلب النظام «الإدخال الصوتي» (RECOGNIZE_SPEECH) من أي تطبيق،
 * فيسجّل ويحوّل محليًا ويعيد النص للتطبيق الطالب.
 */
class VoiceInputActivity : Activity(), DictationListener {
    private lateinit var controller: DictationController
    private lateinit var mic: MicButton
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = DictationController(this, this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(20), dp(24), dp(16))
            background = rounded(Palette.CARD, dp(18).toFloat())
        }
        val prompt = intent?.getStringExtra(RecognizerIntent.EXTRA_PROMPT) ?: "تحدّث الآن"
        box.addView(label(prompt, 18f, bold = true).apply { gravity = Gravity.CENTER })
        mic = MicButton(this).apply { setOnClickListener { controller.toggle() } }
        box.addView(centered(mic, 120))
        status = label("", 14f, Palette.MUTED).apply { gravity = Gravity.CENTER }
        box.addView(status)
        box.addView(button("إلغاء", Palette.MUTED, filled = false) { controller.cancel(); setResult(RESULT_CANCELED); finish() })
        setContentView(box)
        setFinishOnTouchOutside(false)

        when {
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 3)
            !controller.hasModel() -> status.text = "لا يوجد نموذج. افتح تطبيق Handy ← النماذج."
            else -> controller.start()
        }
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, g: IntArray) {
        super.onRequestPermissionsResult(rc, p, g)
        if (g.firstOrNull() == PackageManager.PERMISSION_GRANTED) controller.start()
        else { setResult(RESULT_CANCELED); finish() }
    }

    override fun onState(state: DictationState) {
        mic.state = state
        status.text = when (state) {
            DictationState.IDLE -> ""
            DictationState.RECORDING -> "يسجّل…"
            DictationState.TRANSCRIBING -> "جارٍ التحويل…"
        }
    }

    override fun onLevel(level: Float, seconds: Float) { mic.setLevel(level); status.text = "يسجّل… ${formatSeconds(seconds)}" }

    override fun onText(result: TranscriptResult) {
        val data = Intent()
            .putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(result.text))
            .putExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES, floatArrayOf(1f))
        setResult(RESULT_OK, data)
        finish()
    }

    override fun onError(message: String) { status.text = message }

    override fun onStop() {
        super.onStop()
        if (!isFinishing && controller.state == DictationState.RECORDING) controller.cancel()
    }
}
