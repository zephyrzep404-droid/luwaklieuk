package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.config.UdpCustom
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import com.luwaklieuk.tunnel.core.v2ray.V2RayConfigBuilder
import com.luwaklieuk.tunnel.core.v2ray.V2RayCore
import libv2ray.CoreController

/**
 * Engine berbasis Xray-core (libv2ray AAR 2dust/AndroidLibXrayLite
 * v26.12.11, diunduh saat build): V2Ray, Shadowsocks standalone,
 * dan WireGuard standalone — ketiganya outbound Xray yang sama,
 * beda protokol yang dipaksakan + baris log khasnya.
 *
 * Alur bersama:
 *  1. prepare() memaksakan protokol outbound sesuai mode
 *     (chip Home bisa saja menyalin protokol UI V2Ray yang
 *     tidak relevan — mode standalone tidak boleh ikut-ikutan).
 *  2. Validasi config per protokol (UUID/password/key kosong,
 *     plugin Shadowsocks, kunci WireGuard tidak valid ->
 *     Failed jujur, jangan pura-pura connect).
 *  3. V2RayConfigBuilder membangun config JSON Xray.
 *  4. CoreController.startLoop(json, 0): 0 = TANPA TUN
 *     (mode proxy-only). TUN tetap dipegang LuwakVpnService +
 *     hev, yang meneruskan trafik ke SOCKS inbound core di
 *     127.0.0.1:{socksPort} (jalur yang sama seperti SSH).
 *     startLoop() TIDAK blocking (sumber Go: startCore parse +
 *     Start lalu return), jadi start() boleh memanggilnya
 *     langsung di thread background service, lalu cek
 *     getIsRunning().
 *  5. stop() -> controller.stopLoop().
 *
 * V2RayCore.init() dipanggil MainActivity.onCreate dan
 * LuwakVpnService sebelum engine jalan (idempotent).
 * Kalau core belum ter-init / .so tidak termuat, start()
 * menangkap Throwable dan mengembalikan Failed yang jelas.
 *
 * JUJUR: "Started" artinya core jalan dan SOCKS siap — BUKAN
 * server sudah menerima kredensial. Xray tidak handshake saat
 * start; koneksi ke server terjadi per permintaan trafik.
 * Password/UUID/kunci salah bisa tampak Connected tanpa
 * trafik mengalir. Lihat batasan di docs/V2RAY_CORE.md.
 */
abstract class XrayCoreEngine : BaseTunnelEngine() {

    /** Paksa protokol outbound + bersihkan flag yang tidak relevan. */
    protected abstract fun prepare(config: LuwakConfig): LuwakConfig

    /** Baris log khas mode, sesudah logInit. */
    protected abstract fun modeLog(config: LuwakConfig): String

    /**
     * True = config membawa JSON Xray mentah yang harus
     * diumpan utuh ke core (hanya V2RayEngine; standalone
     * Shadowsocks/WireGuard selalu jalur field).
     */
    protected open fun useRawJson(config: LuwakConfig): Boolean = false

