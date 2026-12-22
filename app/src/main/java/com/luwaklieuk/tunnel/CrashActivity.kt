package com.luwaklieuk.tunnel

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.luwaklieuk.tunnel.core.CrashLog
import java.io.File

/**
 * Halaman crash (0.1.39) — SENGAJA polos: Activity biasa +
 * TextView programatik, tanpa Compose, tanpa resource, tanpa
 * logo. Jalan di proses terpisah (android:process=":crash"
 * di manifest) supaya tetap hidup sesudah proses utama mati
 * crash.
 *
 * Batch 5 kelompok C (temuan 17): judul lama "crash saat
 * dibuka" menyesatkan — handler CrashLog jalan untuk crash
 * kapan pun (saat dibuka, saat CONNECT, di latar), bukan
 * hanya startup. Halaman lama juga buntu: satu-satunya
 * tombol salin, tanpa jalan membuka ulang aplikasi.
 * Sekarang: judul jujur, penjelasan singkat, tombol Buka
 * Ulang Luwaklieuk + Tutup, dan salin laporan TERSANITASI
 * hanya bila laporan memang ada. Yang tampil di layar
 * sama dengan yang disalin (sudah disamarkan host/IP/
 * kredensialnya oleh CrashLog.sanitizedReport).
 */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rawReport = runCatching {
            File(filesDir, "last-crash.txt").readText()
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val report = rawReport?.let {
            CrashLog.sanitizedReport(it)
        }

        val title = TextView(this).apply {
            text = "Luwaklieuk berhenti karena error"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(48, 48, 48, 16)
        }
        val explanation = TextView(this).apply {
            text = "Aplikasi crash dan prosesnya berhenti. " +
                "Crash bisa terjadi kapan saja — saat " +
                "dibuka, saat CONNECT, atau di latar — " +
                "bukan hanya saat aplikasi dibuka.\n\n" +
                "Ketuk Buka Ulang untuk mencoba lagi. " +
                "Kalau crash berulang, salin laporan di " +
                "bawah (sudah tersanitasi: host/IP/" +
                "kredensial disamarkan) dan kirim ke " +
                "pengembang supaya penyebabnya bisa " +
                "dilacak."
            setTextColor(Color.LTGRAY)
            textSize = 14f
            setPadding(48, 0, 48, 24)
        }
        val reopen = Button(this).apply {
            text = "Buka ulang Luwaklieuk"
            setOnClickListener {
                // Nama class sebagai string (pola
                // CrashLog): memuat class MainActivity di
                // proses :crash tidak perlu dan bisa ikut
                // gagal bila crash-nya di inisialisasi.
                val intent = Intent().apply {
                    setClassName(
                        packageName,
                        "com.luwaklieuk.tunnel.MainActivity"
                    )
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                }
                runCatching { startActivity(intent) }
                finish()
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(title)
            addView(explanation)
            addView(reopen)
        }
        if (report != null) {
            val copy = Button(this).apply {
                text = "Salin laporan crash (tersanitasi)"
                setOnClickListener {
                    val clipboard = getSystemService(
                        Context.CLIPBOARD_SERVICE
                    ) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(
                            "Luwaklieuk crash", report
                        )
                    )
                    text = "Tersalin — kirim ke pengembang"
                }
            }
            column.addView(copy)
            column.addView(TextView(this).apply {
                text = report
                setTextColor(Color.LTGRAY)
                textSize = 12f
                setPadding(48, 24, 48, 48)
                setTextIsSelectable(true)
            })
        } else {
            column.addView(TextView(this).apply {
                text = "Laporan crash tidak terbaca / " +
                    "tidak ada, jadi tidak ada yang bisa " +
                    "disalin dari halaman ini."
                setTextColor(Color.LTGRAY)
                textSize = 12f
                setPadding(48, 24, 48, 48)
            })
        }
        column.addView(Button(this).apply {
            text = "Tutup halaman ini"
            setOnClickListener { finish() }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
