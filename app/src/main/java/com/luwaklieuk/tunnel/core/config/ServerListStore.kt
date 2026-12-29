package com.luwaklieuk.tunnel.core.config

import android.content.Context
import android.content.SharedPreferences
import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.safeString
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Daftar server (multi-config) — tersimpan lokal di HP,
 * SharedPreferences "luwaklieuk_server_list". Sejak
 * 0.1.47 JSON daftar dienkripsi AES-GCM kunci Android
 * Keystore ([ConfigCrypto]); data polos versi lama
 * dimigrasi sekali saat init sesudah verifikasi
 * enkripsi-dekripsi bolak-balik cocok. Bila dekripsi
 * gagal, nilai mentah TIDAK ditimpa (dicadangkan ke key
 * backup sebelum persist berikutnya) supaya konfig user
 * tidak hilang diam-diam.
 *
 * - Satu key menyimpan JSONArray string berisi semua entri,
 *   satu key menyimpan id config yang aktif.
 * - Key JSON tiap config SAMA seperti LuwakImporter (.lwk):
 *   "name", "mode", "server_host", "server_port",
 *   "ssh_username", "ssh_password", "payload", "sni",
 *   "proxy_host", "proxy_port", "custom_ip", "dns_server",
 *   "expired_in_days" + key tambahan "id", "favorite",
 *   "added_at", "source_format", "ws_use_framing",
 *   "socks_port".
 * - fromJson toleran: field hilang -> default yang sama
 *   seperti LuwakConfig / importer; entri rusak -> dilewati,
 *   jangan crash. Entri mode terhapus (UDP Custom/Psiphon)
 *   atau mode tak dikenal DILEWATI + dicatat di
 *   [skippedOnLastFromJson] dan [loadWarning] — tidak
 *   crash, tidak diam-diam jadi SSH_WEBSOCKET; data lama
 *   mentah dicadangkan sebelum persist berikutnya menimpa
 *   daftar, jadi entri itu tidak hilang tanpa jejak.
 *
 * ATURAN DEDUP (kunci = serverHost lowercase + serverPort +
 * mode + protokol/transport/TLS/path/SNI/metode + hash
 * kredensial/payload/raw — 0.1.24: akun VMess TLS vs
 * non-TLS vs gRPC di host:port sama TIDAK lagi saling
 * menghapus; hanya config yang benar-benar sama yang
 * ter-dedup):
 * - Hanya berlaku kalau serverHost tidak kosong.
 * - Impor yang kuncinya sama dengan entri yang sudah ada
 *   MENGGANTIKAN isi config entri itu, MEMPERTAHANKAN id +
 *   status favorit lama, dan menjadi aktif.
 * - Config manual kosong (host kosong) tidak pernah
 *   ter-dedup — selalu jadi entri baru.
 *
 * Urutan tampilan: favorit dulu, lalu addedAtMillis
 * terbaru dulu.
 *
 * init(context) dipanggil MainActivity.onCreate. Sebelum
 * init, operasi tetap jalan
 * di memori supaya ViewModel tidak crash — persistensi
 * menyusul setelah init.
 */
data class StoredServer(
    val id: String,
    val config: LuwakConfig,
    val favorite: Boolean,
    val addedAtMillis: Long,
    /**
     * Hasil Auto Ping terakhir: rata-rata ping host (ms), atau
     * null kalau belum pernah dicek / host tidak merespons
     * (timeout) / host kosong dilewati. Bedakan "belum dicek"
     * vs "timeout" lewat [lastPingAtMillis].
     */
    val lastPingMs: Int? = null,
    /** Waktu Auto Ping terakhir untuk entri ini; null = belum pernah. */
    val lastPingAtMillis: Long? = null
)

object ServerListStore {

    private const val PREFS_NAME = "luwaklieuk_server_list"
    private const val KEY_SERVERS = "servers"
    private const val KEY_ACTIVE_ID = "active_id"
    private const val KEY_SERVERS_BACKUP = "servers_unreadable_backup"

    private var prefs: SharedPreferences? = null

    private var servers: List<StoredServer> = emptyList()
    private var activeId: String? = null

    /** True bila daftar tersimpan terenkripsi (0.1.47). */
    @Volatile
    var storageEncrypted: Boolean = false
        private set

    /**
     * Nilai terenkripsi yang gagal didekripsi saat init.
     * Selama ini terisi, persist pertama mencadangkannya
     * ke [KEY_SERVERS_BACKUP] sebelum menimpa key utama.
     */
    private var unreadableRaw: String? = null

