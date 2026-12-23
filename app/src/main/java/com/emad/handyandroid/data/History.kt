package com.emad.handyandroid.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryItem(val time: Long, val text: String, val lang: String, val seconds: Float)

/** سجل محلي لآخر النصوص المُملاة (ملف JSON داخل التطبيق فقط). */
class History(context: Context) {
    private val file = File(context.applicationContext.filesDir, "history.json")
    private val maxItems = 200

    @Synchronized
    fun all(): List<HistoryItem> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                HistoryItem(o.getLong("t"), o.getString("x"), o.optString("l"), o.optDouble("s", 0.0).toFloat())
            }
        } catch (_: Exception) { emptyList() }
    }

    @Synchronized
    fun add(item: HistoryItem) {
        val list = (listOf(item) + all()).take(maxItems)
        save(list)
    }

    @Synchronized
    fun remove(time: Long) = save(all().filterNot { it.time == time })

    @Synchronized
    fun clear() { file.delete() }

    private fun save(list: List<HistoryItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("t", it.time).put("x", it.text).put("l", it.lang).put("s", it.seconds.toDouble()))
        }
        val tmp = File(file.parentFile, "history.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}
