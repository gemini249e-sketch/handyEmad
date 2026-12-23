package com.emad.handyandroid.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import com.emad.handyandroid.engine.ModelCatalog
import com.emad.handyandroid.engine.ModelManager

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = screen("Handy Android", "إملاء صوتي يعمل على الهاتف دون إنترنت (Whisper)")

        val st = card(); root.addView(st)
        st.addView(label("الحالة", 16f, bold = true))
        status = label("", 14f, Palette.MUTED); st.addView(status)

        val actions = card(); root.addView(actions)
        actions.addView(label("الاستخدام", 16f, bold = true))
        actions.addView(button("🎙  ابدأ الإملاء") { startActivity(Intent(this, DictationActivity::class.java)) })
        actions.addView(button("السجل", filled = false) { startActivity(Intent(this, HistoryActivity::class.java)) })

        val setup = card(); root.addView(setup)
        setup.addView(label("الإعداد", 16f, bold = true))
        setup.addView(button("النماذج (تنزيل / استيراد)", filled = false) { startActivity(Intent(this, ModelsActivity::class.java)) })
        setup.addView(button("الإعدادات", filled = false) { startActivity(Intent(this, SettingsActivity::class.java)) })
        setup.addView(button("1) تفعيل لوحة مفاتيح Handy", filled = false) { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
        setup.addView(button("2) اختيار لوحة مفاتيح Handy", filled = false) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })

        val help = card(); root.addView(help)
        help.addView(label("طريقة العمل", 16f, bold = true))
        help.addView(label(
            "• نزّل نموذجًا مرة واحدة (أو استورده من ملف)، وبعدها يعمل كل شيء دون إنترنت.\n" +
            "• في أي تطبيق: اختر لوحة Handy واضغط زر الميكروفون، ثم تحدّث. يتوقف التسجيل تلقائيًا بعد الصمت ويُدرج النص في الحقل.\n" +
            "• التطبيقات التي تطلب «الإدخال الصوتي» من النظام يمكنها أيضًا استخدام Handy.\n" +
            "• للعربية: نموذج Small هو الأنسب على الهاتف.", 14f, Palette.MUTED))

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
    }

    override fun onResume() { super.onResume(); refresh() }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, g: IntArray) {
        super.onRequestPermissionsResult(rc, p, g); refresh()
    }

    private fun refresh() {
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val model = ModelManager(this).activeFile()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val kbEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val modelName = model?.let { ModelCatalog.byFile(it.name)?.title ?: it.name }
        status.text = buildString {
            append(if (mic) "✅ إذن الميكروفون ممنوح" else "⚠️ إذن الميكروفون غير ممنوح"); append('\n')
            append(if (model != null) "✅ النموذج النشط: $modelName" else "⚠️ لا يوجد نموذج — افتح «النماذج»"); append('\n')
            append(if (kbEnabled) "✅ لوحة المفاتيح مفعّلة" else "ℹ️ لوحة المفاتيح غير مفعّلة بعد")
        }
        if (!mic) status.setOnClickListener { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1) }
    }
}

