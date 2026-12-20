package com.luwaklieuk.tunnel.core.net

import android.net.Network
import org.json.JSONObject
import java.net.ConnectException
import java.net.InetAddress
import java.net.Proxy
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

/**
 * Cek IP publik + provider lewat HTTPS — SATU jalur untuk
 * Home sebelum connect, kartu status lewat tunnel, Tools.
 *
 * 0.1.110 (Cek IP akurat): endpoint dibalap PARALEL, bukan
 * berurutan. Cara lama: 5 endpoint berurutan x timeout 4 dtk
 * dalam budget 15 dtk — dua endpoint menggantung (rute IPv6
 * rusak/DNS lambat) menghabiskan budget dan cadangan IPv4 di
 * urutan terakhir tidak pernah tercapai. Sekarang semua
 * jalan bersamaan (termasuk api4 + Cloudflare trace sejak
 * awal), sukses pertama menang, sisanya di-disconnect.
 * Pemenang tanpa provider (ipify/trace) diberi tenggang
 * singkat menunggu endpoint provider; lewat itu IP tampil
 * apa adanya, provider "" jujur — IP tidak ditahan layanan
 * provider yang diblokir.
 *
 * Diagnostik per endpoint (nama layanan + kelas gagal:
 * DNS/TLS reset/timeout/HTTP) dilaporkan lewat callback,
 * TANPA IP — supaya log bisa membedakan DNS diblokir vs
 * HTTP 429 vs TLS di-reset. Tidak ada IP karangan.
 */
object PublicIpInfo {

    data class Info(val ip: String, val provider: String)

    sealed interface Result {
        data class Ok(val info: Info) : Result
        data class Failed(
            val reason: String,
            val diagnostics: List<String> = emptyList()
        ) : Result
    }

    private const val TIMEOUT_MS = 2_500

    /** Tenggang menunggu provider sesudah IP-only menang. */
    private const val PROVIDER_GRACE_MS = 1_200L

    /** Batas total satu balapan. */
    private const val TOTAL_BUDGET_MS = 6_000L

    private class Endpoint(
        val name: String,
        val url: String,
        val parse: (String) -> Info?
    )

    private fun jsonInfo(
        body: String,
        pick: (JSONObject) -> Info?
    ): Info? = try {
        pick(JSONObject(body))
    } catch (_: Exception) {
        null
    }

    private val endpoints = listOf(
        Endpoint("ipwho.is", "https://ipwho.is/") { body ->
            jsonInfo(body) { json ->
                if (!json.optBoolean("success", true)) {
                    null
                } else {
                    val conn = json.optJSONObject("connection")
                    val provider = conn?.optString("isp")
                        ?.ifBlank { conn.optString("org") }
                        ?: ""
                    infoOrNull(json.optString("ip"), provider)
                }
            }
        },
        Endpoint("ipinfo.io", "https://ipinfo.io/json") { body ->
            jsonInfo(body) { json ->
                infoOrNull(
                    json.optString("ip"),
                    json.optString("org")
                )
            }
        },
        Endpoint("ipapi.co", "https://ipapi.co/json/") { body ->
            jsonInfo(body) { json ->
                if (json.optBoolean("error", false)) {
                    null
                } else {
                    infoOrNull(
                        json.optString("ip"),
                        json.optString("org")
                    )
                }
            }
        },
        // Cloudflare trace: IP saja, anycast 1.1.1.1,
        // jalur beda dari empat domain lain — jarang
        // diblokir provider.
        Endpoint(
            "cloudflare-trace",
            "https://1.1.1.1/cdn-cgi/trace"
        ) { body ->
            val ip = body.lineSequence()
                .firstOrNull { it.startsWith("ip=") }
                ?.removePrefix("ip=")?.trim().orEmpty()
            infoOrNull(ip, "")
        },
        Endpoint("api.ipify.org", "https://api.ipify.org") { body ->
            infoOrNull(body.trim(), "")
        },
        // IPv4 khusus sejak awal balapan (0.1.110): rute
        // IPv6 provider rusak tidak lagi menenggelamkannya.
        Endpoint("api4.ipify.org", "https://api4.ipify.org") { body ->
            infoOrNull(body.trim(), "")
        }
    )

