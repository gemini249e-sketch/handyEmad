package com.emad.handyandroid.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import com.emad.handyandroid.data.Prefs
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

interface ProgressListener {
    fun onProgress(done: Long, total: Long)
    fun onDone(file: File)
    fun onError(message: String)
}

/** تنزيل/استيراد/حذف نماذج Whisper. بعد وجود نموذج على الجهاز لا يحتاج التطبيق إلى الإنترنت إطلاقًا. */
class ModelManager(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    val dir: File = File(app.filesDir, "models").apply { mkdirs() }
    private var cancelFlag: AtomicBoolean? = null

    fun installed(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".bin") }?.sortedBy { it.length() } ?: emptyList()

    fun fileFor(m: ModelInfo) = File(dir, m.fileName)
    fun isInstalled(m: ModelInfo) = fileFor(m).let { it.exists() && it.length() > 1_000_000 }

    /** النموذج النشط؛ إن لم يُحدَّد يُختار أول نموذج مثبّت. */
    fun activeFile(): File? {
        val prefs = Prefs(app)
        val f = File(dir, prefs.activeModel)
        if (prefs.activeModel.isNotEmpty() && f.exists()) return f
        val first = installed().firstOrNull() ?: return null
        prefs.activeModel = first.name
        return first
    }

    fun setActive(file: File) { Prefs(app).activeModel = file.name }

    fun delete(file: File) {
        if (Prefs(app).activeModel == file.name) {
            Prefs(app).activeModel = ""
            WhisperEngine.get(app).unload()
        }
        file.delete()
    }

    fun cancel() { cancelFlag?.set(true) }

    fun download(m: ModelInfo, listener: ProgressListener) {
        val cancel = AtomicBoolean(false).also { cancelFlag = it }
        Thread {
            val part = File(dir, m.fileName + ".part")
            try {
                var conn = open(m.url, part.length())
                var code = conn.responseCode
                if (code == 416) { part.delete(); conn.disconnect(); conn = open(m.url, 0); code = conn.responseCode }
                if (code !in 200..299) throw RuntimeException("HTTP $code")
                val append = code == 206
                if (!append) part.delete()
                val already = if (append) part.length() else 0L
                val total = conn.contentLengthLong.let { if (it > 0) it + already else -1L }
                var done = already
                var lastPost = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            if (cancel.get()) throw InterruptedException()
                            val r = input.read(buf)
                            if (r < 0) break
                            out.write(buf, 0, r)
                            done += r
                            val now = System.currentTimeMillis()
                            if (now - lastPost > 250) { lastPost = now; val d = done; main.post { listener.onProgress(d, total) } }
                        }
                    }
                }
                conn.disconnect()
                if (!isGgml(part)) { part.delete(); throw RuntimeException("الملف المنزَّل ليس نموذج ggml صالحًا") }
                val dest = fileFor(m)
                dest.delete()
                part.renameTo(dest)
                if (Prefs(app).activeModel.isEmpty()) setActive(dest)
                main.post { listener.onDone(dest) }
            } catch (_: InterruptedException) {
                main.post { listener.onError("أُلغي التنزيل (يمكن الاستئناف لاحقًا)") }
            } catch (e: Exception) {
                main.post { listener.onError("تعذّر التنزيل: ${e.message ?: e.javaClass.simpleName}") }
            }
        }.start()
    }

    private fun open(url: String, from: Long): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "HandyAndroid/0.2")
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        return c
    }

    /** استيراد نموذج من ملف على الهاتف (بلا إنترنت): ذاكرة الهاتف، بطاقة SD، USB… */
    fun import(uri: Uri, listener: ProgressListener) {
        Thread {
            try {
                var name = "imported-model.bin"
                var size = -1L
                app.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (ni >= 0) name = c.getString(ni) ?: name
                        if (si >= 0) size = c.getLong(si)
                    }
                }
                name = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                if (!name.endsWith(".bin")) name += ".bin"
                val part = File(dir, "$name.part")
                val input: InputStream = app.contentResolver.openInputStream(uri) ?: throw RuntimeException("لا يمكن فتح الملف")
                var done = 0L
                var lastPost = 0L
                input.use { inp ->
                    FileOutputStream(part).use { out ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val r = inp.read(buf); if (r < 0) break
                            out.write(buf, 0, r); done += r
                            val now = System.currentTimeMillis()
                            if (now - lastPost > 250) { lastPost = now; val d = done; main.post { listener.onProgress(d, size) } }
                        }
                    }
                }
                if (!isGgml(part)) { part.delete(); throw RuntimeException("الملف ليس نموذج Whisper بصيغة ggml (.bin)") }
                val dest = File(dir, name)
                dest.delete(); part.renameTo(dest)
                if (Prefs(app).activeModel.isEmpty()) setActive(dest)
                main.post { listener.onDone(dest) }
            } catch (e: Exception) {
                main.post { listener.onError("تعذّر الاستيراد: ${e.message ?: e.javaClass.simpleName}") }
            }
        }.start()
    }

    companion object {
        /** ملفات whisper ggml تبدأ بالرقم السحري 0x67676d6c (little-endian). */
        fun isGgml(f: File): Boolean = try {
            f.inputStream().use { s ->
                val b = ByteArray(4)
                s.read(b) == 4 && b[0] == 0x6c.toByte() && b[1] == 0x6d.toByte() && b[2] == 0x67.toByte() && b[3] == 0x67.toByte()
            }
        } catch (_: Exception) { false }
    }
}
