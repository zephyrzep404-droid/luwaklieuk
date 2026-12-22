package com.luwaklieuk.tunnel.core.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Proxy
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
 * 2026-12-20: lewat tunnel ceknya gagal).
 * 0.2.20 (perintah conk 2026-12-22): cek otomatis
 * TIAP aplikasi dibuka, tanpa batas 24 jam —
 * batas harian membuat dialog versi baru tidak
 * muncul malam rilisnya. Dialog tetap sekali per
 * versi (Download/Nanti sama-sama menandai versi
 * itu sudah diberitahukan), offline diam, tidak
 * mengganggu CONNECT. Bukan push latar belakang:
 * pemberitahuan keluar saat aplikasi dibuka.
 * Batch 5 (audit ulang v0.2.33, temuan 13): "Nanti"
 * dulu mematikan pengingat versi itu SELAMANYA.
 * Sekarang sesudah [REMIND_AFTER_MS] sejak penolakan
 * pertama terlihat, tanda "sudah diberitahukan"
 * direset sekali supaya dialog mengingatkan lagi
 * saat aplikasi dibuka; menekan Nanti lagi memulai
 * masa tunda berikutnya. Download yang belum
 * terpasang juga diingatkan dengan cara yang sama.
 */
object UpdateChecker {

    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/" +
            "zephyrzep404-droid/luwaklieuk/main/update.json"

    /**
     * 0.2.19: alamat daftar versi berurutan. Utama
     * raw GitHub; cadangan cermin jsDelivr (cache
     * cabang bisa tertinggal ~12 jam, jadi hanya
     * cadangan bila utama tidak terjangkau —
     * temuan conk 2026-12-21: jaringan fisik
     * provider tidak menjangkau raw saat CONNECTED).
     */
    val MANIFEST_URLS: List<String> = listOf(
        MANIFEST_URL,
        "https://cdn.jsdelivr.net/gh/" +
            "zephyrzep404-droid/luwaklieuk@main/update.json"
    )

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
     * Masa tunda pengingat sesudah "Nanti"/Download:
     * 3 hari. Cukup lama tidak mengganggu, cukup
     * cepat versi baru tidak terlupakan selamanya.
     */
    const val REMIND_AFTER_MS: Long =
        3L * 24 * 60 * 60 * 1000

    private const val REMINDER_PREFS =
        "luwaklieuk_update_reminder"
    private const val KEY_REMINDER_VERSION = "version"
    private const val KEY_REMINDER_FIRST_SEEN =
        "first_seen_dismissed_at"
    private const val KEY_REMINDER_LAST_REMINDED =
        "last_reminded_at"

    /**
     * Ambil + parse daftar versi. Panggil dari IO.
     * [context] dipakai memilih jaringan fisik
     * (NOT_VPN) supaya cek tetap jalan saat VPN
     * CONNECTED; tanpa context/jaringan fisik jatuh
     * ke jaringan default seperti sebelumnya.
     * Hasil Ok sekalian menjalankan pengingat
     * berkala (temuan 13) sebelum pemanggil membaca
     * tanda "sudah diberitahukan".
     */
    fun fetch(context: Context? = null): Result {
        val result = fetchInternal(context)
        if (result is Result.Ok && context != null) {
            maybeResetDismissedForReminder(
                context, result.latest
            )
        }
        return result
    }

    private fun fetchInternal(context: Context?): Result {
        val tried = mutableListOf<String>()
        // 1) Jaringan fisik, alamat utama lalu cermin.
        for (network in physicalNetworks(context)) {
            for (manifest in MANIFEST_URLS) {
                val result = fetchOnce(network, manifest)
                if (result is Result.Ok) return result
            }
            tried += "fisik"
            break
        }
        // 2) Jalur default (jaringan fisik tidak
        // terbaca). Catatan jujur: aplikasi sendiri
        // dikeluarkan dari tunnel, jadi jalur ini
        // tetap fisik, bukan lewat tunnel.
        for (manifest in MANIFEST_URLS) {
            val result = fetchOnce(null, manifest)
            if (result is Result.Ok) return result
        }
        tried += "default"
        // 3) Sekali lewat tunnel bila VPN CONNECTED:
        // pengguna tunneling sering hanya punya
        // internet lewat tunnel. SOCKS lokal sesi
        // yang sama dengan Tools; auth lewat
        // Authenticator default yang dipasang service.
        val socks = TunnelLogBus.sessionSocks.value
        if (TunnelLogBus.connectionState.value ==
            ConnectionState.CONNECTED && socks != null
        ) {
            val proxy = Proxy(
                Proxy.Type.SOCKS,
                InetSocketAddress("127.0.0.1", socks.port)
            )
            for (manifest in MANIFEST_URLS) {
                val result = fetchOnce(null, manifest, proxy)
                if (result is Result.Ok) return result
            }
            tried += "tunnel"
        }
        return Result.Failed(
            "tidak ada koneksi / layanan tidak " +
                "terjangkau (jalur dicoba: " +
                tried.joinToString(", ") + ")"
        )
    }

