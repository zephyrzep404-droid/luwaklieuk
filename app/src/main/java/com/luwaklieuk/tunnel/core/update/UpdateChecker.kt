package com.luwaklieuk.tunnel.core.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Cek update resmi (0.2.17 manual drawer, 0.2.18
 * notifikasi otomatis): membaca daftar versi resmi
 * kecil [update.json] di repo publik yang kita
 * kendalikan. Tiap rilis baru: conk upload APK
 * release, lalu daftar versi diperbarui
 * (versionCode/Name + link Download terbaru +
 * catatan) — APK lama membaca daftar itu, jadi link
 * Download tidak pernah basi tertanam.
 * 0.2.18: permintaan terikat jaringan FISIK
 * (NOT_VPN) melewati tunnel, hasil sama saat VPN
 * CONNECTED maupun DISCONNECTED (temuan conk
 * 2026-12-20: lewat tunnel ceknya gagal). Otomatis
 * paling sering 1x sehari saat aplikasi dibuka,
 * offline diam, tidak mengganggu CONNECT.
 */
object UpdateChecker {

    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/" +
            "zephyrzep404-droid/luwaklieuk/main/update.json"

    private const val TIMEOUT_MS = 8_000
    private const val MAX_BYTES = 64 * 1024

    data class Latest(
        val versionCode: Int,
        val versionName: String,
        val downloadUrl: String,
        val notes: String
    )

    sealed class Result {
        data class Ok(val latest: Latest) : Result()
        data class Failed(val reason: String) : Result()
    }

    /**
     * Ambil + parse daftar versi. Panggil dari IO.
     * [context] dipakai memilih jaringan fisik
     * (NOT_VPN) supaya cek tetap jalan saat VPN
     * CONNECTED; tanpa context/jaringan fisik jatuh
     * ke jaringan default seperti sebelumnya.
     */
    fun fetch(context: Context? = null): Result {
        val candidates = physicalNetworks(context)
        var last: Result = Result.Failed(
            "tidak ada koneksi / layanan " +
                "tidak terjangkau"
        )
        for (network in candidates) {
            val result = fetchOnce(network)
            if (result is Result.Ok) return result
            last = result
        }
        // Cadangan jalur default (mis. jaringan fisik
        // tidak terbaca): hasil jujur apa adanya.
        val fallback = fetchOnce(null)
        return if (fallback is Result.Ok) fallback else last
    }

