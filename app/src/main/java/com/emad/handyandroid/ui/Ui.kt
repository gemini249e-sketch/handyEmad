package com.emad.handyandroid.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.emad.handyandroid.engine.DictationState

object Palette {
    const val BG = 0xFFF6F7FB.toInt()
    const val CARD = 0xFFFFFFFF.toInt()
    const val TEXT = 0xFF1B1F2A.toInt()
    const val MUTED = 0xFF6B7280.toInt()
    const val PRIMARY = 0xFF2563EB.toInt()
    const val RECORD = 0xFFDC2626.toInt()
    const val BUSY = 0xFFF59E0B.toInt()
    const val OK = 0xFF16A34A.toInt()
    const val KB_BG = 0xFFE9ECF2.toInt()
    const val KEY = 0xFFFFFFFF.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
    setColor(color); cornerRadius = radius
    if (stroke > 0) setStroke(stroke, strokeColor)
}

/** هيكل شاشة: عنوان + محتوى قابل للتمرير */
fun Activity.screen(title: String, subtitle: String? = null): LinearLayout {
    @Suppress("DEPRECATION")
    run {
        window.statusBarColor = Palette.BG
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(22), dp(18), dp(24))
        layoutDirection = View.LAYOUT_DIRECTION_RTL
    }
    root.addView(TextView(this).apply {
        text = title; textSize = 24f; setTextColor(Palette.TEXT); typeface = Typeface.DEFAULT_BOLD
    })
    if (subtitle != null) root.addView(TextView(this).apply {
        text = subtitle; textSize = 14f; setTextColor(Palette.MUTED); setPadding(0, dp(4), 0, dp(8))
    })
    val scroll = ScrollView(this).apply { setBackgroundColor(Palette.BG); isFillViewport = true; addView(root) }
    // Android 15 يفرض العرض من حافة لحافة: نترك مسافة لشريط الحالة والتنقل ولوحة المفاتيح
    scroll.setOnApplyWindowInsetsListener { v, insets ->
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val i = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
        } else {
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
        }
        insets
    }
    setContentView(scroll)
    return root
}

fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(Palette.CARD, dp(14).toFloat())
    setPadding(dp(16), dp(14), dp(16), dp(14))
    elevation = dp(1).toFloat()
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(12) }
}

fun Context.label(text: String, size: Float = 15f, color: Int = Palette.TEXT, bold: Boolean = false) = TextView(this).apply {
    this.text = text; textSize = size; setTextColor(color)
    if (bold) typeface = Typeface.DEFAULT_BOLD
    setPadding(0, dp(2), 0, dp(2))
}

fun Context.button(text: String, color: Int = Palette.PRIMARY, filled: Boolean = true, onClick: () -> Unit) = Button(this).apply {
    this.text = text; isAllCaps = false; textSize = 15f
    setTextColor(if (filled) Color.WHITE else color)
    background = if (filled) rounded(color, dp(12).toFloat()) else rounded(Color.TRANSPARENT, dp(12).toFloat(), dp(1), color)
    stateListAnimator = null
    setOnClickListener { onClick() }
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(8) }
}

/** زر ميكروفون دائري مع حلقة تتبع مستوى الصوت */
class MicButton(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER }
    private var level = 0f
    var state = DictationState.IDLE
        set(v) { field = v; if (v != DictationState.RECORDING) level = 0f; invalidate() }

    init { isClickable = true; isFocusable = true; contentDescription = "إملاء" }

    fun setLevel(l: Float) { level = level * 0.5f + l * 0.5f; invalidate() }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = minOf(width, height) / 2f * 0.72f
        val color = when (state) {
            DictationState.IDLE -> Palette.PRIMARY
            DictationState.RECORDING -> Palette.RECORD
            DictationState.TRANSCRIBING -> Palette.BUSY
        }
        if (state == DictationState.RECORDING) {
            ring.color = color; ring.alpha = 90; ring.strokeWidth = r * 0.18f
            c.drawCircle(cx, cy, r + r * 0.12f + r * 0.25f * level, ring)
        }
        fill.color = color
        c.drawCircle(cx, cy, r, fill)
        icon.textSize = r * 0.8f
        val glyph = when (state) { DictationState.IDLE -> "🎙"; DictationState.RECORDING -> "■"; DictationState.TRANSCRIBING -> "…" }
        c.drawText(glyph, cx, cy - (icon.descent() + icon.ascent()) / 2, icon)
    }
}

fun Context.centered(v: View, sizeDp: Int): View {
    v.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { gravity = Gravity.CENTER_HORIZONTAL }
    return v
}

fun formatSeconds(s: Float): String { val t = s.toInt(); return "%d:%02d".format(t / 60, t % 60) }
