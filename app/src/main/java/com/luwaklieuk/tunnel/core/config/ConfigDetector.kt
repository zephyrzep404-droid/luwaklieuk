package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.config.importers.DarkTunnelImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpCustomImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpInjectorImporter
import com.luwaklieuk.tunnel.core.config.importers.JsonLenient
import com.luwaklieuk.tunnel.core.config.importers.LuwakImporter
import com.luwaklieuk.tunnel.core.config.importers.OpenJsonImporter
import com.luwaklieuk.tunnel.core.config.importers.OpenVpnImporter
import com.luwaklieuk.tunnel.core.config.importers.UriImporter
import org.json.JSONObject

/**
 * Pilih importer: isi yang jelas dulu, lalu ekstensi, lalu
 * sniffing isi.
 *
 * Urutan:
 * 1. Awalan isi "darktunnel://" -> DarkTunnel, apa pun
 *    ekstensinya (format .dark asli terverifikasi).
 * 2. Link URI standar (vmess/vless/trojan/ss/ssh) di teks
 *    -> UriImporter (file teks / clipboard-like). Ini
 *    sebelum ekstensi supaya file .txt/.hc berisi link
 *    tetap terbaca; importer .hc/.ehi juga menangani URI
 *    sendiri kalau dipanggil langsung.
 * 3. Ekstensi dikenal -> importer-nya (.lwk, .hc/.oc,
 *    .ehi/.enc/.bin/.ehil, .dark/.dtunnel/.dt).
 * 4. Sniffing isi: JSON object (atau Base64-JSON) -> coba
 *    DarkTunnel lenient lalu HTTP Custom lenient; terima
 *    yang menghasilkan config valid. Pesan "terkunci"
 *    spesifik diteruskan apa adanya.
 * 5. Selain itu -> gagal spesifik: format apa saja yang
 *    diterima + jalan keluar.
 */
object ConfigDetector {

    private val importers: List<ConfigImporter> = listOf(
        LuwakImporter(),
        HttpCustomImporter(),
        HttpInjectorImporter(),
        DarkTunnelImporter(),
        OpenVpnImporter(),
        UriImporter()
    )

    fun import(fileName: String, bytes: ByteArray): ImportResult {
        val text = bytes.decodeToString()
        val trimmed = text.trimStart()

        // 1. Awalan darktunnel:// = DarkTunnel.
        if (trimmed.startsWith("darktunnel://", ignoreCase = true)) {
            return importerFor(ConfigFormat.DARK_TUNNEL).import(fileName, bytes)
        }
        // 2. Link URI standar di teks (clipboard-like).
        //    Hanya kalau teksnya memang diawali/diisi link —
        //    findUri mencari per baris, jadi file JSON yang
        //    kebetulan mengandung string URI di dalamnya
        //    tidak ikut teralihkan (baris JSON tidak diawali
        //    skema URI).
        if (UriImporter.findUri(text) != null && !trimmed.startsWith("{")) {
            return importerFor(ConfigFormat.URI_LINK).import(fileName, bytes)
        }
        // 2b. Akun UDP Custom polos di teks
        //     (host:1-65535@username:password atau
        //     host:port@username:password) — sebelum ekstensi
        //     supaya file .txt/akun apa pun terbaca; JSON
        //     dikecualikan (akun gabungan di dalam JSON urusan
        //     importer JSON-nya). Engine belum jalan, catatan
        //     impor mengatakannya (UdpCustom.ENGINE_NOTE).
        if (!trimmed.startsWith("{") &&
            UdpCustom.findAccount(text) != null
        ) {
            return importerFor(ConfigFormat.URI_LINK).import(fileName, bytes)
        }
        // 2c. Profil OpenVPN di teks (remote + penanda
        //     client/dev/proto/CA) — sebelum ekstensi supaya
        //     .txt/tanpa ekstensi tetap terbaca. JSON
        //     dikecualikan di looksLikeOvpn.
        if (OpenVpn.looksLikeOvpn(text)) {
            return importerFor(ConfigFormat.OPEN_VPN).import(fileName, bytes)
        }
        // 3. Ekstensi dikenal -> importer-nya langsung.
        ConfigFormat.fromFileName(fileName)?.let { format ->
            return importerFor(format).import(fileName, bytes)
        }
        // 4. Sniffing isi JSON / Base64-JSON.
        val jsonText = when {
            trimmed.startsWith("{") -> trimmed
            else -> JsonLenient.decodeBase64Text(trimmed)
                ?.trimStart()
                ?.takeIf { it.startsWith("{") }
        }
        if (jsonText != null && isJsonObject(jsonText)) {
            // Export JSON terbuka (HTTP Custom/Injector/
            // Encrypted*) dikenali dari isi, apa pun
            // ekstensinya (.json/.txt/tanpa ekstensi).
            try {
                OpenJsonImporter.parse(
                    fileName, JSONObject(jsonText), ConfigFormat.HTTP_CUSTOM
                )?.let { return it }
            } catch (e: Exception) {
                // Lanjut sniffing di bawah.
            }
            val jsonBytes = jsonText.encodeToByteArray()
            val darkResult = importerFor(ConfigFormat.DARK_TUNNEL)
                .import(fileName, jsonBytes)
            if (darkResult is ImportResult.Success) return darkResult
            if (darkResult is ImportResult.Failure &&
                "terkunci" in darkResult.reason
            ) return darkResult
            val httpResult = importerFor(ConfigFormat.HTTP_CUSTOM)
                .import(fileName, jsonBytes)
            if (httpResult is ImportResult.Success) return httpResult
            return ImportResult.Failure(
                fileName,
                "File terbaca sebagai JSON, tapi field server tidak ditemukan " +
                    "di dalamnya. Periksa isi file config-nya, minta versi " +
                    "unlock ke pembuatnya, atau isi manual di Config."
            )
        }
        // 5. Tidak dikenal sama sekali.
        return ImportResult.Failure(
            fileName,
            "Format tidak dikenali. Luwaklieuk menerima .lwk, .hc/.oc, " +
                ".dark/.dtunnel/.dt, file .ehi/.enc/.bin/.ehil (terkunci — " +
                "akan dijelaskan), link vmess://, vless://, trojan://, " +
                "ss://, ssh://, hysteria2://, profil OpenVPN .ovpn, " +
                "dan akun UDP Custom " +
                "host:1-65535@username:password. Periksa file-nya atau " +
                "isi manual di Config."
        )
    }

    private fun importerFor(format: ConfigFormat): ConfigImporter =
        importers.first { it.format == format }

    private fun isJsonObject(text: String): Boolean = try {
        JSONObject(text)
        true
    } catch (e: Exception) {
        false
    }
}