    /**
     * Peringatan daftar tersimpan tidak terbaca (batch 5
     * kelompok C): terisi bila dekripsi/parse daftar
     * gagal sehingga daftar tampil kosong PADAHAL ada
     * data tersimpan — UI wajib menampilkannya, daftar
     * kosong tanpa peringatan membuat user mengira
     * konfig-nya hilang begitu saja. Null = daftar
     * terbaca normal (termasuk memang kosong).
     * Ditampilkan di Utilitas + Diagnostik; halaman
     * Daftar Server bisa membaca properti ini juga.
     */
    @Volatile
    var loadWarning: String? = null
        private set

    /**
     * Deskripsi entri yang dilewati/diabaikan sebagian pada
     * [fromJson] terakhir: konfig mode terhapus (UDP
     * Custom/Psiphon), mode tak dikenal, dan field mode
     * terhapus non-kosong pada entri mode yang masih
     * didukung. Kosong = semua entri terbaca utuh.
     * ConfigBackup membacanya sesudah fromJson supaya
     * pemulihan cadangan menyebut penolakannya jelas.
     */
    @Volatile
    var skippedOnLastFromJson: List<String> = emptyList()
        private set

    fun init(context: Context) {
        // Pertahanan 0.1.34: init di jalur startup tidak
        // boleh melempar. Kegagalan baca = daftar kosong di
        // memori; prefs tersimpan TIDAK ditimpa di sini.
        runCatching {
            prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs?.safeString(KEY_SERVERS, "") ?: ""
            // Init ulang (MainActivity/widget): mulai dari
            // keadaan bersih, peringatan diisi lagi di
            // bawah bila memang masih gagal dibaca.
            loadWarning = null
            unreadableRaw = null
            skippedOnLastFromJson = emptyList()
            when {
                raw.isBlank() -> {
                    servers = emptyList()
                    storageEncrypted = false
                }
                ConfigCrypto.isEncrypted(raw) -> {
                    val plain = ConfigCrypto.decrypt(raw)
                    if (plain != null) {
                        servers = fromJson(plain)
                        storageEncrypted = true
                        if (skippedOnLastFromJson.isNotEmpty()) {
                            // Entri mode terhapus/tak dikenal
                            // dilewati: data mentah lama
                            // dicadangkan sebelum persist
                            // berikutnya, peringatan jelas.
                            unreadableRaw = raw
                            loadWarning = skippedWarning()
                        } else if (servers.isEmpty() &&
                            plain.trim() != "[]"
                        ) {
                            unreadableRaw = raw
                            loadWarning = unreadableWarning(
                                "isi daftar hasil dekripsi " +
                                    "tidak terbaca sebagai " +
                                    "daftar server"
                            )
                        }
                    } else {
                        // Dekripsi gagal (kunci hilang/data
                        // rusak): daftar tampil kosong TAPI
                        // nilai mentah dipertahankan untuk
                        // dicadangkan, tidak ditimpa di sini,
                        // dan user diberi peringatan jujur
                        // (bukan daftar kosong diam-diam).
                        servers = emptyList()
                        storageEncrypted = false
                        unreadableRaw = raw
                        loadWarning = unreadableWarning(
                            "daftar server tersimpan gagal " +
                                "didekripsi (kunci/data rusak)"
                        )
                    }
                }
                else -> {
                    // Data polos versi lama: baca dulu,
                    // lalu migrasi ke terenkripsi hanya
                    // bila enkripsi terbukti bisa dibaca
                    // balik persis sama.
                    servers = fromJson(raw)
                    if (skippedOnLastFromJson.isNotEmpty()) {
                        loadWarning = skippedWarning()
                        unreadableRaw = raw
                    } else if (servers.isEmpty() &&
                        raw.trim() != "[]"
                    ) {
                        loadWarning = unreadableWarning(
                            "daftar server tersimpan tidak " +
                                "terbaca sebagai daftar server"
                        )
                        unreadableRaw = raw
                    }
                    val encrypted = ConfigCrypto.encrypt(raw)
                    if (loadWarning == null &&
                        encrypted != null &&
                        ConfigCrypto.decrypt(encrypted) == raw
                    ) {
                        prefs?.edit()
                            ?.putString(KEY_SERVERS, encrypted)
                            ?.apply()
                        storageEncrypted = true
                    } else {
                        // Keystore tidak tersedia: tetap
                        // polos, konfig tidak hilang.
                        storageEncrypted = false
                    }
                }
            }
            activeId = prefs?.safeString(KEY_ACTIVE_ID, null)
        }.onFailure {
            servers = emptyList()
            activeId = null
            loadWarning = unreadableWarning(
                "daftar server tersimpan gagal dibaca"
            )
        }
        // Id aktif yang tidak ada di daftar (misal entri dihapus)
        // tidak dipakai — pemanggil melihat daftar kosong/null.
        if (activeId != null && servers.none { it.id == activeId }) {
            activeId = null
        }
    }

