package com.emad.handyandroid.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.emad.handyandroid.engine.ModelCatalog
import com.emad.handyandroid.engine.ModelManager
import com.emad.handyandroid.engine.ProgressListener
import com.emad.handyandroid.engine.WhisperEngine
import java.io.File

class ModelsActivity : Activity() {
    private lateinit var mm: ModelManager
    private lateinit var list: LinearLayout
    private lateinit var progress: ProgressBar
    private lateinit var progressText: TextView
    private var working = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mm = ModelManager(this)
        val root = screen("النماذج", "التنزيل يحتاج إنترنت مرة واحدة فقط. بعدها يعمل الإملاء دون اتصال.")

        val pc = card(); root.addView(pc)
        progressText = label("", 14f, Palette.MUTED); pc.addView(progressText)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        pc.addView(progress)
        pc.addView(button("إلغاء العملية", Palette.RECORD, filled = false) { mm.cancel() })
        pc.visibility = android.view.View.GONE
        progress.tag = pc

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)

        val imp = card(); root.addView(imp)
        imp.addView(label("استيراد من ملف (بلا إنترنت)", 16f, bold = true))
        imp.addView(label("انسخ ملف نموذج ggml بامتداد .bin إلى الهاتف من حاسوبك أو من هاتف آخر، ثم اختره هنا.", 14f, Palette.MUTED))
        imp.addView(button("اختيار ملف نموذج…", filled = false) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 10)
        })

        val info = card(); root.addView(info)
        info.addView(label("معلومات المحرك", 16f, bold = true))
        info.addView(label(WhisperEngine.get(this).systemInfo().ifBlank { "—" }, 12f, Palette.MUTED))
        render()
    }

    private fun render() {
        list.removeAllViews()
        val active = mm.activeFile()?.name
        val catalogFiles = ModelCatalog.models.map { it.fileName }.toSet()

        ModelCatalog.models.forEach { m ->
            val c = card(); list.addView(c)
            val installed = mm.isInstalled(m)
            val isActive = installed && active == m.fileName
            c.addView(label((if (isActive) "✅ " else "") + "${m.title} — ~${m.approxMb} MB", 16f, bold = true))
            c.addView(label(m.note, 14f, Palette.MUTED))
            if (installed) {
                if (!isActive) c.addView(button("تعيين كنموذج نشط") { mm.setActive(mm.fileFor(m)); WhisperEngine.get(this).preload(); render() })
                c.addView(button("حذف", Palette.RECORD, filled = false) { confirmDelete(mm.fileFor(m)) })
            } else {
                c.addView(button("تنزيل") { startDownload(m) })
            }
        }
        // نماذج مستوردة خارج القائمة
        mm.installed().filter { it.name !in catalogFiles }.forEach { f ->
            val c = card(); list.addView(c)
            val isActive = active == f.name
            c.addView(label((if (isActive) "✅ " else "") + "${f.name} — ${f.length() / 1_048_576} MB", 16f, bold = true))
            c.addView(label("نموذج مستورد", 14f, Palette.MUTED))
            if (!isActive) c.addView(button("تعيين كنموذج نشط") { mm.setActive(f); WhisperEngine.get(this).preload(); render() })
            c.addView(button("حذف", Palette.RECORD, filled = false) { confirmDelete(f) })
        }
    }

    private fun confirmDelete(f: File) {
        AlertDialog.Builder(this).setMessage("حذف ${f.name}؟")
            .setPositiveButton("حذف") { _, _ -> mm.delete(f); render() }
            .setNegativeButton("إلغاء", null).show()
    }

    private val listener = object : ProgressListener {
        override fun onProgress(done: Long, total: Long) {
            showProgress(true)
            val mb = done / 1_048_576
            if (total > 0) {
                progress.isIndeterminate = false
                progress.progress = (done * 1000 / total).toInt()
                progressText.text = "$mb / ${total / 1_048_576} MB"
            } else { progress.isIndeterminate = true; progressText.text = "$mb MB" }
        }
        override fun onDone(file: File) {
            working = false; showProgress(false)
            Toast.makeText(this@ModelsActivity, "تم: ${file.name}", Toast.LENGTH_SHORT).show()
            WhisperEngine.get(this@ModelsActivity).preload(); render()
        }
        override fun onError(message: String) {
            working = false; showProgress(false)
            AlertDialog.Builder(this@ModelsActivity).setMessage(message).setPositiveButton("حسنًا", null).show()
        }
    }

    private fun startDownload(m: com.emad.handyandroid.engine.ModelInfo) {
        if (working) return
        working = true; showProgress(true); progressText.text = "بدء تنزيل ${m.title}…"
        mm.download(m, listener)
    }

    private fun showProgress(show: Boolean) {
        (progress.tag as android.view.View).visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == 10 && resultCode == RESULT_OK && uri != null && !working) {
            working = true; showProgress(true); progressText.text = "جارٍ الاستيراد…"
            mm.import(uri, listener)
        }
    }
}
