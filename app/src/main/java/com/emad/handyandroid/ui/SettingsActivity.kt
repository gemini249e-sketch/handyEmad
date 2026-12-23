package com.emad.handyandroid.ui

import android.app.Activity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch
import com.emad.handyandroid.data.Prefs

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = Prefs(this)
        val root = screen("الإعدادات")

        // اللغة
        val lang = card(); root.addView(lang)
        lang.addView(label("لغة الإملاء", 16f, bold = true))
        lang.addView(label("«تلقائي» يكتشف اللغة في كل مقطع. تثبيت اللغة أدق وأسرع.", 13f, Palette.MUTED))
        val options = listOf("auto" to "تلقائي (عربي / إنجليزي)", "ar" to "العربية", "en" to "English")
        val group = RadioGroup(this)
        options.forEachIndexed { i, (code, title) ->
            group.addView(RadioButton(this).apply { id = 100 + i; text = title; textSize = 15f; isChecked = p.language == code })
        }
        group.setOnCheckedChangeListener { _, id -> p.language = options[id - 100].first }
        lang.addView(group)
        lang.addView(switch("ترجمة الكلام إلى الإنجليزية بدل كتابته بلغته", p.translateToEnglish) { p.translateToEnglish = it })

        // التسجيل
        val rec = card(); root.addView(rec)
        rec.addView(label("التسجيل", 16f, bold = true))
        rec.addView(switch("إيقاف تلقائي بعد الصمت", p.autoStopOnSilence) { p.autoStopOnSilence = it })
        val silLabel = label("مدة الصمت: ${p.silenceSeconds} ث", 14f, Palette.MUTED)
        rec.addView(silLabel)
        rec.addView(SeekBar(this).apply {
            max = 5; progress = p.silenceSeconds - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) { p.silenceSeconds = v + 1; silLabel.text = "مدة الصمت: ${v + 1} ث" }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        // الأداء
        val perf = card(); root.addView(perf)
        perf.addView(label("الأداء", 16f, bold = true))
        val cores = Runtime.getRuntime().availableProcessors()
        val thLabel = label(threadsText(p.threads, cores), 14f, Palette.MUTED)
        perf.addView(thLabel)
        perf.addView(SeekBar(this).apply {
            max = cores.coerceAtMost(8); progress = p.threads
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) { p.threads = v; thLabel.text = threadsText(v, cores) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        // المفردات
        val voc = card(); root.addView(voc)
        voc.addView(label("مفردات مساعدة (اختياري)", 16f, bold = true))
        voc.addView(label("اكتب أسماء أو مصطلحات تتكرر في كلامك، مثل: Visible Learning, Hattie, الإعدادية. تُحسّن كتابتها، ولا تُطِل.", 13f, Palette.MUTED))
        voc.addView(EditText(this).apply {
            setText(p.initialPrompt); textSize = 15f; minLines = 2
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { p.initialPrompt = s?.toString()?.take(400) ?: "" }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        })

        // عام
        val gen = card(); root.addView(gen)
        gen.addView(label("عام", 16f, bold = true))
        gen.addView(switch("إضافة مسافة بعد كل نص مُدرج", p.trailingSpace) { p.trailingSpace = it })
        gen.addView(switch("حفظ النصوص في السجل (على الجهاز فقط)", p.saveHistory) { p.saveHistory = it })
        gen.addView(switch("اهتزاز خفيف في لوحة المفاتيح", p.keyboardVibrate) { p.keyboardVibrate = it })
    }

    private fun threadsText(v: Int, cores: Int) = if (v == 0) "خيوط المعالجة: تلقائي (أنوية الجهاز: $cores)" else "خيوط المعالجة: $v"

    @Suppress("DEPRECATION")
    private fun switch(text: String, checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        this.text = text; textSize = 15f; isChecked = checked
        setPadding(0, dp(8), 0, dp(8))
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }
}