    /** Peringatan entri tersimpan yang dilewati saat baca. */
    private fun skippedWarning(): String =
        "Peringatan: " +
            skippedOnLastFromJson.joinToString("; ") +
            ". Konfig mode terhapus tidak ditampilkan dan " +
            "tidak diubah jadi mode lain. Data lama TIDAK " +
            "dihapus sekarang — dicadangkan sebelum " +
            "penyimpanan berikutnya menimpa daftar. Hapus " +
            "konfig itu dari cadangan lama atau buat ulang " +
            "dengan mode yang didukung."

    private fun unreadableWarning(cause: String): String =
        "Peringatan: $cause — daftar tampil kosong, " +
            "tetapi data lama TIDAK dihapus. Data lama " +
            "dicadangkan sebelum penyimpanan berikutnya " +
            "menimpa daftar. Jangan hapus data aplikasi; " +
            "laporkan ke pengembang bila konfig " +
            "seharusnya masih ada."

    /** Daftar sudah terurut: favorit dulu, lalu terbaru dulu. */
    fun load(): List<StoredServer> = sortServers(servers)

    fun loadActiveId(): String? = activeId

    /**
     * Simpan daftar; true = benar-benar tersimpan
     * terenkripsi. 0.2.39 point 3: enkripsi gagal =
     * simpan DITOLAK (false) — keadaan di memori dan
     * nilai tersimpan lama tidak ditimpa, dan daftar
     * baru TIDAK ditulis polos. Pemanggil wajib
     * memeriksa hasil ini dan mengabari user; jangan
     * menampilkan keadaan baru seolah tersimpan.
     * Data polos versi lama yang sudah ada tidak
     * disentuh di sini.
     */
    fun save(
        servers: List<StoredServer>,
        activeId: String?
    ): Boolean {
        if (!persist(servers, activeId)) return false
        this.servers = servers
        this.activeId = activeId
        return true
    }

    /** Pesan jujur bila simpan ditolak enkripsi. */
    const val SAVE_REJECTED_MESSAGE: String =
        "Gagal menyimpan: enkripsi daftar server gagal " +
            "di perangkat ini, jadi perubahan TIDAK " +
            "disimpan dan tidak ditulis tanpa enkripsi. " +
            "Daftar lama tetap seperti sebelumnya. " +
            "Coba lagi; bila tetap gagal, cadangkan " +
            "konfig dan laporkan ke pengembang." 