    private fun fetchOnce(
        network: Network?,
        manifestUrl: String,
        proxy: Proxy? = null
    ): Result {
        var connection: HttpsURLConnection? = null
        return try {
            val url = URL(manifestUrl)
            connection = when {
                proxy != null ->
                    url.openConnection(proxy)
                network != null ->
                    network.openConnection(url)
                else -> url.openConnection()
            } as HttpsURLConnection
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
        // URL wajib https DAN benar-benar terbaca
        // sebagai URI ber-host: tautan rusak di daftar
        // versi ditolak di sini (cek manual melaporkan
        // gagal jujur), bukan jadi tombol Download
        // yang diam saja saat diketuk (temuan 13).
        val url = stringField(body, "downloadUrl")
            ?.takeIf { candidate ->
                candidate.startsWith("https://") &&
                    runCatching {
                        val uri = java.net.URI(candidate)
                        uri.scheme == "https" &&
                            !uri.host.isNullOrBlank()
                    }.getOrDefault(false)
            }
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

    /**
     * Pengingat berkala temuan 13. Pemanggil dialog
     * otomatis (Home) menandai versi yang ditolak
     * lewat AppSettingsStore dan membaca tanda itu
     * SESUDAH fetch — jadi di sinilah tanda itu
     * direset bila masa tunda sudah lewat, dan
     * dialog yang sama tampil lagi sebagai
     * pengingat. Jam pertama penolakan terlihat
     * dicatat di prefs sendiri (penolakan persisnya
     * terjadi di UI, tidak lewat sini); pengingat
     * berikutnya dihitung dari pengingat terakhir,
     * bukan dari penolakan pertama, supaya tidak
     * mengingatkan tiap aplikasi dibuka.
     * Semua kegagalan prefs/jam ditelan: pengingat
     * tidak boleh menggagalkan cek update.
     */
    private fun maybeResetDismissedForReminder(
        context: Context,
        latest: Latest
    ) {
        runCatching {
            val installed = installedVersionCode(context)
                ?: return
            if (!isNewer(latest, installed)) return
            val dismissed = AppSettingsStore
                .readUpdateDismissedVersionCode(context)
            if (dismissed < latest.versionCode) {
                // Belum pernah ditolak: dialog tampil
                // normal, tidak ada yang perlu direset.
                return
            }
            val prefs = context.getSharedPreferences(
                REMINDER_PREFS, Context.MODE_PRIVATE
            )
            val now = System.currentTimeMillis()
            val storedVersion = prefs.getInt(
                KEY_REMINDER_VERSION, 0
            )
            if (storedVersion != latest.versionCode) {
                prefs.edit()
                    .putInt(
                        KEY_REMINDER_VERSION,
                        latest.versionCode
                    )
                    .putLong(KEY_REMINDER_FIRST_SEEN, now)
                    .putLong(KEY_REMINDER_LAST_REMINDED, 0L)
                    .apply()
                return
            }
            val firstSeen = prefs.getLong(
                KEY_REMINDER_FIRST_SEEN, 0L
            )
            val lastReminded = prefs.getLong(
                KEY_REMINDER_LAST_REMINDED, 0L
            )
            val base = maxOf(firstSeen, lastReminded)
            when {
                base <= 0L -> prefs.edit()
                    .putLong(KEY_REMINDER_FIRST_SEEN, now)
                    .apply()
                // Jam perangkat mundur jauh: mulai masa
                // tunda dari sekarang, jangan terkunci
                // selamanya di masa depan.
                now < base -> prefs.edit()
                    .putLong(KEY_REMINDER_FIRST_SEEN, now)
                    .putLong(KEY_REMINDER_LAST_REMINDED, 0L)
                    .apply()
                now - base >= REMIND_AFTER_MS -> {
                    AppSettingsStore
                        .saveUpdateDismissedVersionCode(
                            context, 0
                        )
                    prefs.edit()
                        .putLong(
                            KEY_REMINDER_LAST_REMINDED, now
                        )
                        .apply()
                }
            }
        }
    }

    private fun installedVersionCode(
        context: Context
    ): Int? = runCatching {
        val info = context.packageManager
            .getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.P
        ) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }.getOrNull()

    /**
     * Buka tautan Download update. Mengembalikan
     * false + pesan terlihat bila tidak ada aplikasi
     * yang bisa membukanya — dulu startActivity
     * dibungkus runCatching di tiap pemanggil dan
     * kegagalannya diam saja (temuan 13). Pemanggil
     * dialog update diarahkan memakai ini.
     */
    fun openDownload(
        context: Context,
        downloadUrl: String
    ): Boolean {
        val opened = runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(downloadUrl)
                )
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                Toast.makeText(
                    context,
                    "Tautan download tidak bisa dibuka " +
                        "di perangkat ini — coba lagi " +
                        "lewat Cek Update, atau buka " +
                        "tautannya manual di browser.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        return opened
    }

    /**
     * Dialog otomatis tampil hanya untuk versi yang
     * lebih baru DAN belum pernah ditolak user
     * ("Nanti" menyembunyikan versi itu saja; versi
     * lebih baru lagi tetap muncul). Penolakan yang
     * sudah lewat masa tunda direset oleh fetch
     * (pengingat berkala), jadi fungsi murni ini
     * tidak berubah.
     */
    fun shouldNotify(
        latest: Latest,
        installedVersionCode: Int,
        dismissedVersionCode: Int
    ): Boolean = isNewer(latest, installedVersionCode) &&
        latest.versionCode > dismissedVersionCode
}