    private fun fetchOnce(network: Network?): Result {
        var connection: HttpsURLConnection? = null
        return try {
            val url = URL(MANIFEST_URL)
            connection = (
                network?.openConnection(url)
                    ?: url.openConnection()
                ) as HttpsURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = true
            connection.setRequestProperty(
                "User-Agent", "Luwaklieuk"
            )
            connection.setRequestProperty(
                "Connection", "close"
            )
            if (connection.responseCode != 200) {
                return Result.Failed(
                    "daftar versi tidak terjangkau " +
                        "(${connection.responseCode})"
                )
            }
            val body = connection.inputStream.use {
                readCapped(it)
            } ?: return Result.Failed(
                "daftar versi terlalu besar"
            )
            val latest = parse(body)
                ?: return Result.Failed(
                    "daftar versi tidak terbaca"
                )
            Result.Ok(latest)
        } catch (e: Exception) {
            Result.Failed(
                "tidak ada koneksi / layanan " +
                    "tidak terjangkau"
            )
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Jaringan fisik INTERNET + NOT_VPN, urutan:
     * VALIDATED dulu, jaringan default fisik, lalu
     * Wi-Fi/Ethernet — pola yang sama dengan cek IP
     * provider (0.2.16) supaya kartu data aktif /
     * Wi-Fi aktif yang dipakai, bukan tunnel.
     */
    private fun physicalNetworks(
        context: Context?
    ): List<Network> {
        val connectivity = context?.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as? ConnectivityManager ?: return emptyList()
        return try {
            val active = connectivity.activeNetwork
            connectivity.allNetworks.filter { network ->
                val caps = connectivity
                    .getNetworkCapabilities(network)
                caps?.hasCapability(
                    NetworkCapabilities
                        .NET_CAPABILITY_INTERNET
                ) == true && caps.hasCapability(
                    NetworkCapabilities
                        .NET_CAPABILITY_NOT_VPN
                )
            }.sortedWith(
                compareByDescending<Network> { network ->
                    connectivity
                        .getNetworkCapabilities(network)
                        ?.hasCapability(
                            NetworkCapabilities
                                .NET_CAPABILITY_VALIDATED
                        ) == true
                }.thenByDescending { it == active }
                    .thenByDescending { network ->
                        val caps = connectivity
                            .getNetworkCapabilities(network)
                        caps?.hasTransport(
                            NetworkCapabilities
                                .TRANSPORT_WIFI
                        ) == true || caps?.hasTransport(
                            NetworkCapabilities
                                .TRANSPORT_ETHERNET
                        ) == true
                    }
            )
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun readCapped(input: InputStream): String? {
        val buffer = ByteArray(MAX_BYTES + 1)
        var total = 0
        while (true) {
            val read = input.read(
                buffer, total, buffer.size - total
            )
            if (read < 0) break
            total += read
            if (total > MAX_BYTES) return null
        }
        return String(buffer, 0, total, Charsets.UTF_8)
    }

    /**
     * Parse daftar versi tanpa org.json (unit test JVM
     * murni). Format kita sendiri, field wajib:
     * versionCode (angka), versionName, downloadUrl
     * (https), notes opsional. URL non-https ditolak.
     */
    fun parse(body: String): Latest? {
        val code = Regex(
            "\"versionCode\"\\s*:\\s*(\\d+)"
        ).find(body)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null
        val name = stringField(body, "versionName")
            ?.takeIf { it.isNotBlank() } ?: return null
        val url = stringField(body, "downloadUrl")
            ?.takeIf { it.startsWith("https://") }
            ?: return null
        val notes = stringField(body, "notes") ?: ""
        return Latest(
            versionCode = code,
            versionName = name.take(32),
            downloadUrl = url.take(512),
            notes = notes.take(500)
        )
    }

    private fun stringField(
        body: String,
        field: String
    ): String? {
        val match = Regex(
            "\"" + field + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\""
        ).find(body) ?: return null
        return unescape(match.groupValues[1])
    }

    private fun unescape(raw: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    '/' -> out.append('/')
                    'u' -> {
                        val hex = raw.substring(
                            i + 2,
                            minOf(i + 6, raw.length)
                        )
                        val code = hex.toIntOrNull(16)
                        if (code != null && hex.length == 4) {
                            out.append(code.toChar())
                            i += 4
                        } else {
                            out.append(next)
                        }
                    }
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(c)
                i += 1
            }
        }
        return out.toString()
    }

    fun isNewer(
        latest: Latest,
        installedVersionCode: Int
    ): Boolean = latest.versionCode > installedVersionCode

    /** Jeda minimum cek otomatis: 1x sehari. */
    const val AUTO_CHECK_INTERVAL_MS =
        24L * 60L * 60L * 1000L

    /**
     * Cek otomatis boleh jalan? Belum pernah cek
     * (<=0) = boleh; jam mundur (now < last) tidak
     * mengunci selamanya, dianggap boleh.
     */
    fun shouldAutoCheck(
        lastCheckMs: Long,
        nowMs: Long
    ): Boolean = lastCheckMs <= 0L ||
        nowMs < lastCheckMs ||
        nowMs - lastCheckMs >= AUTO_CHECK_INTERVAL_MS

    /**
     * Dialog otomatis tampil hanya untuk versi yang
     * lebih baru DAN belum pernah ditolak user
     * ("Nanti" menyembunyikan versi itu saja; versi
     * lebih baru lagi tetap muncul).
     */
    fun shouldNotify(
        latest: Latest,
        installedVersionCode: Int,
        dismissedVersionCode: Int
    ): Boolean = isNewer(latest, installedVersionCode) &&
        latest.versionCode > dismissedVersionCode
}