    /**
     * Kunci dedup (0.1.24 diperhalus, antrean 5 diperluas):
     * host + port + mode + SEMUA field yang mengubah cara
     * connect atau keamanannya — protokol/transport/TLS/
     * REALITY/path/serviceName/host/ALPN, metode gabungan,
     * allowInsecure, sniVersion, sshMode, proxy (+auth/
     * skema), SlowDNS/DNSTT, V2Ray security/flow/method/
     * alterId/mux, kunci REALITY/WireGuard, plugin
     * Shadowsocks, Hysteria2 (auth/obfs/insecure/pin/
     * bandwidth), WireGuard address/allowed/MTU, DNS,
     * customIp, UDPGW, dan hash
     * kredensial/payload/raw. Konfig yang hanya beda
     * allowInsecure / pin / kunci TIDAK lagi dianggap
     * duplikat yang boleh menimpa diam-diam.
     *
     * Yang sengaja TIDAK ikut: nama, promo, masa berlaku,
     * pesan pembuat, catatan impor, sumber file (beda label/
     * promo tetap kena dialog dedup, tidak hilang diam-diam),
     * dan field lokal/sesi (socksPort, localHttpPort,
     * localSocksUser/Pass, insecureConfirmed,
     * customDnsEnabled).
     *
     * Hash SHA-256 ber-prefix panjang per field (bukan
     * hashCode 32-bit lama yang bisa bertabrakan dan
     * menggabung dua kredensial berbeda). Null kalau host
     * kosong dan tidak ada raw JSON/profil OpenVPN.
     */
    fun dedupKey(config: LuwakConfig): String? {
        if (config.serverHost.isBlank() &&
            config.rawV2rayJson.isBlank() &&
            config.rawOvpnConfig.isBlank()
        ) {
            return null
        }
        val fields = listOf(
            config.serverHost.trim().lowercase(),
            config.serverPort.toString(),
            config.mode.name,
            config.sshUsername,
            config.sshPassword,
            config.payload,
            config.sni.trim().lowercase(),
            config.proxyHost.trim().lowercase(),
            config.effectiveProxyPort.toString(),
            config.proxyScheme.trim().lowercase(),
            config.proxyUsername,
            config.proxyPassword,
            config.customIp.trim(),
            config.dnsServer.trim(),
            config.dnsServer2.trim(),
            config.wsUseFraming.toString(),
            config.v2rayProtocol.name,
            config.v2rayTransport.name,
            config.v2rayTls.toString(),
            config.v2rayReality.toString(),
            config.v2rayUuid,
            config.v2rayAlterId.toString(),
            config.v2raySecurity,
            config.v2rayFlow,
            config.v2rayPassword,
            config.v2rayMethod,
            config.v2rayPath,
            config.v2rayHost.trim().lowercase(),
            config.v2rayServiceName,
            config.v2rayAlpn,
            config.v2rayRealityPublicKey,
            config.v2rayRealityShortId,
            config.v2rayRealityFingerprint,
            config.v2rayWireguardPrivateKey,
            config.v2rayWireguardPublicKey,
            config.v2rayWireguardPresharedKey,
            config.v2rayMux.toString(),
            config.ssPlugin,
            config.wireguardAddress.trim(),
            config.wireguardAllowedIps.trim(),
            config.wireguardMtu.toString(),
            config.hysteriaAuth,
            config.hysteriaObfsType,
            config.hysteriaObfsPassword,
            config.hysteriaInsecure.toString(),
            config.hysteriaUpMbps.toString(),
            config.hysteriaDownMbps.toString(),
            config.hysteriaPortRange,
            config.hysteriaPinSha256,
            config.rawOvpnConfig,
            config.rawV2rayJson,
            config.dnsttServerName.trim().lowercase(),
            config.dnsttPublicKey,
            config.dnsttUdpDnsHost.trim(),
            config.dnsttUdpDnsPort.toString(),
            config.effectiveSlowDnsType.name,
            config.effectiveSlowDnsResolver,
            // Batch 5 kelompok C: tipe record SlowDNS
            // mengubah cara CONNECT (AUTO jalan, NULL/TXT
            // eksplisit gagal jujur) — dulu terlewat dari
            // dedup, jadi impor yang hanya beda record
            // bisa menimpa entri lama diam-diam.
            config.slowDnsRecord.name,
            config.slowDnsMtu.toString(),
            config.usePayload.toString(),
            config.useEnhanced.toString(),
            config.payloadEnhanced.toString(),
            config.useTls.toString(),
            config.useSlowDns.toString(),
            config.sshMode.name,
            config.sniVersion,
            config.allowInsecure.toString(),
            config.udpGwHost.trim(),
            config.effectiveUdpGwPort.toString()
        )
        val digest = java.security.MessageDigest
            .getInstance("SHA-256")
        for (field in fields) {
            val bytes = field.toByteArray(Charsets.UTF_8)
            digest.update(bytes.size.toString().toByteArray())
            digest.update(0)
            digest.update(bytes)
            digest.update(0)
        }
        val hash = digest.digest()
            .joinToString("") { "%02x".format(it) }
        return config.serverHost.trim().lowercase() + "|" +
            config.serverPort + "|" + config.mode.name +
            "|" + hash
    }

    fun sortServers(servers: List<StoredServer>): List<StoredServer> =
        servers.sortedWith(
            compareByDescending<StoredServer> { it.favorite }
                .thenByDescending { it.addedAtMillis }
        )

    fun newId(): String = UUID.randomUUID().toString()

