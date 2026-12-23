package com.emad.handyandroid

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import com.emad.handyandroid.data.Prefs
import com.emad.handyandroid.engine.DictationController
import com.emad.handyandroid.engine.DictationListener
import com.emad.handyandroid.engine.DictationState
import com.emad.handyandroid.engine.TranscriptResult
import com.emad.handyandroid.engine.WhisperEngine
import com.emad.handyandroid.ui.MainActivity
import com.emad.handyandroid.ui.MicButton
import com.emad.handyandroid.ui.Palette
import com.emad.handyandroid.ui.dp
import com.emad.handyandroid.ui.formatSeconds
import com.emad.handyandroid.ui.rounded

/** لوحة مفاتيح صوتية: تسجّل وتحوّل على الجهاز ثم تُدرج النص في الحقل النشط مباشرة. */
class HandyImeService : InputMethodService(), DictationListener {
    private lateinit var controller: DictationController
    private var mic: MicButton? = null
    private var status: TextView? = null
    private var lastCommitted: String? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        controller = DictationController(this, this)
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.KB_BG)
            setPadding(dp(6), dp(6), dp(6), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }

        // الشريط العلوي
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(key("🌐", 0.15f) { switchKeyboard() }.apply {
            setOnLongClickListener { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker(); true }
        })
        status = TextView(this).apply {
            textSize = 13f; setTextColor(Palette.MUTED); gravity = Gravity.CENTER; maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 0.55f)
        }
        top.addView(status)
        top.addView(key("↶", 0.15f) { undoLast() })
        top.addView(key("⚙", 0.15f) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        root.addView(top)

        // زر الميكروفون
        mic = MicButton(this).apply {
            setOnClickListener { haptic(this); onMicPressed() }
            setOnLongClickListener { controller.cancel(); status?.text = "أُلغي"; true }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(118))
        }
        root.addView(mic)

        // الصف السفلي
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(key("،", 0.1f) { commit("،") })
        bottom.addView(key(".", 0.1f) { commit(".") })
        bottom.addView(key("؟", 0.1f) { commit("؟") })
        bottom.addView(key("مسافة", 0.36f) { commit(" ") })
        bottom.addView(repeatKey("⌫", 0.17f) { backspace() })
        bottom.addView(key("⏎", 0.17f) { enter() })
        root.addView(bottom)

        refreshIdleStatus()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        refreshIdleStatus()
        WhisperEngine.get(this).preload()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        if (controller.state == DictationState.RECORDING) controller.cancel()
    }

    private fun onMicPressed() {
        if (!controller.hasMicPermission()) {
            status?.text = "افتح التطبيق وامنح إذن الميكروفون"
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        controller.toggle()
    }

    // ---- DictationListener ----
    override fun onState(state: DictationState) {
        mic?.state = state
        status?.text = when (state) {
            DictationState.IDLE -> idleText()
            DictationState.RECORDING -> "تحدّث… اضغط للإنهاء"
            DictationState.TRANSCRIBING -> "جارٍ التحويل على الجهاز…"
        }
    }

    override fun onLevel(level: Float, seconds: Float) {
        mic?.setLevel(level); status?.text = "يسجّل ${formatSeconds(seconds)} — اضغط للإنهاء"
    }

    override fun onText(result: TranscriptResult) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val lead = if (before.isNotEmpty() && !before[0].isWhitespace()) " " else ""
        val text = lead + result.text + if (Prefs(this).trailingSpace) " " else ""
        ic.commitText(text, 1)
        lastCommitted = text
        status?.text = "✓ ${"%.1f".format(result.millis / 1000f)} ث  •  ↶ للتراجع"
    }

    override fun onError(message: String) { status?.text = message }

    // ---- مفاتيح ----
    private fun idleText() = if (controller.hasModel()) "اضغط الميكروفون وتحدّث" else "لا يوجد نموذج — اضغط ⚙"
    private fun refreshIdleStatus() { if (controller.state == DictationState.IDLE) status?.text = idleText() }

    private fun commit(s: String) { currentInputConnection?.commitText(s, 1); lastCommitted = null }

    private fun backspace() {
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) ic.commitText("", 1) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        lastCommitted = null
    }

    private fun enter() {
        val ei = currentInputEditorInfo
        val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            currentInputConnection?.performEditorAction(action)
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }

    private fun undoLast() {
        val t = lastCommitted ?: run { status?.text = "لا يوجد ما يُتراجع عنه"; return }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(t.length, 0)?.toString()
        if (before == t) { ic.deleteSurroundingText(t.length, 0); status?.text = "تم التراجع" }
        else status?.text = "تغيّر النص؛ لا يمكن التراجع"
        lastCommitted = null
    }

    private fun switchKeyboard() {
        if (Build.VERSION.SDK_INT >= 28) { if (!switchToNextInputMethod(false)) showPicker() } else showPicker()
    }
    private fun showPicker() = (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()

    private fun haptic(v: View) { if (Prefs(this).keyboardVibrate) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    private fun key(text: String, weight: Float, onClick: () -> Unit) = TextView(this).apply {
        this.text = text; textSize = 18f; gravity = Gravity.CENTER; setTextColor(Palette.TEXT)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(Palette.KEY, dp(8).toFloat())
        isClickable = true
        setOnClickListener { haptic(this); onClick() }
        layoutParams = LinearLayout.LayoutParams(0, dp(46), weight).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun repeatKey(text: String, weight: Float, action: () -> Unit) = key(text, weight) {}.apply {
        setOnClickListener(null)
        val repeater = object : Runnable { override fun run() { action(); handler.postDelayed(this, 60) } }
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { haptic(v); v.isPressed = true; action(); handler.postDelayed(repeater, 400) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; handler.removeCallbacks(repeater) }
            }
            true
        }
    }

}
