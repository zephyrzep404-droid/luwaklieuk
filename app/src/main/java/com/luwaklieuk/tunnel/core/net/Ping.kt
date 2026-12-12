package com.luwaklieuk.tunnel.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Ping host BENARAN, dipakai bersama Tools (tombol Ping) dan
 * Auto Ping di Daftar Server — satu implementasi, jangan
 * duplikasi.
 *
 * Menjalankan binary `ping -c 3 -W 2 <host>` dan mem-parse
 * rata-rata rtt dari outputnya. Ini ping ICMP ke HOST server,
 * BUKAN pengukuran kecepatan tunnel — label di UI harus
 * menyebutnya "ping host".
 */
object Ping {

    /**
     * @return Pair(rata-rata ms atau null, pesan alasan gagal
     * atau null). Tepat satu dari keduanya terisi.
     *
     * HARUS suspend: memakai withTimeoutOrNull (suspend) di
     * dalamnya (pelajaran run #10). Panggil dari background
     * thread / Dispatchers.IO — fungsi ini memblokir thread
     * pemanggil selama proses ping berjalan (maks ~15 detik).
     */
    suspend fun pingHost(host: String): Pair<Int?, String?> {
        val process = try {
            ProcessBuilder("ping", "-c", "3", "-W", "2", host)
                .redirectErrorStream(true)
                .start()
        } catch (e: IOException) {
            // Binary ping tidak ada di perangkat (mis. ROM yang memangkasnya).
            return null to "binary ping tidak tersedia di perangkat (${e.message})"
        }
        return try {
            val output = StringBuilder()
            val readerThread = Thread {
                try {
                    process.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { output.append(it).append('\n') }
                    }
                } catch (_: IOException) {
                    // Output terputus; parse apa yang sempat terbaca.
                }
            }.also { it.start() }
            // Batas 15 detik: ping -c 3 -W 2 normalnya selesai < 10 detik.
            val finished = withTimeoutOrNull(TimeUnit.SECONDS.toMillis(15)) {
                withContext(Dispatchers.IO) { process.waitFor() }
                true
            } ?: false
            if (!finished) {
                process.destroy()
                return null to "timeout — tidak ada respons dari $host dalam 15 detik"
            }
            readerThread.join(1000)
            val text = output.toString()
            val match = Regex(
                """(?:rtt|round-trip) min/avg/max(?:/mdev)? = [\d.]+/([\d.]+)/[\d.]+(?:/[\d.]+)? ms"""
            ).find(text)
            val avg = match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt()
            if (avg != null) {
                avg to null
            } else {
                null to "tidak ada respons dari $host"
            }
        } catch (e: Exception) {
            null to (e.message ?: "kesalahan tidak diketahui")
        } finally {
            process.destroy()
        }
    }
}