    private fun persist(
        newServers: List<StoredServer>,
        newActiveId: String?
    ): Boolean {
        // Sebelum init: keadaan di memori saja (komentar
        // kelas) — belum ada prefs untuk ditulis.
        val editor = prefs?.edit() ?: return true
        val plain = toJson(newServers)
        // Enkripsi + verifikasi bolak-balik sebelum
        // menulis. 0.2.39 point 3: gagal = tolak simpan,
        // JANGAN turun menulis polos dan jangan timpa
        // nilai lama.
        val encrypted = ConfigCrypto.encrypt(plain)
        if (encrypted == null ||
            ConfigCrypto.decrypt(encrypted) != plain
        ) {
            storageEncrypted = false
            loadWarning = SAVE_REJECTED_MESSAGE
            return false
        }
        val value = encrypted
        storageEncrypted = true
        if (loadWarning == SAVE_REJECTED_MESSAGE) {
            loadWarning = null
        }
        // Cadangkan dulu nilai lama yang tidak terbaca
        // sebelum key utama ditimpa (0.1.47).
        unreadableRaw?.let { raw ->
            editor.putString(KEY_SERVERS_BACKUP, raw)
            unreadableRaw = null
            // Peringatan tidak hilang diam-diam sesudah
            // backup: user tetap tahu daftar lama tidak
            // terbaca dan cadangannya tersimpan.
            loadWarning =
                "Peringatan: daftar server lama yang " +
                    "tidak terbaca / berisi konfig mode " +
                    "terhapus sudah dicadangkan sebelum " +
                    "daftar baru disimpan. Konfig lama " +
                    "belum tentu bisa dipulihkan — " +
                    "laporkan ke pengembang bila masih " +
                    "dibutuhkan."
        }
        editor
            .putString(KEY_SERVERS, value)
            .putString(KEY_ACTIVE_ID, newActiveId)
            .apply()
        return true
    }

    fun toJson(servers: List<StoredServer>): String {
        val array = JSONArray()
        for (entry in servers) {
            val config = entry.config
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("favorite", entry.favorite)
            obj.put("added_at", entry.addedAtMillis)
            // Hasil Auto Ping — hanya ditulis kalau ada, supaya
            // entri lama tetap ringkas; pembaca menoleransi
            // key yang hilang (default null).
            if (entry.lastPingMs != null) {
                obj.put("last_ping_ms", entry.lastPingMs)
            }
            if (entry.lastPingAtMillis != null) {
                obj.put("last_ping_at", entry.lastPingAtMillis)
            }
            obj.put("name", config.name)
            obj.put("mode", config.mode.name)
            obj.put("server_host", config.serverHost)
            obj.put("server_port", config.serverPort)
            obj.put("ssh_username", config.sshUsername)
            obj.put("ssh_password", config.sshPassword)
            obj.put("payload", config.payload)
            obj.put("sni", config.sni)
            obj.put("proxy_host", config.proxyHost)
            obj.put("proxy_port", config.proxyPort)
            obj.put("custom_ip", config.customIp)
            obj.put("dns_server", config.dnsServer)
            obj.put("dns_server_2", config.dnsServer2)
            obj.put("proxy_username", config.proxyUsername)
            obj.put("proxy_password", config.proxyPassword)
            obj.put("ws_use_framing", config.wsUseFraming)
            obj.put("socks_port", config.socksPort)
            // V2Ray — kalau tidak disimpan, kredensial V2Ray hilang
            // saat aplikasi di-restart (dan config yang diaktifkan
            // kembali dari daftar jadi gagal validasi).
            obj.put("v2ray_protocol", config.v2rayProtocol.name)
            obj.put("v2ray_transport", config.v2rayTransport.name)
            obj.put("v2ray_tls", config.v2rayTls)
            obj.put("v2ray_reality", config.v2rayReality)
            obj.put("v2ray_uuid", config.v2rayUuid)
            obj.put("v2ray_alter_id", config.v2rayAlterId)
            obj.put("v2ray_security", config.v2raySecurity)
            obj.put("v2ray_flow", config.v2rayFlow)
            obj.put("v2ray_password", config.v2rayPassword)
            obj.put("v2ray_method", config.v2rayMethod)
            obj.put("v2ray_path", config.v2rayPath)
            obj.put("v2ray_host", config.v2rayHost)
            obj.put("v2ray_service_name", config.v2rayServiceName)
            obj.put("v2ray_reality_public_key", config.v2rayRealityPublicKey)
            obj.put("v2ray_reality_short_id", config.v2rayRealityShortId)
            obj.put("v2ray_reality_fingerprint", config.v2rayRealityFingerprint)
            obj.put("v2ray_wireguard_private_key", config.v2rayWireguardPrivateKey)
            obj.put("v2ray_wireguard_public_key", config.v2rayWireguardPublicKey)
            obj.put("v2ray_wireguard_preshared_key", config.v2rayWireguardPresharedKey)
            obj.put("ss_plugin", config.ssPlugin)
            obj.put("wireguard_address", config.wireguardAddress)
            obj.put("wireguard_allowed_ips", config.wireguardAllowedIps)
            obj.put("wireguard_mtu", config.wireguardMtu)
            // Hysteria2 standalone — auth/obfs password ikut
            // tersimpan lokal sama seperti kredensial lain.
            obj.put("hysteria_auth", config.hysteriaAuth)
            obj.put("hysteria_obfs_type", config.hysteriaObfsType)
            obj.put("hysteria_obfs_password", config.hysteriaObfsPassword)
            obj.put("hysteria_insecure", config.hysteriaInsecure)
            obj.put("hysteria_up_mbps", config.hysteriaUpMbps)
            obj.put("hysteria_down_mbps", config.hysteriaDownMbps)
            obj.put("hysteria_port_range", config.hysteriaPortRange)
            obj.put("hysteria_pin_sha256", config.hysteriaPinSha256)
            // Profil .ovpn utuh (fondasi OpenVPN 0.1.15).
            obj.put("raw_ovpn_config", config.rawOvpnConfig)
            // Metode gabungan 0.1.23.
            obj.put("use_payload", config.usePayload)
            obj.put("use_enhanced", config.useEnhanced)
            obj.put("use_tls", config.useTls)
            obj.put("use_slowdns", config.useSlowDns)
            obj.put("ssh_mode", config.sshMode.name)
            obj.put("sni_version", config.sniVersion)
            obj.put("allow_insecure", config.allowInsecure)
            obj.put("slowdns_type", config.slowDnsType.name)
            obj.put("slowdns_resolver", config.slowDnsResolver)
            obj.put("slowdns_record", config.slowDnsRecord.name)
            obj.put("slowdns_mtu", config.slowDnsMtu)
            obj.put("proxy_scheme", config.proxyScheme)
            obj.put("v2ray_alpn", config.v2rayAlpn)
            if (config.expiredInDays != null) {
                obj.put("expired_in_days", config.expiredInDays)
            }
            // Field 0.1.5 (DNSTT/pesan/raw JSON/port lokal) —
            // kalau tidak disimpan, hilang saat restart.
            obj.put("dnstt_server_name", config.dnsttServerName)
            obj.put("dnstt_public_key", config.dnsttPublicKey)
            obj.put("dnstt_udp_dns_host", config.dnsttUdpDnsHost)
            obj.put("dnstt_udp_dns_port", config.dnsttUdpDnsPort)
            obj.put("config_message", config.configMessage)
            obj.put("config_connected_message", config.configConnectedMessage)
            obj.put("raw_v2ray_json", config.rawV2rayJson)
            obj.put("udp_gw_port", config.udpGwPort)
            obj.put("udp_gw_host", config.udpGwHost)
            obj.put("local_http_port", config.localHttpPort)
            obj.put("payload_enhanced", config.payloadEnhanced || config.useEnhanced)
            obj.put("v2ray_mux", config.v2rayMux)
            obj.put("import_note", config.importNote)
            obj.put("promo_html", config.promoHtml)
            obj.put("expires_at_epoch_ms", config.expiresAtEpochMs)
            obj.put("source_format", config.sourceFormat.name)
            obj.put("source_file_name", config.sourceFileName)
            array.put(obj)
        }
        return array.toString()
    }

