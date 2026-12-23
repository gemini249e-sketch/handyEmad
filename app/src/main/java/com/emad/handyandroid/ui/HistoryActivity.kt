package com.emad.handyandroid.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.emad.handyandroid.data.History

class HistoryActivity : Activity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = screen("السجل", "اضغط على أي نص لنسخه، واضغط مطولًا لحذفه")
        root.addView(button("مسح السجل كله", Palette.RECORD, filled = false) {
            AlertDialog.Builder(this).setMessage("مسح كل السجل؟")
                .setPositiveButton("مسح") { _, _ -> History(this).clear(); render() }
                .setNegativeButton("إلغاء", null).show()
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        render()
    }

    private fun render() {
        list.removeAllViews()
        val items = History(this).all()
        if (items.isEmpty()) { list.addView(label("لا يوجد شيء بعد.", 15f, Palette.MUTED)); return }
        items.forEach { item ->
            val c = card(); list.addView(c)
            c.addView(label(DateFormat.format("yyyy-MM-dd  HH:mm", item.time).toString() +
                (if (item.lang.isNotEmpty()) "  •  ${item.lang}" else ""), 12f, Palette.MUTED))
            c.addView(label(item.text, 16f).apply { textDirection = TextView.TEXT_DIRECTION_FIRST_STRONG; setTextIsSelectable(false) })
            c.setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Handy", item.text))
                Toast.makeText(this, "نُسخ", Toast.LENGTH_SHORT).show()
            }
            c.setOnLongClickListener { History(this).remove(item.time); render(); true }
        }
    }
}
