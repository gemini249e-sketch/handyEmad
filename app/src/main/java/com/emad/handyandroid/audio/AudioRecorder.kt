package com.emad.handyandroid.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import kotlin.math.sqrt

interface RecorderListener {
    /** level بين 0 و1، seconds = مدة التسجيل */
    fun onLevel(level: Float, seconds: Float) {}
    /** يُستدعى عند الإيقاف التلقائي بعد صمت أو بلوغ الحد الأقصى */
    fun onAutoStop() {}
    fun onError(message: String) {}
}

/** تسجيل PCM 16 kHz أحادي القناة، وهو ما يتطلبه Whisper مباشرة. */
class AudioRecorder(
    private val listener: RecorderListener,
    private val autoStopOnSilence: Boolean = true,
    private val silenceSeconds: Float = 2f,
    private val maxSeconds: Int = 600
) {
    companion object { const val SAMPLE_RATE = 16000 }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var thread: Thread? = null
    private var buffer = ShortArray(SAMPLE_RATE * 30)
    private var size = 0
    @Volatile var speechDetected = false; private set
    val isRecording get() = running

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) { listener.onError("الميكروفون غير مدعوم بهذه الإعدادات"); return false }
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 4)
        } catch (e: Exception) { listener.onError("تعذّر فتح الميكروفون: ${e.message}"); return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release(); listener.onError("الميكروفون مشغول أو الإذن غير ممنوح"); return false
        }
        size = 0; speechDetected = false; running = true
        rec.startRecording()
        thread = Thread({ loop(rec) }, "recorder").also { it.start() }
        return true
    }

    private fun loop(rec: AudioRecord) {
        val chunk = ShortArray(SAMPLE_RATE / 10) // 100 ms
        var noise = 0.006f        // تقدير تكيفي لضجيج الخلفية
        var silentMs = 0
        try {
            while (running) {
                val n = rec.read(chunk, 0, chunk.size)
                if (n <= 0) continue
                append(chunk, n)
                var sum = 0.0
                for (i in 0 until n) { val v = chunk[i] / 32768.0; sum += v * v }
                val rms = sqrt(sum / n).toFloat()
                if (!speechDetected) noise = noise * 0.9f + rms * 0.1f
                val threshold = maxOf(0.012f, noise * 2.5f)
                if (rms > threshold) { speechDetected = true; silentMs = 0 } else silentMs += n * 1000 / SAMPLE_RATE
                val seconds = size.toFloat() / SAMPLE_RATE
                val level = (rms * 12f).coerceIn(0f, 1f)
                main.post { listener.onLevel(level, seconds) }
                val stopForSilence = autoStopOnSilence && speechDetected && silentMs >= silenceSeconds * 1000
                if (stopForSilence || seconds >= maxSeconds) {
                    running = false
                    main.post { listener.onAutoStop() }
                }
            }
        } finally {
            try { rec.stop() } catch (_: Exception) {}
            rec.release()
        }
    }

    @Synchronized private fun append(src: ShortArray, n: Int) {
        if (size + n > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + n))
        System.arraycopy(src, 0, buffer, size, n)
        size += n
    }

    /** يوقف التسجيل ويعيد العينات بصيغة float [-1,1]. */
    fun stop(): FloatArray {
        running = false
        thread?.join(1500)
        thread = null
        return synchronized(this) {
            FloatArray(size) { buffer[it] / 32768f }.also { size = 0 }
        }
    }

    fun cancel() { running = false; thread?.join(1500); thread = null; synchronized(this) { size = 0 } }
}