    fun fromJson(raw: String): List<StoredServer> {
        skippedOnLastFromJson = emptyList()
        if (raw.isBlank()) return emptyList()
        val skipped = mutableListOf<String>()
        val result = mutableListOf<StoredServer>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val entry = parseEntry(
                    array.optJSONObject(i), skipped
                ) ?: continue
                result.add(entry)
            }
        } catch (_: Exception) {
            // String rusak total -> daftar kosong, jangan crash.
            skippedOnLastFromJson = skipped
            return emptyList()
        }
        skippedOnLastFromJson = skipped
        return result
    }

    /**
     * Satu entri rusak -> null (dilewati pemanggil).
     * Entri mode terhapus (UDP Custom/Psiphon) atau mode
     * tak dikenal -> null + deskripsi ke [skipped], TIDAK
     * diam-diam jadi SSH_WEBSOCKET seperti dulu.
     */
    private fun parseEntry(
        obj: JSONObject?,
        skipped: MutableList<String>
    ): StoredServer? {
        if (obj == null) return null
        val rawMode = obj.optString("mode", "SSH_WEBSOCKET")
        val entryName = obj.optString("name").ifBlank {
            obj.optString("source_file_name", "tanpa nama")
        }
        TunnelMode.removedLabel(rawMode)?.let { label ->
            skipped.add(
                "konfig \"$entryName\" mode $label ditolak " +
                    "karena mode itu " +
                    TunnelMode.REMOVED_MARKER
            )
            return null
        }
        val mode = runCatching {
            TunnelMode.valueOf(rawMode)
        }.getOrNull() ?: run {
            skipped.add(
                "konfig \"$entryName\" mode \"$rawMode\" " +
                    "tidak dikenal dan dilewati"
            )
            return null
        }
        // Field mode terhapus non-kosong pada entri mode
        // yang masih didukung: entri tetap terbaca, field
        // lama diabaikan + dicatat (tidak hilang diam-diam
        // saat persist berikutnya).
        if (listOf(
                "udp_port_range", "psiphon_region",
                "psiphon_server_entry",
                "psiphon_server_entry_json"
            ).any { obj.optString(it).isNotBlank() }
        ) {
            skipped.add(
                "field mode terhapus (UDP Custom/Psiphon) " +
                    "pada konfig \"$entryName\" diabaikan"
            )
        }
        return try {
            val sourceFormat = runCatching {
                ConfigFormat.valueOf(obj.optString("source_format", "LUWAK"))
            }.getOrDefault(ConfigFormat.LUWAK)
            // source_file_name key baru; fallback ke "name" kalau
            // entri lama belum menyimpannya.
            val sourceFileName = obj.optString("source_file_name").ifBlank {
                obj.optString("name", "config.lwk")
            }
            val baseConfig = LuwakConfig(
                name = obj.optString("name", sourceFileName.substringBeforeLast('.')),
                mode = mode,
                serverHost = obj.optString("server_host"),
                serverPort = obj.optInt("server_port", 443),
                sshUsername = obj.optString("ssh_username"),
                sshPassword = obj.optString("ssh_password"),
                payload = obj.optString("payload"),
                sni = obj.optString("sni"),
                proxyHost = obj.optString("proxy_host"),
                proxyPort = obj.optInt("proxy_port", 0),
                customIp = obj.optString("custom_ip"),
                dnsServer = obj.optString("dns_server", "1.1.1.1"),
                dnsServer2 = obj.optString("dns_server_2"),
                proxyUsername = obj.optString("proxy_username"),
                proxyPassword = obj.optString("proxy_password"),
                wsUseFraming = obj.optBoolean("ws_use_framing", true),
                socksPort = obj.optInt("socks_port", 1080),
                expiredInDays = obj.optInt("expired_in_days", -1).takeIf { it >= 0 },
                v2rayProtocol = runCatching {
                    V2RayProtocol.valueOf(obj.optString("v2ray_protocol", "VMESS"))
                }.getOrDefault(V2RayProtocol.VMESS),
                v2rayTransport = runCatching {
                    V2RayTransport.valueOf(obj.optString("v2ray_transport", "WEBSOCKET"))
                }.getOrDefault(V2RayTransport.WEBSOCKET),
                v2rayTls = obj.optBoolean("v2ray_tls", true),
                v2rayReality = obj.optBoolean("v2ray_reality", false),
                v2rayUuid = obj.optString("v2ray_uuid"),
                v2rayAlterId = obj.optInt("v2ray_alter_id", 0),
                v2raySecurity = obj.optString("v2ray_security", "auto"),
                v2rayFlow = obj.optString("v2ray_flow"),
                v2rayPassword = obj.optString("v2ray_password"),
                v2rayMethod = ShadowsocksMethod.normalize(
                    obj.optString("v2ray_method", "aes-128-gcm")
                ),
                v2rayPath = obj.optString("v2ray_path"),
                v2rayHost = obj.optString("v2ray_host"),
                v2rayServiceName = obj.optString("v2ray_service_name"),
                v2rayRealityPublicKey = obj.optString("v2ray_reality_public_key"),
                v2rayRealityShortId = obj.optString("v2ray_reality_short_id"),
                v2rayRealityFingerprint = obj.optString("v2ray_reality_fingerprint", "chrome"),
                v2rayWireguardPrivateKey = obj.optString("v2ray_wireguard_private_key"),
                v2rayWireguardPublicKey = obj.optString("v2ray_wireguard_public_key"),
                v2rayWireguardPresharedKey = obj.optString("v2ray_wireguard_preshared_key"),
                ssPlugin = obj.optString("ss_plugin"),
                wireguardAddress = obj.optString("wireguard_address"),
                wireguardAllowedIps = obj.optString("wireguard_allowed_ips"),
                wireguardMtu = obj.optInt("wireguard_mtu"),
                sourceFormat = sourceFormat,
                sourceFileName = sourceFileName,
                // Entri lama tanpa key ini -> default kosong.
                dnsttServerName = obj.optString("dnstt_server_name"),
                dnsttPublicKey = obj.optString("dnstt_public_key"),
                dnsttUdpDnsHost = obj.optString("dnstt_udp_dns_host"),
                dnsttUdpDnsPort = obj.optInt("dnstt_udp_dns_port", 0),
                configMessage = obj.optString("config_message"),
                configConnectedMessage = obj.optString("config_connected_message"),
                rawV2rayJson = obj.optString("raw_v2ray_json"),
                udpGwPort = obj.optInt("udp_gw_port", 0),
                udpGwHost = obj.optString("udp_gw_host"),
                localHttpPort = obj.optInt("local_http_port", 0),
                payloadEnhanced = obj.optBoolean("payload_enhanced", false),
                v2rayMux = obj.optBoolean("v2ray_mux", false),
                importNote = obj.optString("import_note"),
                // Entri lama tanpa key Hysteria2 -> default kosong.
                hysteriaAuth = obj.optString("hysteria_auth"),
                hysteriaObfsType = obj.optString("hysteria_obfs_type"),
                hysteriaObfsPassword = obj.optString("hysteria_obfs_password"),
                hysteriaInsecure = obj.optBoolean("hysteria_insecure", false),
                hysteriaUpMbps = obj.optInt("hysteria_up_mbps", 0),
                hysteriaDownMbps = obj.optInt("hysteria_down_mbps", 0),
                hysteriaPortRange = obj.optString("hysteria_port_range"),
                hysteriaPinSha256 = obj.optString("hysteria_pin_sha256"),
                rawOvpnConfig = obj.optString("raw_ovpn_config"),
                promoHtml = obj.optString("promo_html"),
                expiresAtEpochMs = obj.optLong("expires_at_epoch_ms", 0L)
            )
            // Entri lama tanpa key metode: default turunan mode
            // dari baseConfig dipertahankan (migrasi aman).
            // Key lama psiphon_use_* tanpa key use_* tetap
            // menyalakan metode gabungan persis perilaku lama.
            val config = baseConfig.copy(
                usePayload = if (obj.has("use_payload")) {
                    obj.optBoolean("use_payload")
                } else {
                    baseConfig.usePayload ||
                        obj.optBoolean("psiphon_use_payload", false)
                },
                useEnhanced = if (obj.has("use_enhanced")) {
                    obj.optBoolean("use_enhanced")
                } else {
                    baseConfig.useEnhanced
                },
                useTls = if (obj.has("use_tls")) {
                    obj.optBoolean("use_tls")
                } else {
                    baseConfig.useTls ||
                        obj.optBoolean("psiphon_use_tls", false)
                },
                useSlowDns = if (obj.has("use_slowdns")) {
                    obj.optBoolean("use_slowdns")
                } else {
                    baseConfig.useSlowDns ||
                        obj.optBoolean("psiphon_use_slowdns", false)
                },
                sshMode = runCatching {
                    SshMode.valueOf(obj.optString("ssh_mode", "STANDARD"))
                }.getOrDefault(SshMode.STANDARD),
                sniVersion = obj.optString("sni_version"),
                allowInsecure = obj.optBoolean("allow_insecure", false),
                slowDnsType = runCatching {
                    SlowDnsType.valueOf(obj.optString("slowdns_type", "AUTO"))
                }.getOrDefault(SlowDnsType.AUTO),
                slowDnsResolver = obj.optString("slowdns_resolver"),
                slowDnsRecord = runCatching {
                    SlowDnsRecord.valueOf(
                        obj.optString("slowdns_record", "AUTO")
                    )
                }.getOrDefault(SlowDnsRecord.AUTO),
                slowDnsMtu = obj.optInt("slowdns_mtu", 0),
                proxyScheme = obj.optString("proxy_scheme"),
                v2rayAlpn = obj.optString("v2ray_alpn")
            )
            StoredServer(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                config = config,
                favorite = obj.optBoolean("favorite", false),
                addedAtMillis = obj.optLong("added_at", System.currentTimeMillis()),
                // Data lama tanpa key ini -> null (belum pernah
                // Auto Ping), tetap terbaca.
                lastPingMs = obj.optInt("last_ping_ms", -1).takeIf { it >= 0 },
                lastPingAtMillis = obj.optLong("last_ping_at", 0L).takeIf { it > 0 }
            )
        } catch (_: Exception) {
            null
        }
    }
}
