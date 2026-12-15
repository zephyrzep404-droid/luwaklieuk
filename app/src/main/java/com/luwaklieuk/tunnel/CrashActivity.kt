package com.luwaklieuk.tunnel

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * Halaman crash (0.1.39) — SENGAJA polos: Activity biasa +
 * TextView programatik, tanpa Compose, tanpa resource, tanpa
 * logo. Jalan di proses terpisah (android:process=":crash"
 * di manifest) supaya tetap hidup sesudah proses utama mati
 * crash. Isinya stack trace dari file CrashLog, bisa disalin
 * user dan dikirim ke pengembang — crash startup tidak lagi
 * buta walau aplikasi utama tidak bisa dibuka sama sekali.
 */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = runCatching {
            File(filesDir, "last-crash.txt").readText()
        }.getOrDefault("(laporan crash tidak terbaca)")

        val title = TextView(this).apply {
            text = "Luwaklieuk crash saat dibuka"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(48, 48, 48, 16)
        }
        val body = TextView(this).apply {
            text = report
            setTextColor(Color.LTGRAY)
            textSize = 12f
            setPadding(48, 16, 48, 48)
            setTextIsSelectable(true)
        }
        val copy = Button(this).apply {
            text = "Salin laporan crash"
            setOnClickListener {
                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE)
                        as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("Luwaklieuk crash", report)
                )
                text = "Tersalin — kirim ke pengembang"
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(title)
            addView(copy)
            addView(body)
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