    @Volatile
    private var controller: CoreController? = null

    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        val prepared = prepare(config)
        // Jalur raw JSON (0.1.17): validasi + sanitasi
        // RawV2rayJson menggantikan validate/build field.
        // Chip protokol/transport/TLS Home + field V2Ray
        // TIDAK dipakai — log mengatakannya eksplisit.
        var rawJson: String? = null
        if (useRawJson(prepared)) {
            when (val result = RawV2rayJson.prepare(
                prepared.rawV2rayJson,
                prepared.socksPort,
                prepared.dnsServer,
                prepared.dnsServer2
            )) {
                is RawV2rayJson.Result.Invalid -> {
                    onLog(
                        LogLine(
                            "Connection failed: ${result.reason}",
                            LogKind.PINK
                        )
                    )
                    return EngineResult.Failed(result.reason)
                }
                is RawV2rayJson.Result.Ready -> {
                    rawJson = result.json
                    logInit(prepared, onLog)
                    onLog(
                        LogLine(
                            "V2Ray JSON mentah: outbound utama " +
                                "${result.summary.protocol} " +
                                "${result.summary.host}:" +
                                "${result.summary.port} — JSON diumpan " +
                                "utuh ke core, inbound diganti SOCKS " +
                                "lokal; chip protokol/transport/TLS " +
                                "Home + field V2Ray diabaikan" +
                                if (prepared.v2rayMux) {
                                    "; Mux config juga diabaikan " +
                                        "(JSON mentah yang menentukan)"
                                } else {
                                    ""
                                },
                            LogKind.CYAN
                        )
                    )
                    result.notes.forEach { note ->
                        onLog(LogLine("JSON mentah: $note", LogKind.NORMAL))
                    }
                }
            }
        } else {
            val problem = V2RayConfigBuilder.validate(prepared)
            if (problem != null) {
                onLog(LogLine("Connection failed: $problem", LogKind.PINK))
                return EngineResult.Failed(problem)
            }
            logInit(prepared, onLog)
            onLog(LogLine(modeLog(prepared), LogKind.CYAN))
        }
        val t0 = System.currentTimeMillis()
        return try {
            onLog(LogLine("$modeName core: Xray ${V2RayCore.version()}", LogKind.NORMAL))
            val json = rawJson ?: V2RayConfigBuilder.build(prepared)
            val c = V2RayCore.newController(onLog)
            // Simpan dulu ke field SEBELUM startLoop — supaya kalau
            // startLoop melempar, jalur catch tetap bisa stopLoop().
            controller = c
            c.startLoop(json, 0)
            if (!c.isRunning) {
                val reason = "$modeName core tidak jalan setelah startLoop (tanpa pesan error)"
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                stopController()
                return EngineResult.Failed(reason)
            }
            val ms = System.currentTimeMillis() - t0
            // ms = waktu START core (lokal), bukan latensi jaringan.
            onLog(
                LogLine(
                    "$modeName outbound siap • SOCKS 127.0.0.1:${prepared.socksPort} " +
                        "• start ${ms}ms — server belum tentu menerima " +
                        "kredensial, buktikan lewat trafik/statistik",
                    LogKind.CYAN
                )
            )
            EngineResult.Started
        } catch (e: Throwable) {
            stopController()
            val reason = e.message ?: "$modeName gagal: ${e.javaClass.simpleName}"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            EngineResult.Failed(reason)
        }
    }

    override fun stop() {
        stopController()
    }

    private fun stopController() {
        try {
            controller?.stopLoop()
        } catch (_: Throwable) {
        }
        controller = null
    }
}

/**
 * Engine V2Ray — protokol/transport/TLS/REALITY dari config
 * + UI Home, ATAU JSON Xray mentah utuh bila rawV2rayJson
 * terisi (DarkTunnel V2Ray Custom / skema C / paste JSON;
 * lihat RawV2rayJson untuk sanitasi inbound-nya).
 */
class V2RayEngine : XrayCoreEngine() {
    override val modeName = "V2Ray"

    override fun prepare(config: LuwakConfig): LuwakConfig = config

    override fun useRawJson(config: LuwakConfig): Boolean =
        config.rawV2rayJson.isNotBlank()

    override fun modeLog(config: LuwakConfig): String =
        "V2Ray: ${config.v2rayProtocol.label} • " +
            "${config.v2rayTransport.label} • " +
            "TLS ${if (config.v2rayTls) "ON" else "OFF"}" +
            (if (config.v2rayReality) " • REALITY ON" else "") +
            muxLog(config)

