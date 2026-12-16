package com.luwaklieuk.tunnel.core.net

import org.json.JSONObject
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Cek IP publik + provider lewat HTTPS (0.1.68) — SATU jalur
 * untuk Home sebelum connect (langsung), kartu status lewat
 * tunnel (SOCKS lokal / TUN OpenVPN), dan Tools Cek IP.
 *
 * Kenapa disatukan: jalur lama tersebar tiga tempat dan
 * semuanya hanya menerima IPv4 (regex \d+\.\d+\.\d+\.\d+),
 * jadi jaringan yang menjawab IPv6 selalu tampil
 * "gagal dicek" padahal ceknya berhasil. Sekarang IPv4 DAN
 * IPv6 diterima (divalidasi sebagai literal, tanpa DNS).
 *
 * Urutan layanan (semua HTTPS, cleartext tidak diaktifkan):
 * ipwho.is -> ipinfo.io -> ipapi.co (IP + provider), lalu
 * api.ipify.org (IP saja, provider "" jujur). Satu layanan
 * gagal/kena rate-limit (mis. ipapi.co 429 di IP CGNAT
 * bersama) tidak langsung membuat hasil "gagal dicek".
 * [fetch] mencoba seluruh rantai dua putaran dengan jeda
 * singkat; gagal semua mengembalikan [Result.Failed] berisi
 * alasan terakhir apa adanya — tidak ada IP karangan.
 *
 * Panggil dari thread IO/background: blocking, timeout
 * per layanan [TIMEOUT_MS].
 */
object PublicIpInfo {

    data class Info(val ip: String, val provider: String)

    sealed interface Result {
        data class Ok(val info: Info) : Result
        data class Failed(val reason: String) : Result
    }

    private const val TIMEOUT_MS = 4_000
    private const val RETRY_PAUSE_MS = 700L

    /** Batas total satu fetch: endpoint yang menggantung
     * tidak boleh menahan Home/loop ping service puluhan
     * detik; lewat batas ini hasil gagal jujur + jadwal
     * retry pemanggil yang menindaklanjuti. */
    private const val TOTAL_BUDGET_MS = 15_000L

    private class Endpoint(
        val url: String,
        val parse: (JSONObject) -> Info?
    )

    private val jsonEndpoints = listOf(
        Endpoint("https://ipwho.is/") { json ->
            if (!json.optBoolean("success", true)) {
                null
            } else {
                val conn = json.optJSONObject("connection")
                val provider = conn?.optString("isp")
                    ?.ifBlank { conn.optString("org") }
                    ?: ""
                infoOrNull(json.optString("ip"), provider)
            }
        },
        Endpoint("https://ipinfo.io/json") { json ->
            infoOrNull(
                json.optString("ip"),
                json.optString("org")
            )
        },
        Endpoint("https://ipapi.co/json/") { json ->
            if (json.optBoolean("error", false)) {
                null
            } else {
                infoOrNull(
                    json.optString("ip"),
                    json.optString("org")
                )
            }
        }
    )

    /**
     * Ambil IP publik. [proxy] null = langsung (sebelum
     * connect / TUN OpenVPN); terisi = lewat SOCKS lokal
     * tunnel. Dua putaran penuh sebelum menyerah.
     */
    fun fetch(proxy: Proxy?): Result {
        var lastReason = "tidak ada respons"
        val deadlineMs =
            System.currentTimeMillis() + TOTAL_BUDGET_MS
        repeat(2) { attempt ->
            if (attempt > 0) {
                try {
                    Thread.sleep(RETRY_PAUSE_MS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return Result.Failed("cek dibatalkan")
                }
            }
            for (endpoint in jsonEndpoints) {
                if (System.currentTimeMillis() >= deadlineMs) {
                    return Result.Failed(lastReason)
                }
                when (val result = fetchJson(endpoint, proxy)) {
                    is Result.Ok -> return result
                    is Result.Failed -> lastReason = result.reason
                }
            }
            if (System.currentTimeMillis() >= deadlineMs) {
                return Result.Failed(lastReason)
            }
            when (val result = fetchIpOnly(proxy)) {
                is Result.Ok -> return result
                is Result.Failed -> lastReason = result.reason
            }
        }
        return Result.Failed(lastReason)
    }

    private fun fetchJson(
        endpoint: Endpoint,
        proxy: Proxy?
    ): Result {
        var connection: HttpsURLConnection? = null
        return try {
            connection = open(endpoint.url, proxy)
            val code = connection.responseCode
            if (code != HttpsURLConnection.HTTP_OK) {
                return Result.Failed("HTTP $code")
            }
            val body = connection.inputStream
                .bufferedReader().use { it.readText() }
            val info = endpoint.parse(JSONObject(body))
            if (info != null) {
                Result.Ok(info)
            } else {
                Result.Failed("respons tidak valid")
            }
        } catch (e: Exception) {
            Result.Failed(reasonOf(e))
        } finally {
            connection?.disconnect()
        }
    }

    /** Cadangan terakhir: IP saja tanpa provider. */
    private fun fetchIpOnly(proxy: Proxy?): Result {
        var connection: HttpsURLConnection? = null
        return try {
            connection = open("https://api.ipify.org", proxy)
            val code = connection.responseCode
            if (code != HttpsURLConnection.HTTP_OK) {
                return Result.Failed("HTTP $code")
            }
            val ip = connection.inputStream
                .bufferedReader().use { it.readText() }.trim()
            val info = infoOrNull(ip, "")
            if (info != null) {
                Result.Ok(info)
            } else {
                Result.Failed("respons tidak valid")
            }
        } catch (e: Exception) {
            Result.Failed(reasonOf(e))
        } finally {
            connection?.disconnect()
        }
    }

    private fun open(
        urlText: String,
        proxy: Proxy?
    ): HttpsURLConnection {
        val url = URL(urlText)
        val connection = (if (proxy != null) {
            url.openConnection(proxy)
        } else {
            url.openConnection()
        }) as HttpsURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.requestMethod = "GET"
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Luwaklieuk")
        connection.setRequestProperty(
            "Accept", "application/json, text/plain"
        )
        return connection
    }

    private fun reasonOf(e: Exception): String =
        e.message?.takeIf { it.isNotBlank() }
            ?: e.javaClass.simpleName

    private fun infoOrNull(
        rawIp: String,
        rawProvider: String
    ): Info? {
        val ip = rawIp.trim()
        if (!isIpLiteral(ip)) return null
        return Info(ip, rawProvider.trim().take(80))
    }

    /**
     * Literal IPv4 (oktet 0-255) atau IPv6. IPv6 dicek
     * karakternya dulu supaya InetAddress.getByName tidak
     * pernah melakukan lookup DNS untuk hostname.
     */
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
}