    /**
     * Satu balapan yang bisa dibatalkan NYATA: [cancel]
     * men-disconnect semua socket yang sedang jalan, bukan
     * sekadar membatalkan coroutine (fetch blocking di
     * thread IO tidak berhenti oleh cancel job — itu sebab
     * fetch lama menumpuk saat mode pesawat berkali-kali).
     * Satu Fetcher = satu cek; pemanggil menyimpan instance
     * ini untuk membatalkan cek sebelumnya (single-flight).
     */
    class Fetcher {
        private val cancelled = AtomicBoolean(false)
        private val connections =
            ConcurrentLinkedQueue<HttpsURLConnection>()
        @Volatile private var firstSuccessLatch:
            CountDownLatch? = null

        fun cancel() {
            cancelled.set(true)
            // Bangunkan penunggu seketika (0.2.16), jangan
            // menunggu budget habis sesudah dibatalkan.
            firstSuccessLatch?.countDown()
            connections.forEach {
                try {
                    it.disconnect()
                } catch (_: Exception) {
                }
            }
        }

        fun fetch(
            proxy: Proxy?,
            network: Network? = null,
            onDiagnostic: (String) -> Unit = {}
        ): Result {
            val winner = AtomicReference<Info?>(null)
            val providerWinner = AtomicReference<Info?>(null)
            val diagnostics = ConcurrentLinkedQueue<String>()
            val done = CountDownLatch(endpoints.size)
            val firstSuccess = CountDownLatch(1)
            firstSuccessLatch = firstSuccess
            endpoints.forEach { endpoint ->
                Thread({
                    try {
                        if (cancelled.get()) return@Thread
                        when (val r = fetchOne(
                            endpoint, proxy, network
                        )) {
                            is Result.Ok -> {
                                if (r.info.provider.isNotBlank()) {
                                    providerWinner
                                        .compareAndSet(null, r.info)
                                }
                                if (winner.compareAndSet(
                                        null, r.info
                                    )
                                ) {
                                    firstSuccess.countDown()
                                }
                            }
                            is Result.Failed -> {
                                diagnostics.add(
                                    "${endpoint.name}: ${r.reason}"
                                )
                            }
                        }
                    } finally {
                        done.countDown()
                    }
                }, "luwak-ip-${endpoint.name}").apply {
                    isDaemon = true
                    start()
                }
            }
            // Tunggu sukses pertama / semua gagal / budget.
            firstSuccess.await(
                TOTAL_BUDGET_MS, TimeUnit.MILLISECONDS
            )
            val first = winner.get()
            if (first != null && first.provider.isBlank()) {
                // IP sudah dapat; provider pengayaan
                // terpisah — tenggang singkat saja.
                val deadline = System.currentTimeMillis() +
                    PROVIDER_GRACE_MS
                while (providerWinner.get() == null &&
                    done.count > 0 &&
                    System.currentTimeMillis() < deadline &&
                    !cancelled.get()
                ) {
                    Thread.sleep(50L)
                }
            }
            val best = providerWinner.get() ?: winner.get()
            // Batalkan sisa balapan sungguhan.
            cancel()
            diagnostics.forEach(onDiagnostic)
            return if (best != null) {
                Result.Ok(best)
            } else if (cancelled.get() &&
                diagnostics.isEmpty()
            ) {
                Result.Failed("cek dibatalkan")
            } else {
                Result.Failed(
                    reason = diagnostics.lastOrNull()
                        ?.substringAfter(": ")
                        ?: "layanan tidak terjangkau",
                    diagnostics = diagnostics.toList()
                )
            }
        }