    /** Mux disebut apa adanya: jalan, atau ON tapi diabaikan + alasannya. */
    private fun muxLog(config: LuwakConfig): String = when {
        !config.v2rayMux -> ""
        V2RayConfigBuilder.muxApplies(config) ->
            " • Mux ON (concurrency 8)"
        config.v2rayFlow.isNotBlank() ->
            " • Mux ON di config tapi diabaikan (flow ${config.v2rayFlow} " +
                "tidak kompatibel mux)"
        else ->
            " • Mux ON di config tapi protokol ${config.v2rayProtocol.label} " +
                "tidak mendukung mux — diabaikan"
    }
}

/**
 * Engine Shadowsocks standalone — outbound shadowsocks Xray
 * (server, port, method, password, UoT untuk UDP).
 * Plugin SIP003 (obfs/v2ray-plugin) TIDAK didukung: config
 * ber-plugin gagal jujur di validate(), bukan connect diam-diam
 * tanpa plugin.
 */
class ShadowsocksEngine : XrayCoreEngine() {
    override val modeName = "Shadowsocks"

    override fun prepare(config: LuwakConfig): LuwakConfig = config.copy(
        v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
        v2rayTls = false,
        v2rayReality = false,
        v2rayFlow = ""
    )

    override fun modeLog(config: LuwakConfig): String =
        "Shadowsocks: ${config.v2rayMethod} • " +
            "${config.serverHost}:${config.serverPort} • UDP via UoT"
}

/**
 * Engine WireGuard standalone — outbound wireguard Xray
 * (secretKey, peer publicKey + presharedKey opsional, endpoint
 * host:port, address, allowedIPs, MTU, keepAlive 25).
 * Kunci divalidasi Base64 32 byte di validate().
 */
class WireGuardEngine : XrayCoreEngine() {
    override val modeName = "WireGuard"

    override fun prepare(config: LuwakConfig): LuwakConfig = config.copy(
        v2rayProtocol = V2RayProtocol.WIREGUARD,
        v2rayTls = false,
        v2rayReality = false,
        v2rayFlow = ""
    )

    override fun modeLog(config: LuwakConfig): String =
        "WireGuard: endpoint ${config.serverHost}:${config.serverPort} • " +
            "address ${config.wireguardAddress.ifBlank { "10.0.0.2/32" }} • " +
            "allowed ${config.wireguardAllowedIps.ifBlank { "0.0.0.0/0" }}"
}

/*
 * Engine SKELETON tersisa (3 mode): UDP Custom, OpenVPN,
 * Psiphon. Hysteria2 nyata di AdditionalEngines.kt, SlowDNS
 * nyata di SlowDnsEngine.kt. start() mengembalikan Failed
 * dengan pesan jelas — bukan Started + log "Connected" palsu.
 */

/**
 * UDP Custom — SKELETON JUJUR, bukan engine palsu.
 * Client resmi UDP Custom tertutup (fork Hysteria v1 ePro,
 * obfs + sertifikat hard-coded, login diubah; Hysteria stok
 * macet di login) dan tidak ada source/lisensi/biner yang
 * bisa dipakai — lihat UdpCustom.kt. start() hanya me-log
 * field akun yang terbaca (host, range port, username —
 * TANPA password) lalu gagal presisi. Jangan labeli
 * Hysteria stok sebagai UDP Custom.
 */
class UdpCustomEngine : BaseTunnelEngine() {
    override val modeName = "UDP Custom"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        val range = config.udpPortRange.trim()
        onLog(
            LogLine(
                "UDP Custom config terbaca: server " +
                    "${config.serverHost.ifBlank { "—" }}" +
                    (if (range.isNotBlank()) {
                        " • range port UDP $range"
                    } else {
                        " • port ${config.serverPort}"
                    }) +
                    " • akun ${config.sshUsername.ifBlank { "—" }}",
                LogKind.CYAN
            )
        )
        if (range.isNotBlank() &&
            UdpCustom.parsePortRange(range) == null
        ) {
            onLog(
                LogLine(
                    "Range Port UDP '$range' tidak valid (format " +
                        "awal-akhir, mis. 1-65535) — perbaiki di editor",
                    LogKind.PINK
                )
            )
        }
        if (config.sni.isNotBlank()) {
            onLog(
                LogLine(
                    "SNI ${config.sni} tersimpan di config tapi " +
                        "engine UDP Custom belum ada — tidak dipakai",
                    LogKind.PINK
                )
            )
        }
        onLog(LogLine(UdpCustom.ENGINE_FAIL_REASON, LogKind.PINK))
        return EngineResult.Failed(UdpCustom.ENGINE_FAIL_REASON)
    }
}

