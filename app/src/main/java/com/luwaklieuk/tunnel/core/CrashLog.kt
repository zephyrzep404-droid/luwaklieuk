package com.luwaklieuk.tunnel.core

import android.content.Context
import android.content.Intent
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pencatat crash terakhir (0.1.34).
 *
 * Latar: user melaporkan aplikasi mental keluar saat dibuka
 * sesudah install-over 0.1.29 -> 0.1.33, tanpa logcat yang
 * bisa diambil dari HP-nya — penyebab pastinya tidak bisa
 * dibuktikan dari kode saja. Supaya crash berikutnya tidak
 * lagi buta, handler ini menulis stack trace crash ke file
 * internal SEBELUM proses mati, lalu MainActivity pada
 * pembukaan berikutnya memindahkannya ke LOG Home
 * (0.1.67; terlihat user, bisa disalin/dilaporkan lewat
 * Kritik & Saran) dan menghapus file-nya.
 *
 * Handler TIDAK menelan crash: sesudah menulis file, handler
 * bawaan sebelumnya tetap dipanggil (proses tetap mati
 * seperti biasa). Semua langkah dibungkus runCatching —
 * pencatat crash tidak boleh ikut crash.
 */
object CrashLog {

    private const val FILE_NAME = "last-crash.txt"
    private const val MAX_CHARS = 8000

    @Volatile
    private var installed = false

    /** Pasang handler sekali; dipanggil LuwakApplication. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = StringWriter().also { writer ->
                    error.printStackTrace(PrintWriter(writer))
                }.toString()
                val stamp = SimpleDateFormat(
                    "yyyy-MM-dd HH:mm:ss", Locale.US
                ).format(Date())
                val text = sanitizedReport(
                    buildString {
                        append("Waktu: ").append(stamp)
                            .append('\n')
                        append("Thread: ")
                            .append(thread.name).append('\n')
                        append(trace)
                    }
                ).take(MAX_CHARS)
                File(appContext.filesDir, FILE_NAME).writeText(text)
                // 0.1.39: tampilkan halaman crash SEKARANG
                // (proses :crash terpisah, tetap hidup sesudah
                // proses utama mati) — crash startup yang
                // berulang tidak pernah sempat menampilkan
                // laporan di pembukaan berikutnya.
                val intent = Intent().apply {
                    setClassName(
                        appContext.packageName,
                        "com.luwaklieuk.tunnel.CrashActivity"
                    )
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                }
                appContext.startActivity(intent)
            }
            // Crash tetap crash: serahkan ke handler bawaan.
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    /**
     * Sanitasi laporan crash untuk tampil/salin (batch 5
     * kelompok C): pesan exception bisa memuat host/IP/
     * kredensial konfig, jadi baris pesan dilewatkan
     * [LogSanitizer]. Baris frame stack trace ("at ...")
     * dipertahankan utuh — isinya nama class/method/file,
     * dan aturan hostname LogSanitizer akan menyamarkan
     * nama package bertitik sampai stack tidak terbaca
     * untuk diagnosa. Baris "Caused by: <class>: <pesan>"
     * hanya pesannya yang disanitasi.
     */
    fun sanitizedReport(report: String): String =
        report.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("at ") -> line
                trimmed.startsWith("Caused by: ") ||
                    trimmed.startsWith("Suppressed: ") -> {
                    // "<prefix>: <class>: <pesan>" — class
                    // dipertahankan, pesan disanitasi.
                    val first = line.indexOf(": ")
                    val second = line.indexOf(
                        ": ", first + 2
                    )
                    if (second > first) {
                        line.substring(0, second + 2) +
                            LogSanitizer.sanitize(
                                line.substring(second + 2)
                            )
                    } else {
                        line
                    }
                }
                else -> {
                    val sep = line.indexOf(": ")
                    val head = if (sep > 0) {
                        line.substring(0, sep)
                    } else {
                        ""
                    }
                    // Kepala "Waktu"/"Thread"/class
                    // exception (bertitik, tanpa spasi)
                    // dipertahankan; sisanya disanitasi.
                    if (head.isNotEmpty() &&
                        !head.contains(' ') &&
                        (head.contains('.') ||
                            head == "Waktu" ||
                            head == "Caused by")
                    ) {
                        head + ": " + LogSanitizer.sanitize(
                            line.substring(sep + 2)
                        )
                    } else if (head == "Thread") {
                        line
                    } else {
                        LogSanitizer.sanitize(line)
                    }
                }
            }
        }

    /**
     * Ambil laporan crash pembukaan sebelumnya (sekali saja,
     * file dihapus). Null bila tidak ada crash tercatat.
     */
    fun consume(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return@runCatching null
        val text = file.readText().trim()
        file.delete()
        // File dari versi lama mungkin belum tersanitasi.
        text.ifBlank { null }?.let { sanitizedReport(it) }
    }.getOrNull()
}