        private fun fetchOne(
            endpoint: Endpoint,
            proxy: Proxy?,
            network: Network?
        ): Result {
            var connection: HttpsURLConnection? = null
            return try {
                connection = open(endpoint.url, proxy, network)
                connections.add(connection)
                if (cancelled.get()) {
                    return Result.Failed("cek dibatalkan")
                }
                val code = connection.responseCode
                if (code != HttpsURLConnection.HTTP_OK) {
                    return Result.Failed("HTTP $code")
                }
                val body = connection.inputStream
                    .bufferedReader().use { it.readText() }
                val info = endpoint.parse(body)
                if (info != null) {
                    Result.Ok(info)
                } else {
                    Result.Failed("respons tidak valid")
                }
            } catch (e: Exception) {
                Result.Failed(reasonOf(e))
            } finally {
                connection?.let { connections.remove(it) }
                connection?.disconnect()
            }
        }
    }

    /** Jalur lama untuk pemanggil tanpa kebutuhan batal. */
    fun fetch(
        proxy: Proxy?,
        network: Network? = null,
        onDiagnostic: (String) -> Unit = {}
    ): Result = Fetcher().fetch(proxy, network, onDiagnostic)

    private fun open(
        urlText: String,
        proxy: Proxy?,
        network: Network?
    ): HttpsURLConnection {
        val url = URL(urlText)
        // DISCONNECTED + jaringan validated: ikat ke Network
        // itu. Lewat tunnel (proxy SOCKS) TIDAK diikat
        // jaringan fisik — IP tampil harus IP tunnel.
        val connection = (when {
            proxy != null -> url.openConnection(proxy)
            network != null -> network.openConnection(url)
            else -> url.openConnection()
        }) as HttpsURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.requestMethod = "GET"
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Luwaklieuk")
        // Koneksi segar tiap cek: socket pooled provider
        // sebelumnya tidak dipakai ulang.
        connection.setRequestProperty("Connection", "close")
        connection.setRequestProperty(
            "Accept", "application/json, text/plain"
        )
        return connection
    }

    /** Kelas kegagalan untuk diagnostik + UI; pesan
     * exception mentah (ssl=0x...) tidak ditampilkan. */
    private fun reasonOf(e: Exception): String = when (e) {
        is UnknownHostException -> "DNS gagal"
        is SSLException -> "TLS di-reset"
        is ConnectException, is SocketException ->
            "jaringan belum stabil"
        is SocketTimeoutException -> "timeout"
        else -> "layanan tidak terjangkau"
    }

    private fun infoOrNull(
        rawIp: String,
        rawProvider: String
    ): Info? {
        val ip = rawIp.trim()
        if (!isIpLiteral(ip)) return null
        return Info(ip, rawProvider.trim().take(80))
    }

    /** Literal IPv4 (oktet 0-255) atau IPv6, tanpa DNS. */
    fun isIpLiteral(value: String): Boolean {
        val ip = value.trim()
        if (ip.isEmpty()) return false
        if (':' in ip) {
            if (!ip.all {
                    it.isDigit() || it in 'a'..'f' ||
                        it in 'A'..'F' || it == ':' || it == '.'
                }
            ) {
                return false
            }
            return try {
                InetAddress.getByName(ip).hostAddress != null
            } catch (_: Exception) {
                false
            }
        }
        val octets = ip.split('.')
        return octets.size == 4 && octets.all { part ->
            part.isNotEmpty() && part.all { it.isDigit() } &&
                (part.toIntOrNull() ?: -1) in 0..255
        }
    }

    /** Parse body Cloudflare trace (untuk unit test). */
    fun parseCloudflareTrace(body: String): Info? {
        val ip = body.lineSequence()
            .firstOrNull { it.startsWith("ip=") }
            ?.removePrefix("ip=")?.trim().orEmpty()
        return infoOrNull(ip, "")
    }
}