/**
 * OpenVPN — SKELETON JUJUR batch 1 (0.1.15), bukan engine
 * palsu. Fondasi config sudah ada (rawOvpnConfig, importer
 * .ovpn, editor); engine native OpenVPN3 jalur MPL-2.0
 * (source terpin + JNI sendiri, tanpa kode ics-openvpn/GPL)
 * menyusul di batch berikutnya — lihat OpenVpn.kt.
 * start() me-log field profil yang terbaca (remote, proto,
 * ada/tidaknya raw + CA inline + auth-user-pass, username —
 * TANPA password dan TANPA isi sertifikat/kunci) lalu gagal
 * presisi. Teks profil tidak dieksekusi apa pun di sini.
 */
class OpenVpnEngine : BaseTunnelEngine() {
    override val modeName = "OpenVPN"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        val raw = config.rawOvpnConfig
        if (raw.isBlank()) {
            onLog(
                LogLine(
                    "OpenVPN config terbaca: server " +
                        "${config.serverHost.ifBlank { "—" }}:" +
                        "${config.serverPort} • profil .ovpn " +
                        "belum ada (impor file .ovpn atau paste " +
                        "di editor OpenVPN) • akun " +
                        config.sshUsername.ifBlank { "—" },
                    LogKind.CYAN
                )
            )
        } else {
            val parsed = OpenVpn.parse(raw)
            onLog(
                LogLine(
                    "OpenVPN profil terbaca: remote " +
                        (if (parsed.hasRemote) {
                            "${parsed.remoteHost}:${parsed.remotePort}"
                        } else {
                            "tidak terbaca"
                        }) +
                        " • proto ${parsed.effectiveProto}" +
                        (if (parsed.proto == null) {
                            " (default)"
                        } else {
                            ""
                        }) +
                        " • CA inline " +
                        (if (parsed.hasInlineCa) "ada" else "TIDAK ADA") +
                        " • auth-user-pass " +
                        (if (parsed.hasAuthUserPass) {
                            "ada"
                        } else {
                            "tidak ada"
                        }) +
                        " • akun " +
                        config.sshUsername.ifBlank { "—" },
                    LogKind.CYAN
                )
            )
            if (parsed.isTap) {
                onLog(
                    LogLine(
                        "Profil memakai dev tap (layer 2) — " +
                            "Android hanya mendukung TUN, profil " +
                            "ini tidak akan bisa connect apa adanya",
                        LogKind.PINK
                    )
                )
            }
            if (parsed.dangerousDirectives.isNotEmpty()) {
                onLog(
                    LogLine(
                        "Direktif berbahaya di profil (" +
                            parsed.dangerousDirectives
                                .joinToString(", ") +
                            ") tidak dieksekusi — engine nanti " +
                            "wajib membuangnya sebelum profil dipakai",
                        LogKind.PINK
                    )
                )
            }
            if (parsed.hasAuthUserPass &&
                config.sshUsername.isBlank()
            ) {
                onLog(
                    LogLine(
                        "Profil memakai auth-user-pass tapi " +
                            "username/password belum diisi di editor",
                        LogKind.PINK
                    )
                )
            }
        }
        onLog(LogLine(OpenVpn.ENGINE_FAIL_REASON, LogKind.PINK))
        return EngineResult.Failed(OpenVpn.ENGINE_FAIL_REASON)
    }
}

class PsiphonEngine : BaseTunnelEngine() {
    override val modeName = "Psiphon"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan Psiphon core.
        return notImplemented(onLog)
    }
}
