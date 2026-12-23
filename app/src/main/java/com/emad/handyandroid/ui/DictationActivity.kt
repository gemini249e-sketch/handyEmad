package com.emad.handyandroid.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.emad.handyandroid.data.Prefs
import com.emad.handyandroid.engine.DictationController
import com.emad.handyandroid.engine.DictationListener
import com.emad.handyandroid.engine.DictationState
import com.emad.handyandroid.engine.TranscriptResult

/** مفكرة إملاء مستقلة: كل إملاء يُضاف عند موضع المؤشر، والنص قابل للتحرير والنسخ والمشاركة. */
class DictationActivity : Activity(), DictationListener {
    private lateinit var mic: MicButton
    private lateinit var status: TextView
    private lateinit var editor: EditText
    private lateinit var controller: DictationController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = screen("الإملاء", "اضغط الزر وتحدّث، واضغط مجددًا للإنهاء (أو انتظر الصمت)")
        controller = DictationController(this, this)

        mic = MicButton(this).apply { setOnClickListener { controller.toggle() } }
        root.addView(centered(mic, 150))
        status = label("جاهز", 15f, Palette.MUTED).apply { gravity = Gravity.CENTER }
        root.addView(status)

        editor = EditText(this).apply {
            hint = "سيظهر النص هنا…"
            textSize = 18f
            minLines = 8
            gravity = Gravity.TOP or Gravity.START
            textDirection = TextView.TEXT_DIRECTION_FIRST_STRONG
            background = rounded(Palette.CARD, dp(14).toFloat())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(12) }
        }
        savedInstanceState?.getString("text")?.let { editor.setText(it) }
        root.addView(editor)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun add(b: android.widget.Button) {
            b.layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(4); marginEnd = dp(4); topMargin = dp(10) }
            row.addView(b)
        }
        add(button("نسخ", filled = false) { copy() })
        add(button("مشاركة", filled = false) { share() })
        add(button("مسح", Palette.RECORD, filled = false) { editor.setText("") })
        root.addView(row)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("text", editor.text.toString()) }

    override fun onPause() { super.onPause(); if (controller.state == DictationState.RECORDING) controller.stopAndTranscribe() }

    override fun onState(state: DictationState) {
        mic.state = state
        status.text = when (state) {
            DictationState.IDLE -> "جاهز"
            DictationState.RECORDING -> "يسجّل… 0:00"
            DictationState.TRANSCRIBING -> "جارٍ التحويل إلى نص (على الجهاز)…"
        }
    }

    override fun onLevel(level: Float, seconds: Float) {
        mic.setLevel(level); status.text = "يسجّل… ${formatSeconds(seconds)}"
    }

    override fun onText(result: TranscriptResult) {
        val start = editor.selectionStart.coerceAtLeast(0)
        val end = editor.selectionEnd.coerceAtLeast(0)
        val txt = editor.text
        val needSpace = start > 0 && !txt[start - 1].isWhitespace()
        val insert = (if (needSpace) " " else "") + result.text + if (Prefs(this).trailingSpace) " " else ""
        txt.replace(minOf(start, end), maxOf(start, end), insert)
        status.text = "تم (${"%.1f".format(result.audioSeconds)} ث صوت ← ${"%.1f".format(result.millis / 1000f)} ث معالجة${if (result.lang.isNotEmpty()) " • ${result.lang}" else ""})"
    }

    override fun onError(message: String) {
        status.text = message
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun copy() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Handy", editor.text))
        Toast.makeText(this, "نُسخ النص", Toast.LENGTH_SHORT).show()
    }

    private fun share() {
        if (editor.text.isBlank()) return
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, editor.text.toString()), "مشاركة النص"))
    }
}
