@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.luwaklieuk.tunnel.ui.config

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsResolverPresets
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.config.RemoteProxy
import com.luwaklieuk.tunnel.core.config.UdpCustom
import com.luwaklieuk.tunnel.core.mode.SlowDnsEngine
import com.luwaklieuk.tunnel.core.net.Ping
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import com.luwaklieuk.tunnel.core.v2ray.V2RayConfigBuilder
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.home.components.JalurTerpilihRow
import com.luwaklieuk.tunnel.core.config.jalurTerpilih
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Editor manual config — buat baru / edit entri Daftar Server.
 *
 * State form INTERNAL di Config screen (tanpa route navigasi
 * baru): ConfigScreen menukar daftar <-> form ini.
 *
 * Field adaptif per mode terpilih, hanya field yang BENAR-BENAR
 * ada di LuwakConfig dan dibaca engine:
 * - SSH (4 mode): username/password/payload/SNI/proxy.
 * - V2Ray: protokol/transport/TLS/REALITY + kredensial per
 *   protokol (persis yang dibaca V2RayConfigBuilder).
 * - Shadowsocks/WireGuard standalone: memakai field v2ray*
 *   yang sama seperti sub-protokol V2Ray-nya.
 * - Hysteria2 standalone: field hysteria* sendiri (auth,
 *   obfs, insecure, bandwidth, port hopping, pin SHA256) —
 *   Xray-core tidak punya outbound hysteria2, engine-nya
 *   terpisah. Auth juga disalin ke v2rayPassword (fallback
 *   engine).
 * - SlowDNS: akun SSH + field DNSTT (nameserver, public key
 *   hex64, resolver UDP DNS) — SSH over DNSTT, engine nyata
 *   0.1.13. SSH host/port di atas hanya info akun; tujuan
 *   SSH ditentukan server DNSTT.
 * - UDP Custom: akun username/password + range port UDP
 *   (persiapan jujur 0.1.14) + payload/SNI opsional berlabel
 *   tersimpan; engine belum ada karena client resmi tertutup
 *   (lihat UdpCustom.kt), form mengatakannya apa adanya.
 * - OpenVPN: paste/edit teks profil .ovpn utuh +
 *   username/password auth-user-pass + info remote/proto
 *   hasil parse (fondasi 0.1.15; engine OpenVPN3 MPL-2.0
 *   menyusul, form mengatakannya apa adanya).
 * - Mode skeleton lain tetap bisa disimpan; form
 *   menuliskannya apa adanya, tidak pura-pura bisa connect.
 *
 * Semua field draft disimpan walau tidak tampil untuk mode
 * terpilih, jadi pindah mode di tengah edit tidak menghapus
 * isian mode lain. Yang ditulis ke LuwakConfig selalu semua
 * field draft (field tak relevan tetap tersimpan seperti
 * config impor).
 */
data class ConfigDraft(
    val name: String = "",
    val mode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val serverHost: String = "",
    val serverPort: String = TunnelMode.SSH_WEBSOCKET.defaultPort.toString(),
    val dnsServer: String = "1.1.1.1",
    val customIp: String = "",
    // SSH + OpenVPN + UDP Custom (username/password akun;
    // payload/SNI opsional tersimpan untuk UDP Custom)
    val sshUsername: String = "",
    val sshPassword: String = "",
    val payload: String = "",
    val sni: String = "",
    val proxyHost: String = "",
    val proxyPort: String = "",
    // V2Ray
    val v2rayProtocol: V2RayProtocol = V2RayProtocol.VMESS,
    val v2rayTransport: V2RayTransport = V2RayTransport.WEBSOCKET,
    val v2rayTls: Boolean = true,
    val v2rayReality: Boolean = false,
    val v2rayUuid: String = "",
    val v2rayAlterId: String = "0",
    val v2raySecurity: String = "auto",
    val v2rayFlow: String = "",
    val v2rayPassword: String = "",
    val v2rayMethod: String = "aes-128-gcm",
    val v2rayPath: String = "",
    val v2rayHost: String = "",
    val v2rayServiceName: String = "",
    val v2rayRealityPublicKey: String = "",
    val v2rayRealityShortId: String = "",
    val v2rayRealityFingerprint: String = "chrome",
    val wireguardPrivateKey: String = "",
    val wireguardPublicKey: String = "",
    val wireguardPresharedKey: String = "",
    /**
     * Password SOCKS5/HTTP (sub-protokol V2Ray). Engine membaca
     * sshPassword lebih dulu, fallback v2rayPassword
     * (V2RayConfigBuilder) — dua sumber itu disatukan di sini
     * supaya edit password benar-benar berpengaruh: saat simpan
     * keduanya ditulis nilai yang sama.
     */
    val proxyAuthPassword: String = "",
    // Field 0.1.5 (DNSTT, payload enhanced, mux, raw JSON)
    val dnsttServerName: String = "",
    val dnsttPublicKey: String = "",
    val dnsttUdpDnsHost: String = "",
    val dnsttUdpDnsPort: String = "",
    val payloadEnhanced: Boolean = false,
    val v2rayMux: Boolean = false,
    val rawV2rayJson: String = "",
    // Shadowsocks/WireGuard standalone 0.1.7
    val ssPlugin: String = "",
    val wireguardAddress: String = "",
    val wireguardAllowedIps: String = "",
    val wireguardMtu: String = "",
    // Hysteria2 standalone. Up/down String di draft ("" atau
    // "0" = otomatis BBR, disimpan 0); obfs type "" /
    // "salamander" / "gecko"; port range "" = port tunggal.
    val hysteriaAuth: String = "",
    val hysteriaObfsType: String = "",
    val hysteriaObfsPassword: String = "",
    val hysteriaInsecure: Boolean = false,
    val hysteriaUpMbps: String = "",
    val hysteriaDownMbps: String = "",
    val hysteriaPortRange: String = "",
    val hysteriaPinSha256: String = "",
    // UDP Custom: range port UDP akun, mis. "1-65535";
    // kosong = bentuk host:port tunggal.
    val udpPortRange: String = "",
    // OpenVPN: teks profil .ovpn utuh (paste/edit).
    val rawOvpnConfig: String = "",
    // 0.1.19: DNS kedua + auth remote proxy HTTP CONNECT.
    // Nama remoteProxy* membedakan dari proxyAuthPassword
    // (password outbound SOCKS5/HTTP V2Ray di atas).
    val dnsServer2: String = "",
    val remoteProxyUsername: String = "",
    val remoteProxyPassword: String = "",
    // Psiphon 0.1.21: region egress + entry kustom + metode.
    val psiphonRegion: String = "",
    val psiphonServerEntry: String = "",
    val psiphonServerEntryJson: String = "",
    val psiphonUsePayload: Boolean = false,
    val psiphonUseTls: Boolean = false,
    val psiphonUseSlowDns: Boolean = false,
    // Metode gabungan 0.1.23. Default mengikuti mode awal
    // draft (SSH Websocket = Payload).
    val usePayload: Boolean = true,
    val useEnhanced: Boolean = false,
    val useTls: Boolean = false,
    val useSlowDns: Boolean = false,
    val sshMode: SshMode = SshMode.STANDARD,
    val sniVersion: String = "",
    val allowInsecure: Boolean = false,
    val slowDnsType: SlowDnsType = SlowDnsType.AUTO,
    val slowDnsResolver: String = "",
    val proxyScheme: String = "",
    val v2rayAlpn: String = "",
    // UDPGW 0.1.32: host/port badvpn-udpgw di server SSH.
    // Kosong = default 127.0.0.1:7300.
    val udpGwHost: String = "",
    val udpGwPort: String = "",
    // Tipe record SlowDNS 0.2.25 (ekor draft).
    val slowDnsRecord: SlowDnsRecord = SlowDnsRecord.AUTO
) {
    companion object {
        /**
         * Draft config BARU untuk mode tertentu (0.1.29, chip
         * Home -> editor): port default mode itu + metode
         * kanonisnya menyala (Payload untuk Websocket/Payload,
         * TLS/SNI untuk SSH + SSL/TLS (SNI) dan V2Ray, SlowDNS
         * untuk SlowDNS) — sama seperti pindah mode di dalam
         * editor. Field lain kosong/default, tidak menyalin
         * apa pun dari config aktif.
         */
        fun forMode(mode: TunnelMode): ConfigDraft = ConfigDraft(
            mode = mode,
            serverPort = mode.defaultPort.toString(),
            usePayload = mode == TunnelMode.SSH_PAYLOAD ||
                mode == TunnelMode.SSH_WEBSOCKET,
            useTls = mode == TunnelMode.SSH_SSL_TLS ||
                mode == TunnelMode.V2RAY,
            useSlowDns = mode == TunnelMode.SLOW_DNS
        )

        fun fromConfig(config: LuwakConfig): ConfigDraft = ConfigDraft(
            name = config.name,
            mode = config.mode,
            serverHost = config.serverHost,
            serverPort = config.serverPort.toString(),
            dnsServer = config.dnsServer,
            customIp = config.customIp,
            sshUsername = config.sshUsername,
            sshPassword = config.sshPassword,
            payload = config.payload,
            sni = config.sni,
            proxyHost = config.proxyHost,
            proxyPort = if (config.proxyPort == 0) "" else config.proxyPort.toString(),
            v2rayProtocol = config.v2rayProtocol,
            v2rayTransport = config.v2rayTransport,
            v2rayTls = config.v2rayTls,
            v2rayReality = config.v2rayReality,
            v2rayUuid = config.v2rayUuid,
            v2rayAlterId = config.v2rayAlterId.toString(),
            v2raySecurity = config.v2raySecurity,
            v2rayFlow = config.v2rayFlow,
            v2rayPassword = config.v2rayPassword,
            v2rayMethod = config.v2rayMethod,
            v2rayPath = config.v2rayPath,
            v2rayHost = config.v2rayHost,
            v2rayServiceName = config.v2rayServiceName,
            v2rayRealityPublicKey = config.v2rayRealityPublicKey,
            v2rayRealityShortId = config.v2rayRealityShortId,
            v2rayRealityFingerprint = config.v2rayRealityFingerprint,
            wireguardPrivateKey = config.v2rayWireguardPrivateKey,
            wireguardPublicKey = config.v2rayWireguardPublicKey,
            wireguardPresharedKey = config.v2rayWireguardPresharedKey,
            proxyAuthPassword = config.sshPassword.ifBlank { config.v2rayPassword },
            dnsttServerName = config.dnsttServerName,
            dnsttPublicKey = config.dnsttPublicKey,
            dnsttUdpDnsHost = config.dnsttUdpDnsHost,
            dnsttUdpDnsPort = if (config.dnsttUdpDnsPort == 0) {
                ""
            } else {
                config.dnsttUdpDnsPort.toString()
            },
            payloadEnhanced = config.payloadEnhanced,
            v2rayMux = config.v2rayMux,
            rawV2rayJson = config.rawV2rayJson,
            ssPlugin = config.ssPlugin,
            wireguardAddress = config.wireguardAddress,
            wireguardAllowedIps = config.wireguardAllowedIps,
            wireguardMtu = if (config.wireguardMtu == 0) "" else config.wireguardMtu.toString(),
            // Config lama/importer lama mungkin hanya mengisi
            // v2rayPassword — itu fallback auth engine, jadi
            // editor menampilkannya sebagai auth.
            hysteriaAuth = config.hysteriaAuth.ifBlank { config.v2rayPassword },
            hysteriaObfsType = config.hysteriaObfsType,
            hysteriaObfsPassword = config.hysteriaObfsPassword,
            hysteriaInsecure = config.hysteriaInsecure,
            hysteriaUpMbps = if (config.hysteriaUpMbps == 0) {
                ""
            } else {
                config.hysteriaUpMbps.toString()
            },
            hysteriaDownMbps = if (config.hysteriaDownMbps == 0) {
                ""
            } else {
                config.hysteriaDownMbps.toString()
            },
            hysteriaPortRange = config.hysteriaPortRange,
            hysteriaPinSha256 = config.hysteriaPinSha256,
            udpPortRange = config.udpPortRange,
            rawOvpnConfig = config.rawOvpnConfig,
            dnsServer2 = config.dnsServer2,
            remoteProxyUsername = config.proxyUsername,
            remoteProxyPassword = config.proxyPassword,
            psiphonRegion = config.psiphonRegion,
            psiphonServerEntry = config.psiphonServerEntry,
            psiphonServerEntryJson = config.psiphonServerEntryJson,
            psiphonUsePayload = config.psiphonUsePayload,
            psiphonUseTls = config.psiphonUseTls,
            psiphonUseSlowDns = config.psiphonUseSlowDns,
            usePayload = config.usePayload,
            useEnhanced = config.useEnhanced,
            // 0.2.39 point 1: mode SSH SSL/TLS selalu TLS
            // (engine memaksa) — draft lama/importer yang
            // tersimpan OFF dinormalisasi ON saat dibuka,
            // chip tidak lagi menyesatkan.
            useTls = config.useTls ||
                config.mode == TunnelMode.SSH_SSL_TLS,
            useSlowDns = config.useSlowDns,
            sshMode = config.sshMode,
            sniVersion = config.sniVersion,
            allowInsecure = config.allowInsecure,
            slowDnsType = config.slowDnsType,
            slowDnsResolver = config.slowDnsResolver,
            slowDnsRecord = config.slowDnsRecord,
            proxyScheme = config.proxyScheme,
            v2rayAlpn = config.v2rayAlpn,
            udpGwHost = config.udpGwHost,
            udpGwPort = if (config.udpGwPort == 0) {
                ""
            } else {
                config.udpGwPort.toString()
            }
        )
    }
}

/**
 * Validasi jujur sebelum simpan. Mengembalikan pesan error
 * pertama, atau null kalau boleh disimpan. Tidak ada simpan
 * diam-diam untuk isian yang pasti gagal connect.
 *
 * Kredensial diwajibkan hanya untuk mode yang engine-nya
 * nyata (SSH, V2Ray, SlowDNS) dan mode standalone yang
 * field-nya memang inti config (Shadowsocks/WireGuard/
 * Hysteria2). OpenVPN wajib profil .ovpn terisi;
 * UDP Custom/Psiphon boleh disimpan sebagian (engine
 * belum aktif) — form memberi catatan itu.
 */
/**
 * Error validasi editor 0.1.79: [fieldKey] menunjuk kolom
 * yang salah supaya form menandainya (border + teks error
 * di kolom itu) dan men-scroll ke sana; [message] pesan
 * jujur yang sama seperti sebelumnya.
 */
data class DraftValidationError(
    val fieldKey: String,
    val message: String
)

private fun validateShadowsocksDraft(
    draft: ConfigDraft
): DraftValidationError? {
    if (draft.ssPlugin.isNotBlank()) {
        return DraftValidationError("ssPlugin", "Plugin Shadowsocks (obfs/v2ray-plugin) tidak didukung " +
            "engine — kosongkan kolom plugin atau pakai server tanpa plugin.")
    }
    if (draft.v2rayPassword.isBlank()) {
        return DraftValidationError("v2rayPassword", "Kata sandi Shadowsocks tidak boleh kosong.")
    }
    if (draft.v2rayMethod.isBlank()) {
        return DraftValidationError("ssMethod", "Method Shadowsocks tidak boleh kosong (mis. aes-128-gcm).")
    }
    if (draft.v2rayMethod.trim().lowercase() !in V2RayConfigBuilder.SUPPORTED_SS_METHODS) {
        return DraftValidationError("ssMethod", "Method '${draft.v2rayMethod.trim()}' tidak didukung core Xray — " +
            "pilih salah satu chip method.")
    }
    return null
}

/**
 * IP literal IPv4/IPv6 (0.1.81): pola sama persis
 * LuwakVpnService.isIpLiteral — DNS/Custom IP harus IP
 * literal, hostname di kolom itu menggagalkan TUN atau
 * diam-diam dibuang, jadi ditolak di editor.
 */
private fun isIpLiteral(value: String): Boolean {
    val v = value.trim()
    if (':' in v) {
        if (!v.all {
                it.isDigit() || it in 'a'..'f' ||
                    it in 'A'..'F' || it == ':' || it == '.'
            }
        ) {
            return false
        }
        return try {
            java.net.InetAddress.getByName(v) != null
        } catch (_: Exception) {
            false
        }
    }
    val octets = v.split('.')
    return octets.size == 4 && octets.all { octet ->
        octet.isNotEmpty() && octet.length <= 3 &&
            octet.all { it.isDigit() } &&
            (octet.toIntOrNull() ?: -1) in 0..255
    }
}

private fun validateWireGuardDraft(
    draft: ConfigDraft
): DraftValidationError? {
    if (draft.wireguardPrivateKey.isBlank() || draft.wireguardPublicKey.isBlank()) {
        return DraftValidationError("wgPrivate", "Private key dan public key WireGuard tidak boleh kosong.")
    }
    if (!V2RayConfigBuilder.isWireGuardKey(draft.wireguardPrivateKey)) {
        return DraftValidationError("wgPrivate", "Private key WireGuard harus Base64 32 byte (44 karakter, diakhiri '=').")
    }
    if (!V2RayConfigBuilder.isWireGuardKey(draft.wireguardPublicKey)) {
        return DraftValidationError("wgPublic", "Public key WireGuard harus Base64 32 byte (44 karakter, diakhiri '=').")
    }
    if (draft.wireguardPresharedKey.isNotBlank() &&
        !V2RayConfigBuilder.isWireGuardKey(draft.wireguardPresharedKey)
    ) {
        return DraftValidationError("wgPreshared", "Preshared key WireGuard harus Base64 32 byte (44 karakter, diakhiri '=').")
    }
    // Address/Allowed IPs divalidasi CIDR di editor
    // (0.1.81) — dulu isian salah baru gagal di core saat
    // CONNECT. Kosong = default engine, tetap boleh.
    if (draft.wireguardAddress.isNotBlank() &&
        !V2RayConfigBuilder.isCidr(draft.wireguardAddress)
    ) {
        return DraftValidationError("wgAddress", "Address WireGuard harus CIDR, mis. 10.0.0.2/32, " +
            "atau kosongkan (default 10.0.0.2/32).")
    }
    val badAllowed = V2RayConfigBuilder
        .parseAllowedIps(draft.wireguardAllowedIps)
        .firstOrNull { !V2RayConfigBuilder.isCidr(it) }
    if (badAllowed != null) {
        return DraftValidationError("wgAllowedIps", "Allowed IPs WireGuard '$badAllowed' tidak valid — " +
            "pakai CIDR dipisah koma/baris, mis. 0.0.0.0/0, " +
            "atau kosongkan.")
    }
    if (draft.wireguardMtu.isNotBlank()) {
        val mtu = draft.wireguardMtu.trim().toIntOrNull()
        if (mtu == null || mtu !in 576..9000) {
            return DraftValidationError("wgMtu", "MTU WireGuard harus angka 576–9000, atau kosongkan (default 1420).")
        }
    }
    return null
}

/** Range port hopping ternormalisasi "awal-akhir", atau null. */
private fun parseHysteriaPortRange(text: String): Pair<Int, Int>? {
    val compact = text.trim().replace(" ", "")
    val parts = compact.split('-')
    if (parts.size != 2) return null
    val start = parts[0].toIntOrNull() ?: return null
    val end = parts[1].toIntOrNull() ?: return null
    if (start !in 1..65535 || end !in 1..65535 || start > end) return null
    return start to end
}

private fun validateHysteriaDraft(
    draft: ConfigDraft
): DraftValidationError? {
    if (draft.hysteriaAuth.isBlank()) {
        return DraftValidationError("hysteriaAuth", "Auth/kata sandi Hysteria2 tidak boleh kosong.")
    }
    val obfsType = draft.hysteriaObfsType.trim().lowercase()
    if (obfsType !in setOf("", "salamander", "gecko")) {
        return DraftValidationError("hysteriaObfsPassword", "Tipe obfs '${draft.hysteriaObfsType.trim()}' tidak dikenal — " +
            "pilih Tanpa Obfs, salamander, atau gecko.")
    }
    if (obfsType.isNotBlank() && draft.hysteriaObfsPassword.isBlank()) {
        return DraftValidationError("hysteriaObfsPassword", "Obfs $obfsType butuh kata sandi obfs — isi kata sandinya, " +
            "atau pilih Tanpa Obfs.")
    }
    if (obfsType.isBlank() && draft.hysteriaObfsPassword.isNotBlank()) {
        return DraftValidationError("hysteriaObfsPassword", "Kata sandi obfs terisi tapi tipe obfs kosong — pilih " +
            "salamander/gecko, atau kosongkan kata sandi obfs.")
    }
    for ((label, value) in listOf(
        "Upload" to draft.hysteriaUpMbps,
        "Download" to draft.hysteriaDownMbps
    )) {
        if (value.isNotBlank()) {
            val mbps = value.trim().toIntOrNull()
            if (mbps == null || mbps < 0) {
                                return DraftValidationError(
                    if (label == "Upload") "hysteriaUp" else "hysteriaDown",
                    "Bandwidth $label harus angka Mbps 0 atau lebih " +
                        "(0/kosong = otomatis BBR)."
                )
            }
        }
    }
    val pin = draft.hysteriaPinSha256.replace(":", "").trim()
    if (pin.isNotEmpty() &&
        !(pin.length == 64 && pin.all {
            it.isDigit() || it in 'a'..'f' || it in 'A'..'F'
        })
    ) {
        return DraftValidationError("hysteriaPin", "Pin SHA256 harus hex 64 karakter " +
            "(boleh dipisah ':'), atau kosongkan = tanpa pinning.")
    }
    if (draft.hysteriaPortRange.isNotBlank() &&
        parseHysteriaPortRange(draft.hysteriaPortRange) == null
    ) {
        return DraftValidationError("hysteriaPortRange", "Port hopping harus format awal-akhir (mis. 20000-30000, " +
            "keduanya 1–65535 dan awal <= akhir), atau kosongkan " +
            "untuk port tunggal.")
    }
    return null
}

fun validateDraft(draft: ConfigDraft): String? =
    validateDraftDetailed(draft)?.message

fun validateDraftDetailed(
    draft: ConfigDraft
): DraftValidationError? {
    if (draft.name.isBlank()) {
        return DraftValidationError("name", "Nama konfig tidak boleh kosong.")
    }
    // V2Ray raw JSON terisi (0.1.17): JSON itu yang dipakai
    // CONNECT, jadi divalidasi penuh di sini (persis
    // validasi engine) dan kolom host/port/kredensial field
    // tidak diwajibkan — host/port ringkasan diambil dari
    // outbound utama JSON saat simpan.
    val rawV2ray = if (draft.mode == TunnelMode.V2RAY &&
        draft.rawV2rayJson.isNotBlank()
    ) {
        when (val prepared = RawV2rayJson.prepare(
            draft.rawV2rayJson, 1080, "1.1.1.1"
        )) {
            is RawV2rayJson.Result.Invalid -> return DraftValidationError(
                "rawV2rayJson", prepared.reason
            )
            is RawV2rayJson.Result.Ready -> prepared.summary
        }
    } else {
        null
    }
    // OpenVPN (22): profil wajib — helper/modeDescription
    // menyebutnya wajib, jadi kosong ditolak simpan di
    // kolom profilnya, bukan lolos hanya host/port/akun.
    if (draft.mode == TunnelMode.OPEN_VPN &&
        draft.rawOvpnConfig.isBlank()
    ) {
        return DraftValidationError(
            "rawOvpn",
            "Profil OpenVPN (.ovpn) wajib diisi — tempel " +
                "profil utuh dari penyedia server."
        )
    }
    // OpenVPN: host/port diambil dari baris remote profil
    // .ovpn saat simpan, jadi kolom host boleh kosong
    // selama profilnya punya remote terbaca.
    val ovpnRemote = if (draft.mode == TunnelMode.OPEN_VPN &&
        draft.rawOvpnConfig.isNotBlank()
    ) {
        OpenVpn.parse(draft.rawOvpnConfig).takeIf { it.hasRemote }
    } else {
        null
    }
    // Psiphon (0.1.81): inti konfig region + server entry,
    // engine belum aktif dan tidak memakai host/port sama
    // sekali — keduanya info tersimpan saja, opsional
    // (pola SlowDNS). Tanda * di form mengikuti ini.
    val psiphonInfoOnly = draft.mode == TunnelMode.PSIPHON
    // SlowDNS (0.1.79): host/port SSH di form hanya info
    // akun dan TIDAK di-dial (tujuan SSH ditentukan server
    // DNSTT), jadi keduanya opsional — label form dan
    // validasi sekarang sama, tidak lagi bertentangan.
    val slowDnsInfoOnly = draft.mode == TunnelMode.SLOW_DNS
    if (draft.serverHost.isBlank() && ovpnRemote == null &&
        rawV2ray == null && !psiphonInfoOnly && !slowDnsInfoOnly
    ) {
        return DraftValidationError("host", "Server host tidak boleh kosong.")
    }
    val port = draft.serverPort.trim().toIntOrNull()
    // Port kolom diabaikan bila remote profil valid
    // (disamakan saat simpan), jadi tidak divalidasi.
    if (rawV2ray == null &&
        (ovpnRemote == null || ovpnRemote.remotePortInvalid) &&
        // SlowDNS/Psiphon: port info boleh kosong; kalau
        // diisi tetap harus angka valid.
        ((!slowDnsInfoOnly && !psiphonInfoOnly) ||
            draft.serverPort.isNotBlank()) &&
        (port == null || port !in 1..65535)
    ) {
        return DraftValidationError("port", "Port harus angka 1–65535.")
    }
    if (draft.proxyPort.isNotBlank()) {
        val proxyPort = draft.proxyPort.trim().toIntOrNull()
        if (proxyPort == null || proxyPort !in 1..65535) {
            return DraftValidationError("proxyPort", "Proxy port harus angka 1–65535, atau kosongkan.")
        }
    }
    if (draft.udpGwPort.isNotBlank()) {
        val udpGwPort = draft.udpGwPort.trim().toIntOrNull()
        if (udpGwPort == null || udpGwPort !in 1..65535) {
            return DraftValidationError("udpGwPort", "Port UDPGW harus angka 1–65535, atau " +
                "kosongkan (default 7300).")
        }
    }
    if (!UdpCustom.isValidPortRangeOrBlank(draft.udpPortRange)) {
        return DraftValidationError("udpRange", "Range Port UDP harus format awal-akhir (mis. " +
            "1-65535, keduanya 1–65535 dan awal <= akhir), " +
            "atau kosongkan untuk port tunggal.")
    }
    if (draft.dnsttUdpDnsPort.isNotBlank()) {
        val udpDnsPort = draft.dnsttUdpDnsPort.trim().toIntOrNull()
        if (udpDnsPort == null || udpDnsPort !in 1..65535) {
            return DraftValidationError("dnsttUdpDnsPort", "Port UDP DNS DNSTT harus angka 1–65535, atau kosongkan.")
        }
    }
    if (draft.v2rayAlterId.isNotBlank()) {
        val alterId = draft.v2rayAlterId.trim().toIntOrNull()
        if (alterId == null || alterId < 0) {
            return DraftValidationError("alterId", "AlterId harus angka 0 atau lebih, atau kosongkan.")
        }
    }
    // DNS/Custom IP (0.1.81): harus IP literal bila diisi.
    // Hostname di DNS utama bisa menggagalkan TUN, DNS
    // kedua tak valid diam-diam dibuang, Custom IP bukan
    // IP literal gagal jujur saat CONNECT — semuanya
    // ditolak di sini, ditandai kolomnya.
    if (draft.dnsServer.isNotBlank() &&
        !isIpLiteral(draft.dnsServer)
    ) {
        return DraftValidationError("dns", "DNS Server harus IP literal, mis. 1.1.1.1, " +
            "atau kosongkan (default 1.1.1.1).")
    }
    if (draft.dnsServer2.isNotBlank() &&
        !isIpLiteral(draft.dnsServer2)
    ) {
        return DraftValidationError("dns2", "DNS Server 2 harus IP literal, mis. 8.8.8.8, " +
            "atau kosongkan.")
    }
    if (draft.customIp.isNotBlank() &&
        !isIpLiteral(draft.customIp)
    ) {
        return DraftValidationError("customIp", "Custom IP harus IP literal, atau kosongkan " +
            "(kosong = host asli).")
    }
    // Metode gabungan: kombinasi mustahil ditolak di editor,
    // bukan baru gagal saat CONNECT.
    val isSshDraft = draft.mode in setOf(
        TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
        TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
    )
    if (isSshDraft && draft.sshMode == SshMode.HCR &&
        draft.proxyHost.isNotBlank()
    ) {
        return DraftValidationError("proxyHost", "SSH HCR + Proxy Host ambigu: HCR mengirim HTTP " +
            "CONNECT ke host:port akun. Kosongkan Proxy Host " +
            "atau pakai SSH Standard.")
    }
    // SSH WS + SSH Payload (0.1.81): dua mode ini hidup
    // dari payload. Toggle Payload mati = engine jalan
    // TANPA payload diam-diam (SSH polos), beda dari
    // keterangan mode — ditolak di editor. Error menandai
    // kolom Payload inti DAN membuka Lanjutan supaya chip
    // Payload-nya terlihat (showValidationError).
    if ((draft.mode == TunnelMode.SSH_WEBSOCKET ||
            draft.mode == TunnelMode.SSH_PAYLOAD) &&
        !draft.usePayload
    ) {
        return DraftValidationError("payload", "Mode ini butuh chip Payload ON di Lanjutan > " +
            "Metode Gabungan — tanpa itu koneksi jalan tanpa " +
            "payload. Nyalakan chip Payload, atau ganti mode.")
    }
    if ((isSshDraft || draft.mode == TunnelMode.SLOW_DNS) &&
        draft.useSlowDns && draft.proxyHost.isNotBlank()
    ) {
        return DraftValidationError("proxyHost", "SlowDNS + Proxy Host tidak bisa digabung — " +
            "kosongkan Proxy Host atau matikan SlowDNS.")
    }
    if ((isSshDraft && draft.useSlowDns) ||
        draft.mode == TunnelMode.SLOW_DNS ||
        (draft.mode == TunnelMode.V2RAY && draft.useSlowDns)
    ) {
        if (!SlowDnsEngine.isValidNameserver(draft.dnsttServerName)) {
            return DraftValidationError("slowDnsNs", "Metode SlowDNS butuh nameserver DNSTT valid " +
                "(mis. t.example.com).")
        }
        if (!SlowDnsEngine.isValidPublicKey(draft.dnsttPublicKey)) {
            return DraftValidationError("slowDnsKey", "Metode SlowDNS butuh public key DNSTT " +
                "tepat 64 karakter hex.")
        }
        val resolver = draft.slowDnsResolver.trim()
        if (draft.slowDnsType == SlowDnsType.DOH &&
            !resolver.startsWith("https://", ignoreCase = true)
        ) {
            return DraftValidationError("slowDnsResolver", "SlowDNS DoH: resolver harus URL https " +
                "(mis. https://dns.example/dns-query).")
        }
        if (draft.slowDnsType == SlowDnsType.DOT &&
            !(resolver.endsWith(":853") &&
                resolver.removeSuffix(":853").isNotBlank() &&
                '/' !in resolver)
        ) {
            return DraftValidationError("slowDnsResolver", "SlowDNS DoT: resolver wajib host:853 " +
                "(mis. dns.example:853), atau pilih Otomatis/UDP.")
        }
        if (resolver.any { it.isWhitespace() }) {
            return DraftValidationError("slowDnsResolver", "Resolver SlowDNS tidak boleh mengandung spasi.")
        }
    }
    if (draft.mode == TunnelMode.V2RAY && draft.useSlowDns) {
        // Kombinasi wajib WS tanpa TLS/REALITY/flow
        // (SlowDnsV2Ray) — ditolak di editor, bukan
        // diam-diam diubah saat CONNECT.
        if (draft.v2rayProtocol !in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
        ) {
            return DraftValidationError("slowDnsNs", "SlowDNS tempelan V2Ray hanya untuk VMess/VLESS/Trojan.")
        }
        if (draft.v2rayTransport != V2RayTransport.WEBSOCKET) {
            return DraftValidationError("slowDnsNs", "SlowDNS tempelan V2Ray wajib transport WebSocket.")
        }
        if (draft.v2rayTls || draft.useTls || draft.v2rayReality) {
            return DraftValidationError("slowDnsNs", "SlowDNS tempelan V2Ray wajib tanpa TLS/REALITY — matikan TLS/SNI dan REALITY.")
        }
        if (draft.v2rayFlow.isNotBlank()) {
            return DraftValidationError("slowDnsNs", "SlowDNS tempelan V2Ray wajib flow kosong.")
        }
        if (draft.rawV2rayJson.isNotBlank()) {
            return DraftValidationError("slowDnsNs", "SlowDNS tempelan tidak bisa digabung JSON Xray mentah.")
        }
    }
    when (draft.mode) {
        TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
        TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD -> {
            if (draft.sshUsername.isBlank()) {
                return DraftValidationError("username", "Nama pengguna tidak boleh kosong.")
            }
            if (draft.sshPassword.isBlank()) {
                return DraftValidationError("password", "Kata sandi tidak boleh kosong.")
            }
        }
        TunnelMode.V2RAY -> {
            // Raw JSON terisi: kredensial ada di dalam JSON
            // (sudah divalidasi di atas), field diabaikan.
            if (rawV2ray != null) return null
            when (draft.v2rayProtocol) {
                V2RayProtocol.VMESS, V2RayProtocol.VLESS -> {
                    if (draft.v2rayUuid.isBlank()) {
                        return DraftValidationError("uuid", "UUID ${draft.v2rayProtocol.label} tidak boleh kosong.")
                    }
                    val uuid = draft.v2rayUuid.trim()
                    if (!Regex(
                            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-" +
                                "[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-" +
                                "[0-9a-fA-F]{12}"
                        ).matches(uuid)
                    ) {
                        return DraftValidationError("uuid", "UUID ${draft.v2rayProtocol.label} bentuknya salah — " +
                            "harus 8-4-4-4-12 hex, mis. " +
                            "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx.")
                    }
                }
                V2RayProtocol.TROJAN -> {
                    if (draft.v2rayPassword.isBlank()) {
                        return DraftValidationError("v2rayPassword", "Kata sandi Trojan tidak boleh kosong.")
                    }
                }
                V2RayProtocol.SHADOWSOCKS -> {
                    validateShadowsocksDraft(draft)?.let { return it }
                }
                V2RayProtocol.WIREGUARD -> {
                    validateWireGuardDraft(draft)?.let { return it }
                }
                // HYSTERIA2: engine V2Ray (Xray-core) tidak
                // mendukungnya dan gagal jujur saat connect —
                // config impor lama tetap boleh disimpan apa
                // adanya, form sudah memberi peringatan.
                V2RayProtocol.HYSTERIA2, V2RayProtocol.SOCKS5,
                V2RayProtocol.HTTP -> Unit
            }
            // REALITY hanya dibangun VMess/VLESS/Trojan;
            // SS/WG/SOCKS5/HTTP tersimpan saja dan tidak
            // memblokir simpan/connect (0.1.68, sama persis
            // V2RayConfigBuilder.validate).
            val streamDraft = draft.v2rayProtocol in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
            if (streamDraft && draft.v2rayReality &&
                draft.v2rayRealityPublicKey.isBlank()
            ) {
                return DraftValidationError("realityPublicKey", "REALITY butuh public key — isi public key atau matikan REALITY.")
            }
            // Flow hanya dipakai VLESS dan menuntut
            // TLS/REALITY menyala; flow tersimpan di
            // protokol lain diabaikan, bukan pemblokir.
            if (draft.v2rayProtocol == V2RayProtocol.VLESS &&
                draft.v2rayFlow.isNotBlank() &&
                !draft.v2rayTls && !draft.v2rayReality
            ) {
                return DraftValidationError("v2rayFlow", "Flow ${draft.v2rayFlow.trim()} butuh TLS/REALITY — nyalakan toggle TLS atau REALITY.")
            }
        }
        TunnelMode.SHADOWSOCKS -> {
            validateShadowsocksDraft(draft)?.let { return it }
        }
        TunnelMode.WIREGUARD -> {
            validateWireGuardDraft(draft)?.let { return it }
        }
        TunnelMode.HYSTERIA2 -> {
            validateHysteriaDraft(draft)?.let { return it }
        }
        TunnelMode.SLOW_DNS -> {
            if (draft.sshUsername.isBlank()) {
                return DraftValidationError("username", "Nama pengguna tidak boleh kosong (SlowDNS = SSH over DNSTT).")
            }
            if (draft.sshPassword.isBlank()) {
                return DraftValidationError("password", "Kata sandi tidak boleh kosong (SlowDNS = SSH over DNSTT).")
            }
            if (!SlowDnsEngine.isValidNameserver(draft.dnsttServerName)) {
                return DraftValidationError("slowDnsNs", "Nameserver DNSTT tidak valid — isi domain " +
                    "nameserver, mis. t.example.com.")
            }
            if (!SlowDnsEngine.isValidPublicKey(draft.dnsttPublicKey)) {
                return DraftValidationError("slowDnsKey", "Public key DNSTT harus tepat 64 karakter hex (32 byte).")
            }
            if (draft.dnsttUdpDnsHost.trim().any { it.isWhitespace() }) {
                return DraftValidationError("slowDnsResolver", "Resolver UDP tidak valid — isi IP/hostname " +
                    "resolver (mis. 8.8.8.8), atau kosongkan untuk " +
                    "default 8.8.8.8:53.")
            }
        }
        TunnelMode.PSIPHON -> {
            val region = draft.psiphonRegion.trim()
            if (region.isNotEmpty() &&
                !(region.length == 2 &&
                    region.all { it.isLetter() })
            ) {
                return DraftValidationError("psiphonRegion", "Region Psiphon harus kode negara 2 huruf " +
                    "(mis. SG, US, NL) atau kosong = otomatis.")
            }
            if (draft.psiphonServerEntryJson.isNotBlank() &&
                runCatching {
                    org.json.JSONObject(
                        draft.psiphonServerEntryJson.trim()
                    )
                }.isFailure
            ) {
                return DraftValidationError("psiphonEntryJson", "JSON Server Entry Psiphon tidak valid — " +
                    "harus object JSON utuh, atau kosongkan.")
            }
        }
        TunnelMode.OPEN_VPN -> {
            // Profil auth-user-pass (0.1.81): username/
            // password wajib — engine gagal tanpa itu.
            // Profil kosong sudah ditolak di atas (22).
            val parsed = if (draft.rawOvpnConfig.isNotBlank()) {
                OpenVpn.parse(draft.rawOvpnConfig)
            } else {
                null
            }
            if (parsed?.hasAuthUserPass == true) {
                if (draft.sshUsername.isBlank()) {
                    return DraftValidationError("username", "Profil ini auth-user-pass — nama pengguna wajib diisi.")
                }
                if (draft.sshPassword.isBlank()) {
                    return DraftValidationError("password", "Profil ini auth-user-pass — kata sandi wajib diisi.")
                }
            }
        }
        TunnelMode.UDP_CUSTOM -> {
            // Username/password inti akun UDP Custom
            // (0.1.81) — dulu opsional dan lolos simpan
            // kosong padahal keterangan menyebutnya akun.
            if (draft.sshUsername.isBlank()) {
                return DraftValidationError("username", "Nama pengguna akun UDP Custom tidak boleh kosong.")
            }
            if (draft.sshPassword.isBlank()) {
                return DraftValidationError("password", "Kata sandi akun UDP Custom tidak boleh kosong.")
            }
        }
    }
    return null
}

/**
 * Draft -> LuwakConfig. Panggil hanya setelah validateDraft
 * null. [base] = config lama saat edit: field yang tidak
 * diedit form (expiredInDays, wsUseFraming, socksPort) dan
 * asal file (sourceFormat/sourceFileName) dipertahankan —
 * edit manual tidak menulis ulang asal config impor.
 * Config baru: sumber LUWAK, nama file dari nama config.
 */
fun draftToConfig(draft: ConfigDraft, base: LuwakConfig?): LuwakConfig {
    val isProxyAuth = draft.mode == TunnelMode.V2RAY &&
        (draft.v2rayProtocol == V2RayProtocol.SOCKS5 ||
            draft.v2rayProtocol == V2RayProtocol.HTTP)
    val name = draft.name.trim()
    // Hysteria2 port hopping: serverPort = awal range
    // (konvensi URI hysteria2://host:20000-30000); form
    // memberitahu user port disamakan saat simpan.
    val hysteriaRange = if (draft.mode == TunnelMode.HYSTERIA2) {
        parseHysteriaPortRange(draft.hysteriaPortRange)
    } else {
        null
    }
    // OpenVPN: baris remote profil adalah alamat tujuan
    // sebenarnya — host/port ringkasan disamakan ke situ
    // saat simpan (form memberitahu user lewat info parse).
    val ovpnParsed = if (draft.mode == TunnelMode.OPEN_VPN &&
        draft.rawOvpnConfig.isNotBlank()
    ) {
        OpenVpn.parse(draft.rawOvpnConfig).takeIf {
            it.hasRemote && !it.remotePortInvalid
        }
    } else {
        null
    }
    // V2Ray raw JSON: host/port ringkasan = outbound utama
    // JSON (tujuan sebenarnya), bukan kolom host/port form.
    val rawSummary = if (draft.mode == TunnelMode.V2RAY &&
        draft.rawV2rayJson.isNotBlank()
    ) {
        RawV2rayJson.summarize(draft.rawV2rayJson)
            ?.takeIf { it.host.isNotBlank() && it.port in 1..65535 }
    } else {
        null
    }
    // Proxy Host boleh format utuh skema://user:pass@host:port
    // — di-parse saat simpan, field terpisah menang bila terisi.
    val parsedProxy = if (
        draft.proxyHost.contains("://") || draft.proxyHost.contains('@')
    ) {
        RemoteProxy.parse(draft.proxyHost, draft.useTls)
    } else {
        null
    }
    return LuwakConfig(
        name = name,
        mode = draft.mode,
        serverHost = ovpnParsed?.remoteHost
            ?: rawSummary?.host
            ?: draft.serverHost.trim(),
        serverPort = ovpnParsed?.remotePort
            ?: rawSummary?.port
            ?: hysteriaRange?.first
            ?: draft.serverPort.trim().toIntOrNull()
            ?: draft.mode.defaultPort,
        sshUsername = draft.sshUsername.trim(),
        sshPassword = if (isProxyAuth) draft.proxyAuthPassword else draft.sshPassword,
        payload = draft.payload,
        sni = draft.sni.trim(),
        proxyHost = parsedProxy?.host ?: draft.proxyHost.trim(),
        proxyPort = draft.proxyPort.trim().toIntOrNull()
            ?: parsedProxy?.port ?: 0,
        customIp = draft.customIp.trim(),
        dnsServer = draft.dnsServer.trim().ifBlank { "1.1.1.1" },
        wsUseFraming = base?.wsUseFraming ?: true,
        socksPort = base?.socksPort ?: 1080,
        expiredInDays = base?.expiredInDays,
        // Expiry absolut + promo tidak diedit form:
        // dipertahankan, edit manual tidak boleh diam-diam
        // menghapus masa berlaku .lwk (antrean 1 audit
        // v0.2.2).
        expiresAtEpochMs = base?.expiresAtEpochMs ?: 0L,
        promoHtml = base?.promoHtml ?: "",
        // Mode Hysteria2 standalone selalu berprotokol
        // HYSTERIA2 (bukan sisa pilihan chip V2Ray).
        v2rayProtocol = if (draft.mode == TunnelMode.HYSTERIA2) {
            V2RayProtocol.HYSTERIA2
        } else {
            draft.v2rayProtocol
        },
        v2rayTransport = draft.v2rayTransport,
        v2rayTls = draft.v2rayTls,
        v2rayReality = draft.v2rayReality,
        v2rayUuid = draft.v2rayUuid.trim(),
        v2rayAlterId = draft.v2rayAlterId.trim().toIntOrNull() ?: 0,
        v2raySecurity = draft.v2raySecurity.trim().ifBlank { "auto" },
        v2rayFlow = draft.v2rayFlow.trim(),
        // Hysteria2: auth disalin ke v2rayPassword supaya
        // fallback engine dan pembaca lama tetap cocok.
        v2rayPassword = when {
            isProxyAuth -> draft.proxyAuthPassword
            draft.mode == TunnelMode.HYSTERIA2 -> draft.hysteriaAuth
            else -> draft.v2rayPassword
        },
        v2rayMethod = draft.v2rayMethod.trim(),
        v2rayPath = draft.v2rayPath.trim(),
        v2rayHost = draft.v2rayHost.trim(),
        v2rayServiceName = draft.v2rayServiceName.trim(),
        v2rayRealityPublicKey = draft.v2rayRealityPublicKey.trim(),
        v2rayRealityShortId = draft.v2rayRealityShortId.trim(),
        v2rayRealityFingerprint = draft.v2rayRealityFingerprint.trim()
            .ifBlank { "chrome" },
        v2rayWireguardPrivateKey = draft.wireguardPrivateKey.trim(),
        v2rayWireguardPublicKey = draft.wireguardPublicKey.trim(),
        v2rayWireguardPresharedKey = draft.wireguardPresharedKey.trim(),
        sourceFormat = base?.sourceFormat ?: ConfigFormat.LUWAK,
        sourceFileName = base?.sourceFileName ?: (slugify(name) + ".lwk"),
        dnsttServerName = draft.dnsttServerName.trim(),
        dnsttPublicKey = draft.dnsttPublicKey.trim(),
        dnsttUdpDnsHost = draft.dnsttUdpDnsHost.trim(),
        dnsttUdpDnsPort = draft.dnsttUdpDnsPort.trim().toIntOrNull() ?: 0,
        // Metadata impor tidak diedit form — dipertahankan apa
        // adanya supaya edit manual tidak menghapus pesan
        // pembuat config / catatan impor / port lokal impor.
        configMessage = base?.configMessage ?: "",
        configConnectedMessage = base?.configConnectedMessage ?: "",
        rawV2rayJson = draft.rawV2rayJson,
        udpGwPort = draft.udpGwPort.trim().toIntOrNull() ?: 0,
        udpGwHost = draft.udpGwHost.trim(),
        localHttpPort = base?.localHttpPort ?: 0,
        v2rayMux = draft.v2rayMux,
        importNote = base?.importNote ?: "",
        ssPlugin = draft.ssPlugin.trim(),
        wireguardAddress = draft.wireguardAddress.trim(),
        wireguardAllowedIps = draft.wireguardAllowedIps.trim(),
        wireguardMtu = draft.wireguardMtu.trim().toIntOrNull() ?: 0,
        // Semua field draft ditulis walau mode lain terpilih
        // (pindah mode tidak menghapus isian), sama seperti
        // field mode lain di atas. Auth/obfs password tidak
        // di-trim: spasi bisa bagian kredensial.
        hysteriaAuth = draft.hysteriaAuth,
        hysteriaObfsType = draft.hysteriaObfsType.trim().lowercase(),
        hysteriaObfsPassword = draft.hysteriaObfsPassword,
        hysteriaInsecure = draft.hysteriaInsecure,
        hysteriaUpMbps = draft.hysteriaUpMbps.trim().toIntOrNull() ?: 0,
        hysteriaDownMbps = draft.hysteriaDownMbps.trim().toIntOrNull() ?: 0,
        hysteriaPortRange = parseHysteriaPortRange(draft.hysteriaPortRange)
            ?.let { "${it.first}-${it.second}" }
            ?: draft.hysteriaPortRange.trim(),
        hysteriaPinSha256 = draft.hysteriaPinSha256.trim(),
        udpPortRange = UdpCustom.normalizePortRange(draft.udpPortRange),
        rawOvpnConfig = draft.rawOvpnConfig,
        dnsServer2 = draft.dnsServer2.trim(),
        proxyUsername = draft.remoteProxyUsername.trim()
            .ifBlank { parsedProxy?.username ?: "" },
        proxyPassword = draft.remoteProxyPassword
            .ifEmpty { parsedProxy?.password ?: "" },
        psiphonRegion = draft.psiphonRegion.trim().uppercase(),
        psiphonServerEntry = draft.psiphonServerEntry.trim(),
        psiphonServerEntryJson = draft.psiphonServerEntryJson.trim(),
        // Field psiphonUse* lama disinkronkan dari metode
        // gabungan supaya pembaca lama tetap cocok.
        psiphonUsePayload = draft.usePayload,
        psiphonUseTls = draft.useTls ||
            draft.mode == TunnelMode.SSH_SSL_TLS,
        psiphonUseSlowDns = draft.useSlowDns ||
            draft.mode == TunnelMode.SLOW_DNS,
        usePayload = draft.usePayload,
        useEnhanced = draft.useEnhanced,
        payloadEnhanced = draft.useEnhanced,
        // 0.2.39 point 1: SSH SSL/TLS disimpan selalu
        // TLS ON, sama seperti yang engine jalankan.
        useTls = when (draft.mode) {
            TunnelMode.SSH_SSL_TLS -> true
            TunnelMode.V2RAY -> draft.useTls || draft.v2rayTls
            else -> draft.useTls
        },
        useSlowDns = draft.useSlowDns ||
            draft.mode == TunnelMode.SLOW_DNS,
        sshMode = draft.sshMode,
        sniVersion = draft.sniVersion.trim(),
        allowInsecure = draft.allowInsecure,
        slowDnsType = draft.slowDnsType,
        slowDnsResolver = draft.slowDnsResolver.trim(),
        slowDnsRecord = draft.slowDnsRecord,
        proxyScheme = parsedProxy?.scheme?.ifBlank { draft.proxyScheme }
            ?: draft.proxyScheme,
        v2rayAlpn = draft.v2rayAlpn.trim()
    )
}

private fun slugify(name: String): String {
    val slug = name.lowercase()
        .map { if (it.isLetterOrDigit()) it else '-' }
        .joinToString("")
        .replace(Regex("-+"), "-")
        .trim('-')
    return slug.ifBlank { "config-manual" }
}

/**
 * Saver draft editor untuk rememberSaveable (0.1.12):
 * rotasi / proses dibunuh sistem tidak lagi menghapus
 * isian form. Semua field ConfigDraft disimpan apa adanya
 * (String/Boolean; enum sebagai nama) — urutan daftar di
 * bawah HARUS sama antara save dan restore, dan field
 * baru di ConfigDraft wajib ditambah di kedua sisi.
 *
 * Elemen pertama = kunci identitas [initial] (config yang
 * diedit, atau "new"). Restore hanya memakai draft
 * tersimpan kalau kuncinya cocok: draft edit config A
 * yang tertinggal di saved-state (mis. rotasi saat editor
 * dibuka dari daftar, lalu editor dibuka untuk config B)
 * TIDAK boleh menimpa form B. Tidak cocok = form segar
 * dari [initial], seperti sebelum ada saver ini.
 *
 * Catatan jujur: draft ikut savedInstanceState, jadi
 * kredensial yang sedang diketik ada di bundle sistem
 * selama form terbuka (bukan file di disk aplikasi;
 * allowBackup=false tetap berlaku). Itu harga standar
 * rememberSaveable untuk form berisi password.
 */
private fun configDraftSaver(
    initial: LuwakConfig?,
    initialMode: TunnelMode? = null
): Saver<ConfigDraft, Any> {
    // Kunci "new" menyertakan mode preset chip (0.1.29):
    // draft config baru SSH TLS/SNI yang tertinggal di
    // saved-state tidak boleh menimpa editor config baru
    // mode lain, dan sebaliknya.
    val identityKey = initial?.let {
        "edit:" + it.sourceFileName + "|" + it.name + "|" +
                it.serverHost + ":" + it.serverPort
    } ?: ("new:" + (initialMode?.name ?: "default"))
    val fresh = when {
        initial != null -> ConfigDraft.fromConfig(initial)
        initialMode != null -> ConfigDraft.forMode(initialMode)
        else -> ConfigDraft()
    }
    return listSaver(
        save = {
            listOf<Any>(
                identityKey,
                it.name,
                it.mode.name,
                it.serverHost,
                it.serverPort,
                it.dnsServer,
                it.customIp,
                it.sshUsername,
                it.sshPassword,
                it.payload,
                it.sni,
                it.proxyHost,
                it.proxyPort,
                it.v2rayProtocol.name,
                it.v2rayTransport.name,
                it.v2rayTls,
                it.v2rayReality,
                it.v2rayUuid,
                it.v2rayAlterId,
                it.v2raySecurity,
                it.v2rayFlow,
                it.v2rayPassword,
                it.v2rayMethod,
                it.v2rayPath,
                it.v2rayHost,
                it.v2rayServiceName,
                it.v2rayRealityPublicKey,
                it.v2rayRealityShortId,
                it.v2rayRealityFingerprint,
                it.wireguardPrivateKey,
                it.wireguardPublicKey,
                it.wireguardPresharedKey,
                it.proxyAuthPassword,
                it.dnsttServerName,
                it.dnsttPublicKey,
                it.dnsttUdpDnsHost,
                it.dnsttUdpDnsPort,
                it.payloadEnhanced,
                it.v2rayMux,
                it.rawV2rayJson,
                it.ssPlugin,
                it.wireguardAddress,
                it.wireguardAllowedIps,
                it.wireguardMtu,
                it.hysteriaAuth,
                it.hysteriaObfsType,
                it.hysteriaObfsPassword,
                it.hysteriaInsecure,
                it.hysteriaUpMbps,
                it.hysteriaDownMbps,
                it.hysteriaPortRange,
                it.hysteriaPinSha256,
                it.udpPortRange,
                it.rawOvpnConfig,
                it.dnsServer2,
                it.remoteProxyUsername,
                it.remoteProxyPassword,
                it.psiphonRegion,
                it.psiphonServerEntry,
                it.psiphonServerEntryJson,
                it.psiphonUsePayload,
                it.psiphonUseTls,
                it.psiphonUseSlowDns,
                it.usePayload,
                it.useEnhanced,
                it.useTls,
                it.useSlowDns,
                it.sshMode.name,
                it.sniVersion,
                it.allowInsecure,
                it.slowDnsType.name,
                it.slowDnsResolver,
                it.proxyScheme,
                it.v2rayAlpn,
                it.udpGwHost,
                it.udpGwPort,
                it.slowDnsRecord.name
            )
        },
        restore = { list ->
            if ((list.size != 54 && list.size != 57 && list.size != 63 && list.size != 73 && list.size != 74 && list.size != 76 && list.size != 77) || list[0] != identityKey) {
                fresh
            } else {
                ConfigDraft(
                name = list[1] as String,
                mode = runCatching { TunnelMode.valueOf(list[2] as String) }.getOrDefault(ConfigDraft().mode),
                serverHost = list[3] as String,
                serverPort = list[4] as String,
                dnsServer = list[5] as String,
                customIp = list[6] as String,
                sshUsername = list[7] as String,
                sshPassword = list[8] as String,
                payload = list[9] as String,
                sni = list[10] as String,
                proxyHost = list[11] as String,
                proxyPort = list[12] as String,
                v2rayProtocol = runCatching { V2RayProtocol.valueOf(list[13] as String) }.getOrDefault(ConfigDraft().v2rayProtocol),
                v2rayTransport = runCatching { V2RayTransport.valueOf(list[14] as String) }.getOrDefault(ConfigDraft().v2rayTransport),
                v2rayTls = list[15] as Boolean,
                v2rayReality = list[16] as Boolean,
                v2rayUuid = list[17] as String,
                v2rayAlterId = list[18] as String,
                v2raySecurity = list[19] as String,
                v2rayFlow = list[20] as String,
                v2rayPassword = list[21] as String,
                v2rayMethod = list[22] as String,
                v2rayPath = list[23] as String,
                v2rayHost = list[24] as String,
                v2rayServiceName = list[25] as String,
                v2rayRealityPublicKey = list[26] as String,
                v2rayRealityShortId = list[27] as String,
                v2rayRealityFingerprint = list[28] as String,
                wireguardPrivateKey = list[29] as String,
                wireguardPublicKey = list[30] as String,
                wireguardPresharedKey = list[31] as String,
                proxyAuthPassword = list[32] as String,
                dnsttServerName = list[33] as String,
                dnsttPublicKey = list[34] as String,
                dnsttUdpDnsHost = list[35] as String,
                dnsttUdpDnsPort = list[36] as String,
                payloadEnhanced = list[37] as Boolean,
                v2rayMux = list[38] as Boolean,
                rawV2rayJson = list[39] as String,
                ssPlugin = list[40] as String,
                wireguardAddress = list[41] as String,
                wireguardAllowedIps = list[42] as String,
                wireguardMtu = list[43] as String,
                hysteriaAuth = list[44] as String,
                hysteriaObfsType = list[45] as String,
                hysteriaObfsPassword = list[46] as String,
                hysteriaInsecure = list[47] as Boolean,
                hysteriaUpMbps = list[48] as String,
                hysteriaDownMbps = list[49] as String,
                hysteriaPortRange = list[50] as String,
                hysteriaPinSha256 = list[51] as String,
                udpPortRange = list[52] as String,
                rawOvpnConfig = list[53] as String,
                dnsServer2 = if (list.size > 54) list[54] as String else "",
                remoteProxyUsername = if (list.size > 55) list[55] as String else "",
                remoteProxyPassword = if (list.size > 56) list[56] as String else "",
                psiphonRegion = if (list.size > 57) list[57] as String else "",
                psiphonServerEntry = if (list.size > 58) list[58] as String else "",
                psiphonServerEntryJson = if (list.size > 59) list[59] as String else "",
                psiphonUsePayload = if (list.size > 60) list[60] as Boolean else false,
                psiphonUseTls = if (list.size > 61) list[61] as Boolean else false,
                psiphonUseSlowDns = if (list.size > 62) list[62] as Boolean else false,
                usePayload = if (list.size > 63) list[63] as Boolean else fresh.usePayload,
                useEnhanced = if (list.size > 64) list[64] as Boolean else fresh.useEnhanced,
                useTls = if (list.size > 65) list[65] as Boolean else fresh.useTls,
                useSlowDns = if (list.size > 66) list[66] as Boolean else fresh.useSlowDns,
                sshMode = if (list.size > 67) {
                    runCatching { SshMode.valueOf(list[67] as String) }
                        .getOrDefault(SshMode.STANDARD)
                } else {
                    fresh.sshMode
                },
                sniVersion = if (list.size > 68) list[68] as String else fresh.sniVersion,
                allowInsecure = if (list.size > 69) list[69] as Boolean else fresh.allowInsecure,
                slowDnsType = if (list.size > 70) {
                    runCatching { SlowDnsType.valueOf(list[70] as String) }
                        .getOrDefault(SlowDnsType.AUTO)
                } else {
                    fresh.slowDnsType
                },
                slowDnsResolver = if (list.size > 71) list[71] as String else fresh.slowDnsResolver,
                proxyScheme = if (list.size > 72) list[72] as String else fresh.proxyScheme,
                v2rayAlpn = if (list.size > 73) list[73] as String else fresh.v2rayAlpn,
                udpGwHost = if (list.size > 74) list[74] as String else fresh.udpGwHost,
                udpGwPort = if (list.size > 75) list[75] as String else fresh.udpGwPort,
                slowDnsRecord = if (list.size > 76) {
                    runCatching { SlowDnsRecord.valueOf(list[76] as String) }
                        .getOrDefault(SlowDnsRecord.AUTO)
                } else {
                    fresh.slowDnsRecord
                }
                )
            }
        }
    )
}

/**
 * Form editor. [initial] null = buat baru; non-null = edit
 * config itu. [initiallyActive] = entri yang diedit sedang
 * jadi config aktif. Toggle "Jadikan config aktif" SELALU
 * bisa dibuka-tutup (0.1.30 — dulu dikunci menyala saat
 * edit config aktif, temuan tes 0.1.29): mematikannya pada
 * config aktif berarti sesudah simpan tidak ada config
 * aktif sampai user memilih di Daftar Server.
 * [initialMode] (0.1.29, chip Home -> editor): mode preset
 * config BARU bila [initial] null — draft kosong mode itu
 * dengan metode kanonisnya, tanpa menyalin config aktif.
 * [editorNote]: keterangan asal editor dari pemanggil
 * (mis. config baru vs edit config aktif), tampil apa adanya.
 * [onSave] mengembalikan true kalau tersimpan — form hanya
 * ditutup pemanggil saat true; false menampilkan error di
 * form (mis. entri keburu dihapus). Simpan config baru =
 * entri baru; jadi aktif hanya sesuai toggle editor.
 *
 * Back Android = Batal (0.1.12): handler di form ini
 * terdaftar sesudah BackHandler MainActivity, jadi back
 * kembali ke layar asal editor (daftar server / Home dari
 * drawer Buat Konfig Baru / chip Home), bukan selalu Home.
 * Draft rememberSaveable: rotasi tidak menghapus isian.
 */
@Composable
fun ConfigEditorForm(
    initial: LuwakConfig?,
    initiallyActive: Boolean,
    onCancel: () -> Unit,
    onSave: (config: LuwakConfig, makeActive: Boolean) -> Boolean,
    modifier: Modifier = Modifier,
    initialMode: TunnelMode? = null,
    editorNote: String? = null,
    // 0.2.36 batch 3 (audit ulang item 7): draft kotor
    // dilaporkan ke pemanggil supaya keluar lewat
    // back/header/tab/drawer wajib dialog buang dulu,
    // tidak hilang diam-diam. draftResetKey naik =
    // draft dibuang beneran (kunci saveable baru),
    // bukan cuma layar ditutup lalu draft lama balik.
    onDirtyChanged: (Boolean) -> Unit = {},
    draftResetKey: Int = 0
) {
    // Back = Batal (lihat KDoc di atas).
    BackHandler { onCancel() }
    val draftSaver = remember(initial, initialMode) {
        configDraftSaver(initial, initialMode)
    }
    var draft by rememberSaveable(
        initial, initialMode, draftResetKey,
        stateSaver = draftSaver
    ) {
        mutableStateOf(
            when {
                initial != null -> ConfigDraft.fromConfig(initial)
                initialMode != null -> ConfigDraft.forMode(initialMode)
                else -> ConfigDraft()
            }
        )
    }
    var makeActive by rememberSaveable(
        initial, initialMode, draftResetKey
    ) {
        mutableStateOf(initial == null || initiallyActive)
    }
    // Kotor = draft beda dari awal / toggle aktif beda.
    val freshDraft = remember(initial, initialMode) {
        when {
            initial != null -> ConfigDraft.fromConfig(initial)
            initialMode != null -> ConfigDraft.forMode(initialMode)
            else -> ConfigDraft()
        }
    }
    val editorDirty = draft != freshDraft ||
        makeActive != (initial == null || initiallyActive)
    LaunchedEffect(editorDirty) { onDirtyChanged(editorDirty) }
    DisposableEffect(Unit) {
        onDispose { onDirtyChanged(false) }
    }
    var error by rememberSaveable(initial, initialMode) {
        mutableStateOf("")
    }
    // Bagian "Lanjutan" (Metode Gabungan, Remote Proxy,
    // DNS/Custom IP) dilipat secara default supaya editor SSH
    // sederhana: inti dulu (Nama, Server, Port, Username,
    // Password). Terbuka otomatis hanya bila config yang
    // diedit memang sudah memakai metode/proxy/DNS khusus —
    // supaya yang aktif tidak tersembunyi. State UI saja,
    // TIDAK masuk draftSaver (urutan/elemen saver utuh).
    var advancedOpen by rememberSaveable(initial, initialMode) {
        mutableStateOf(
            initial != null && (
                initial.usePayload || initial.useEnhanced ||
                    initial.useTls || initial.useSlowDns ||
                    initial.proxyHost.isNotBlank() ||
                    initial.customIp.isNotBlank() ||
                    initial.dnsServer2.isNotBlank() ||
                    (initial.dnsServer.isNotBlank() &&
                        initial.dnsServer != "1.1.1.1")
                )
        )
    }

    // Error per-kolom (0.1.79): fieldKey kolom salah +
    // nonce supaya scroll ke kolom itu jalan tiap kali
    // Simpan/Tes ditekan, walau error-nya sama.
    // Editor ringkas 0.2.22 (poin 2): kolom Proxy Jarak
    // Jauh hanya tampil saat toggle-nya ON. Awal ON hanya
    // bila konfig yang diedit memang sudah memakai proxy,
    // supaya yang aktif tidak tersembunyi. State UI saja.
    var proxyOpen by rememberSaveable(initial, initialMode) {
        mutableStateOf(initial?.proxyHost?.isNotBlank() == true)
    }
    var errorField by rememberSaveable(initial, initialMode) {
        mutableStateOf<String?>(null)
    }
    var errorNonce by remember { mutableStateOf(0) }
    val fieldRequesters = remember {
        mutableMapOf<String, BringIntoViewRequester>()
    }
    // Tes Host (Ping) editor: validasi + ping host jujur
    // (bukan CONNECT, bukan bukti akun/tunnel jalan).
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf("") }
    var testOk by remember { mutableStateOf<Boolean?>(null) }
    val testScope = rememberCoroutineScope()
    fun showValidationError(validationError: DraftValidationError) {
        error = validationError.message
        errorField = validationError.fieldKey
        errorNonce++
        testResult = ""
        testOk = null
        // Kolom salah ada di Lanjutan: buka seksinya supaya
        // kolomnya ada untuk ditandai + di-scroll.
        val advancedFieldKeys = setOf(
            "proxyHost", "proxyPort", "udpGwPort",
            "slowDnsNs", "slowDnsKey", "slowDnsResolver",
            "sni", "dns", "dns2", "customIp"
        )
        // Error payload selalu membuka Lanjutan (0.1.81):
        // untuk SSH WS/Payload yang harus diubah chip
        // Payload di Metode Gabungan, bukan kolomnya.
        val payloadInAdvanced =
            validationError.fieldKey == "payload"
        if (validationError.fieldKey in advancedFieldKeys ||
            payloadInAdvanced
        ) {
            // SlowDNS: NS/key/resolver ada di inti, tidak
            // perlu membuka Lanjutan untuk mode itu.
            if (draft.mode != TunnelMode.SLOW_DNS ||
                validationError.fieldKey == "sni"
            ) {
                advancedOpen = true
            }
        }
    }
    LaunchedEffect(errorNonce) {
        val fieldKey = errorField
        if (errorNonce > 0 && fieldKey != null) {
            // Tunggu Lanjutan terbuka + kolom terdaftar.
            delay(200)
            runCatching {
                fieldRequesters[fieldKey]?.bringIntoView()
            }
        }
    }

    CompositionLocalProvider(
        LocalEditorError provides EditorErrorState(
            fieldKey = errorField,
            message = error,
            requesters = fieldRequesters,
            onEdited = { editedKey ->
                if (errorField == editedKey) {
                    error = ""
                    errorField = null
                }
            }
        )
    ) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            when {
                initial != null -> tr("Edit Konfig")
                initialMode != null ->
                    tr("Buat Konfig ${initialMode.label}")
                else -> tr("Buat Konfig Manual")
            },
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            // Judul halaman emas (0.1.79); isi tetap putih.
            color = LuwakTokens.Gold
        )
        // Chip mode di ATAS editor (0.1.40, mock
        // editor-mode-atas): tepat di bawah judul, sebelum
        // field apa pun. Keterangan singkat mode terpilih
        // tampil di bawah chip (ModeDescriptionCard) dan
        // BERBEDA tiap mode — menggantikan paragraf intro
        // panjang lama.
        SectionLabel("Mode Tunneling")
        ChipGrid(
            columns = 4,
            labels = TunnelMode.entries.map { it.editorChipLabel() },
            selectedIndex = TunnelMode.entries.indexOf(draft.mode),
            onSelect = { index ->
                val newMode = TunnelMode.entries[index]
                // Port yang masih berisi default mode lama ikut
                // pindah ke default mode baru; port yang sudah
                // diubah user tidak disentuh.
                val port = if (draft.serverPort.trim() ==
                    draft.mode.defaultPort.toString()
                ) {
                    newMode.defaultPort.toString()
                } else {
                    draft.serverPort
                }
                draft = draft.copy(
                    mode = newMode,
                    serverPort = port,
                    // Metode kanonis mode baru dinyalakan;
                    // metode lain yang sudah dipilih tetap
                    // (gabungan, tidak dimatikan diam-diam).
                    usePayload = draft.usePayload ||
                        newMode == TunnelMode.SSH_PAYLOAD ||
                        newMode == TunnelMode.SSH_WEBSOCKET,
                    useTls = draft.useTls ||
                        newMode == TunnelMode.SSH_SSL_TLS ||
                        newMode == TunnelMode.V2RAY,
                    v2rayTls = draft.v2rayTls ||
                        newMode == TunnelMode.V2RAY,
                    useSlowDns = draft.useSlowDns ||
                        newMode == TunnelMode.SLOW_DNS
                )
            }
        )
        ModeDescriptionCard(mode = draft.mode)
        // Jalur Terpilih 0.1.109: berubah langsung saat
        // chip mode/lapisan diketuk; hanya lapisan yang
        // benar-benar akan jalan yang ditulis.
        JalurTerpilihRow(
            jalur = remember(draft, initial) {
                draftToConfig(draft, initial).jalurTerpilih()
            }
        )
        // Metode gabungan warisan (0.1.81): pindah mode
        // tidak mematikan metode lama (fitur gabungan
        // disengaja), tapi keterangan "tanpa payload/TLS"
        // mode Direct jadi bohong bila warisan masih ON —
        // tampilkan apa adanya, jangan diam.
        if (draft.mode == TunnelMode.SSH_DIRECT &&
            (draft.usePayload || draft.useTls ||
                draft.useSlowDns || draft.useEnhanced)
        ) {
            val inherited = listOfNotNull(
                "Payload".takeIf { draft.usePayload },
                "Enhanced".takeIf { draft.useEnhanced },
                "TLS/SNI".takeIf { draft.useTls },
                "SlowDNS".takeIf { draft.useSlowDns }
            ).joinToString(" + ")
            Text(
                tr("⚠ Metode gabungan masih ON dari mode " +
                    "sebelumnya: $inherited — koneksi Direct " +
                    "ini tetap memakainya. Matikan di " +
                    "Lanjutan > Metode Gabungan untuk SSH polos."),
                color = LuwakTokens.Danger,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (!editorNote.isNullOrBlank()) {
            Text(
                tr(editorNote),
                color = LuwakTokens.White,
                fontSize = 13.sp
            )
        }

        Caption(
            "Tanda * = wajib diisi supaya bisa disimpan. " +
                "Tanpa * = opsional atau tersimpan saja, " +
                "sesuai keterangan di kolomnya."
        )
        EditorField(
            label = "Nama Konfig",
            value = draft.name,
            onValueChange = { draft = draft.copy(name = it) },
            placeholder = "mis. SG-01 SSH WS",
            required = true,
            helper = "Nama bebas untuk daftar server.",
            fieldKey = "name"
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorField(
                // SlowDNS: host/port ini info akun SSH saja,
                // tidak di-dial — tujuan SSH ditentukan server
                // DNSTT (dijelaskan di seksi SlowDNS di bawah).
                label = when {
                    draft.mode == TunnelMode.SLOW_DNS ->
                        "Alamat Server SSH (info akun, opsional)"
                    draft.mode == TunnelMode.PSIPHON ->
                        "Alamat Server (opsional, tersimpan saja)"
                    draft.mode == TunnelMode.WIREGUARD ||
                        (draft.mode == TunnelMode.V2RAY &&
                            draft.v2rayProtocol ==
                            V2RayProtocol.WIREGUARD) ->
                        "Endpoint Peer (Host)"
                    else -> "Alamat Server (Host)"
                },
                value = draft.serverHost,
                onValueChange = { draft = draft.copy(serverHost = it) },
                placeholder = "mis. sg1.example.com atau IP",
                // SlowDNS: info akun saja, tidak di-dial dan
                // tidak wajib (validasi sama, 0.1.79). Raw
                // JSON/.ovpn/entry Psiphon juga mengambil
                // host dari isinya, jadi tanda * mengikuti.
                required = draft.mode != TunnelMode.SLOW_DNS &&
                    draft.mode != TunnelMode.PSIPHON &&
                    !(draft.mode == TunnelMode.V2RAY &&
                        draft.rawV2rayJson.isNotBlank()) &&
                    !(draft.mode == TunnelMode.OPEN_VPN &&
                        draft.rawOvpnConfig.isNotBlank()),
                helper = when {
                    draft.mode == TunnelMode.SLOW_DNS ->
                        "Info akun saja — tidak dihubungi langsung."
                    draft.mode == TunnelMode.PSIPHON ->
                        "Tidak dipakai Psiphon — inti konfig " +
                            "region + server entry di bawah."
                    draft.mode == TunnelMode.UDP_CUSTOM ->
                        "Host akun UDP Custom. Engine belum " +
                            "aktif — tersimpan untuk nanti."
                    draft.mode == TunnelMode.WIREGUARD ||
                        (draft.mode == TunnelMode.V2RAY &&
                            draft.v2rayProtocol ==
                            V2RayProtocol.WIREGUARD) ->
                        "Alamat endpoint peer WireGuard (host:port)."
                    draft.mode == TunnelMode.OPEN_VPN &&
                        draft.rawOvpnConfig.isNotBlank() ->
                        "Diambil dari baris remote profil; " +
                            "kolom ini diabaikan bila profil " +
                            "punya remote."
                    else -> "Host/IP server tujuan."
                },
                fieldKey = "host",
                modifier = Modifier.weight(2f)
            )
            EditorField(
                label = when {
                    draft.mode == TunnelMode.SLOW_DNS ->
                        "Port SSH (info akun, opsional)"
                    draft.mode == TunnelMode.PSIPHON ->
                        "Port (opsional, tersimpan saja)"
                    draft.mode == TunnelMode.WIREGUARD ||
                        (draft.mode == TunnelMode.V2RAY &&
                            draft.v2rayProtocol ==
                            V2RayProtocol.WIREGUARD) ->
                        "Port Endpoint Peer"
                    else -> "Port Server"
                },
                value = draft.serverPort,
                onValueChange = { draft = draft.copy(serverPort = it) },
                keyboardType = KeyboardType.Number,
                required = draft.mode != TunnelMode.SLOW_DNS &&
                    draft.mode != TunnelMode.PSIPHON &&
                    !(draft.mode == TunnelMode.V2RAY &&
                        draft.rawV2rayJson.isNotBlank()) &&
                    !(draft.mode == TunnelMode.OPEN_VPN &&
                        draft.rawOvpnConfig.isNotBlank() &&
                        OpenVpn.parse(draft.rawOvpnConfig).hasRemote),
                helper = when {
                    draft.mode == TunnelMode.SLOW_DNS ->
                        "Satu angka saja, mis. 5300. Info " +
                            "akun saja — tidak menentukan " +
                            "tujuan, server DNSTT yang " +
                            "menentukan."
                    draft.mode == TunnelMode.OPEN_VPN &&
                        draft.rawOvpnConfig.isNotBlank() &&
                        OpenVpn.parse(draft.rawOvpnConfig).hasRemote ->
                        "Diambil dari baris remote profil; " +
                            "kolom ini diabaikan bila profil " +
                            "punya remote."
                    else -> "Angka 1–65535."
                },
                fieldKey = "port",
                modifier = Modifier.weight(1f)
            )
        }

        when (draft.mode) {
            TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD -> {
                SectionLabel("Akun SSH — bagian inti")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorField(
                        label = "Nama pengguna",
                        value = draft.sshUsername,
                        onValueChange = { draft = draft.copy(sshUsername = it) },
                        required = true,
                        helper = "Nama pengguna akun SSH dari penyedia.",
                        fieldKey = "username",
                        modifier = Modifier.weight(1f)
                    )
                    PasswordField(
                        label = "Kata sandi",
                        value = draft.sshPassword,
                        onValueChange = { draft = draft.copy(sshPassword = it) },
                        required = true,
                        helper = "Kata sandi akun SSH yang sama.",
                        fieldKey = "password",
                        modifier = Modifier.weight(1f)
                    )
                }
                // Payload di INTI untuk SSH WS & SSH Payload
                // (0.1.79): dua mode ini memang hidup dari
                // payload, tidak dikubur di Lanjutan. Metode
                // Gabungan di Lanjutan tidak mengulangnya.
                if (draft.mode == TunnelMode.SSH_WEBSOCKET ||
                    draft.mode == TunnelMode.SSH_PAYLOAD
                ) {
                    EditorField(
                        label = "Payload (teks opsional)",
                        value = draft.payload,
                        onValueChange = {
                            draft = draft.copy(payload = it)
                        },
                        placeholder = "GET / HTTP/1.1[crlf]Host: [host]" +
                            "[crlf]User-Agent: [ua][crlf][crlf]",
                        singleLine = false,
                        minLines = 3,
                        helper = "Chip Payload sudah otomatis ON untuk mode ini — jangan dimatikan (Lanjutan). " +
                            "Teks kosong = request bawaan. Token: " +
                            "[host] [port] [sni] [ua] [auth] " +
                            "[crlf] [split] [delay] [rotate=a;b].",
                        fieldKey = "payload"
                    )
                }
                // SNI di bagian INTI (0.1.29): mode SSH + SSL/TLS
                // (SNI) atau metode TLS/SNI menyala = field SNI
                // langsung terlihat, tidak terkubur di Lanjutan.
                // MethodSection di Lanjutan tidak mengulang field
                // ini (showSniField=false); versi SNI/TLS +
                // allowInsecure tetap di sana.
                if (draft.mode == TunnelMode.SSH_SSL_TLS ||
                    draft.useTls
                ) {
                    SniCoreField(
                        draft = draft,
                        onDraftChange = { draft = it }
                    )
                }
                if (draft.mode == TunnelMode.SSH_SSL_TLS) {
                    // Perilaku otomatis engine (0.1.81):
                    // keterangan lama cuma "Payload
                    // opsional" — user tidak tahu payload
                    // terisi dikirim sesudah TLS dan payload
                    // kosong bergantian saat retry.
                    Text(
                        tr("Payload terisi (di Lanjutan > Metode " +
                            "Gabungan) otomatis dikirim sesudah " +
                            "TLS. Payload kosong: percobaan " +
                            "bergantian TLS langsung dan payload " +
                            "bawaan saat handshake diulang."),
                        color = LuwakTokens.White,
                        fontSize = 12.sp
                    )
                }
            }
            TunnelMode.V2RAY -> {
                V2RayFields(
                    draft = draft,
                    onDraftChange = { draft = it }
                )
            }
            TunnelMode.SHADOWSOCKS -> {
                SectionLabel("Shadowsocks")
                PasswordField(
                    label = "Kata sandi",
                    value = draft.v2rayPassword,
                    onValueChange = { draft = draft.copy(v2rayPassword = it) },
                    required = true,
                    helper = "Kata sandi Shadowsocks dari penyedia server.",
                    fieldKey = "v2rayPassword"
                )
                Text(
                    tr("Method (cipher) *"),
                    color = LuwakTokens.Gold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Caption("Cipher enkripsi; harus sama persis dengan server.")
                ChipGrid(
                    columns = 2,
                    labels = SS_METHOD_CHIPS,
                    selectedIndex = SS_METHOD_CHIPS.indexOfFirst {
                        it.equals(draft.v2rayMethod.trim(), ignoreCase = true)
                    },
                    onSelect = { draft = draft.copy(v2rayMethod = SS_METHOD_CHIPS[it]) }
                )
                EditorField(
                    label = "Method lain (tulis manual bila perlu)",
                    value = draft.v2rayMethod,
                    onValueChange = { draft = draft.copy(v2rayMethod = it) },
                    placeholder = "aes-128-gcm",
                    required = true,
                    helper = "Harus sama persis dengan method server.",
                    fieldKey = "ssMethod"
                )
                EditorField(
                    label = "Plugin SIP003",
                    value = draft.ssPlugin,
                    onValueChange = { draft = draft.copy(ssPlugin = it) },
                    placeholder = "obfs-local / v2ray-plugin tidak bisa dipakai",
                    helper = "Tidak didukung — kosongkan. Terisi = konfig ditolak saat simpan.",
                    fieldKey = "ssPlugin"
                )
            }
            TunnelMode.WIREGUARD -> {
                SectionLabel("WireGuard")
                WireGuardKeyFields(
                    draft = draft,
                    onDraftChange = { draft = it }
                )
            }
            TunnelMode.HYSTERIA2 -> {
                SectionLabel("Hysteria2 — 1. Akun & TLS")
                PasswordField(
                    label = "Kata sandi (Auth)",
                    value = draft.hysteriaAuth,
                    onValueChange = { draft = draft.copy(hysteriaAuth = it) },
                    required = true,
                    helper = "Auth/kata sandi akun Hysteria2.",
                    fieldKey = "hysteriaAuth"
                )
                EditorField(
                    label = "SNI (opsional)",
                    value = draft.sni,
                    onValueChange = { draft = draft.copy(sni = it) },
                    placeholder = "kosong = pakai server host",
                    helper = "Nama TLS server; kosong = host di atas.",
                    fieldKey = "sni"
                )
                ToggleRow(
                    label = "Insecure (tidak aman)",
                    checked = draft.hysteriaInsecure,
                    onCheckedChange = {
                        draft = draft.copy(hysteriaInsecure = it)
                    },
                    helper = "Lewati verifikasi sertifikat. Hanya untuk server sertifikat self-signed."
                )
                if (draft.hysteriaInsecure) {
                    Text(
                        tr("Sertifikat server tidak diverifikasi — koneksi " +
                            "bisa disadap/di-MITM. Nyalakan hanya kalau " +
                            "server memang pakai sertifikat self-signed."),
                        color = LuwakTokens.Danger,
                        fontSize = 12.sp
                    )
                }
                SectionLabel("Hysteria2 — 2. Obfs (pengaburan QUIC)")
                Caption("Pengaburan trafik QUIC; pilih hanya bila server memakainya.")
                ChipGrid(
                    labels = HYSTERIA_OBFS_LABELS,
                    selectedIndex = HYSTERIA_OBFS_VALUES.indexOf(
                        draft.hysteriaObfsType.trim().lowercase()
                    ),
                    onSelect = {
                        draft = draft.copy(
                            hysteriaObfsType = HYSTERIA_OBFS_VALUES[it]
                        )
                    }
                )
                PasswordField(
                    label = "Kata sandi Obfs",
                    value = draft.hysteriaObfsPassword,
                    onValueChange = {
                        draft = draft.copy(hysteriaObfsPassword = it)
                    },
                    required = draft.hysteriaObfsType.isNotBlank(),
                    helper = "Wajib bila obfs salamander/gecko dipilih.",
                    fieldKey = "hysteriaObfsPassword"
                )
                SectionLabel("Hysteria2 — 3. Bandwidth & Port")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorField(
                        label = "Up Mbps (0 = auto BBR)",
                        value = draft.hysteriaUpMbps,
                        onValueChange = {
                            draft = draft.copy(hysteriaUpMbps = it)
                        },
                        placeholder = "0",
                        keyboardType = KeyboardType.Number,
                        helper = "0/kosong = auto.",
                        fieldKey = "hysteriaUp",
                        modifier = Modifier.weight(1f)
                    )
                    EditorField(
                        label = "Down Mbps (0 = auto BBR)",
                        value = draft.hysteriaDownMbps,
                        onValueChange = {
                            draft = draft.copy(hysteriaDownMbps = it)
                        },
                        placeholder = "0",
                        keyboardType = KeyboardType.Number,
                        helper = "0/kosong = auto.",
                        fieldKey = "hysteriaDown",
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    tr("Bandwidth 0/kosong = otomatis (BBR). Isi hanya " +
                        "kalau server membatasi bandwidth akunmu."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
                EditorField(
                    label = "Port Hopping Range (opsional)",
                    value = draft.hysteriaPortRange,
                    onValueChange = {
                        draft = draft.copy(hysteriaPortRange = it)
                    },
                    placeholder = "mis. 20000-30000, kosong = port tunggal",
                    helper = "Format awal-akhir, mis. 20000-30000.",
                    fieldKey = "hysteriaPortRange"
                )
                Text(
                    tr("Kalau range diisi, port server di atas disamakan " +
                        "ke awal range saat disimpan."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
                SectionLabel("Hysteria2 — 4. Keamanan")
                EditorField(
                    label = "Pin SHA256 Sertifikat (opsional)",
                    value = draft.hysteriaPinSha256,
                    onValueChange = {
                        draft = draft.copy(hysteriaPinSha256 = it)
                    },
                    placeholder = "kosong = tanpa pinning",
                    helper = "Sidik jari SHA256 sertifikat dari " +
                        "penyedia (hex 64 karakter, boleh " +
                        "dipisah ':'). Kosong = tanpa pinning.",
                    fieldKey = "hysteriaPin"
                )
            }
            TunnelMode.OPEN_VPN -> {
                SectionLabel("OpenVPN")
                Text(
                    tr("Paste profil .ovpn utuh dari penyedia server " +
                        "(remote, proto, CA inline <ca>). Nama pengguna/" +
                        "kata sandi di bawah untuk auth-user-pass — " +
                        "keduanya tidak ada di dalam file .ovpn."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
                EditorField(
                    label = "Profil .ovpn (paste / edit)",
                    required = true,
                    value = draft.rawOvpnConfig,
                    onValueChange = {
                        draft = draft.copy(rawOvpnConfig = it)
                    },
                    placeholder = "client\ndev tun\nproto udp\n" +
                        "remote host 1194\n<ca>...</ca>",
                    singleLine = false,
                    minLines = 8,
                    helper = "Wajib isi profil utuh termasuk CA inline <ca> — kosong ditolak saat simpan.",
                    fieldKey = "rawOvpn"
                )
                OpenVpnParseInfo(draft.rawOvpnConfig)
                // Label + tanda wajib mengikuti profil
                // (0.1.81): auth-user-pass = wajib, bukan
                // "(opsional)" yang menyesatkan.
                val ovpnAuth = draft.rawOvpnConfig.isNotBlank() &&
                    OpenVpn.parse(draft.rawOvpnConfig).hasAuthUserPass
                EditorField(
                    label = "Nama pengguna",
                    value = draft.sshUsername,
                    onValueChange = { draft = draft.copy(sshUsername = it) },
                    required = ovpnAuth,
                    helper = if (ovpnAuth) {
                        "Wajib: profil ini meminta login auth-user-pass."
                    } else {
                        "Opsional: untuk auth-user-pass bila profil memintanya."
                    },
                    fieldKey = "username"
                )
                PasswordField(
                    label = "Kata sandi",
                    value = draft.sshPassword,
                    onValueChange = { draft = draft.copy(sshPassword = it) },
                    required = ovpnAuth,
                    helper = if (ovpnAuth) {
                        "Wajib: pasangan nama pengguna auth-user-pass di atas."
                    } else {
                        "Opsional: pasangan nama pengguna di atas."
                    },
                    fieldKey = "password"
                )
                ModeNote(
                    "OpenVPN",
                    "Engine OpenVPN native aktif sejak 0.1.20 " +
                        "(OpenVPN3 3.11.8, lisensi MPL-2.0, JNI " +
                        "sendiri) — CONNECT memakai profil ini " +
                        "apa adanya, belum terverifikasi di " +
                        "perangkat/server asli. Profil comp-lzo, " +
                        "cipher BF-CBC, dev tap, atau cert/key " +
                        "file eksternal ditolak jujur saat CONNECT."
                )
            }
            TunnelMode.UDP_CUSTOM -> {
                SectionLabel("UDP Custom")
                Text(
                    tr("Akun UDP Custom memakai nama pengguna/kata sandi " +
                        "akun SSH dan range port UDP server " +
                        "(format akun host:1-65535@username:password)."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
                EditorField(
                    label = "Nama pengguna",
                    value = draft.sshUsername,
                    onValueChange = { draft = draft.copy(sshUsername = it) },
                    required = true,
                    helper = "Nama pengguna akun UDP Custom/SSH — inti akun.",
                    fieldKey = "username"
                )
                PasswordField(
                    label = "Kata sandi",
                    value = draft.sshPassword,
                    onValueChange = { draft = draft.copy(sshPassword = it) },
                    required = true,
                    helper = "Kata sandi akun yang sama — inti akun.",
                    fieldKey = "password"
                )
                EditorField(
                    label = "Range Port UDP (opsional)",
                    value = draft.udpPortRange,
                    onValueChange = {
                        draft = draft.copy(udpPortRange = it)
                    },
                    placeholder = "mis. 1-65535, kosong = port tunggal",
                    helper = "Format awal-akhir, mis. 1-65535.",
                    fieldKey = "udpRange"
                )
                ModeNote(
                    "UDP Custom",
                    "Engine UDP Custom belum aktif — client resmi " +
                        "tertutup, jadi belum bisa dibuat tanpa " +
                        "source/izin resmi atau server uji. Konfig " +
                        "tetap bisa disimpan; CONNECT akan gagal " +
                        "dengan pesan jelas."
                )
            }
            TunnelMode.SLOW_DNS -> {
                SectionLabel("SlowDNS / DNSTT (SSH over DNSTT)")
                Text(
                    tr("SlowDNS menjalankan SSH lewat tunnel DNS (dnstt). " +
                        "SSH Host/Port di atas hanya info akun — tujuan " +
                        "SSH ditentukan server DNSTT, bukan di-dial " +
                        "langsung. Resolver Otomatis/UDP/DoH/DoT; " +
                        "kecepatan tunnel DNS memang lambat."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
                EditorField(
                    label = "Nama pengguna",
                    value = draft.sshUsername,
                    onValueChange = { draft = draft.copy(sshUsername = it) },
                    required = true,
                    helper = "Nama pengguna akun SSH di balik DNSTT.",
                    fieldKey = "username"
                )
                PasswordField(
                    label = "Kata sandi",
                    value = draft.sshPassword,
                    onValueChange = { draft = draft.copy(sshPassword = it) },
                    required = true,
                    helper = "Kata sandi akun SSH yang sama.",
                    fieldKey = "password"
                )
                EditorField(
                    label = "DNSTT Nameserver (server name)",
                    value = draft.dnsttServerName,
                    onValueChange = { draft = draft.copy(dnsttServerName = it) },
                    placeholder = "mis. t.example.com",
                    required = true,
                    helper = "Domain nameserver DNSTT dari penyedia.",
                    fieldKey = "slowDnsNs"
                )
                EditorField(
                    label = "DNSTT Public Key (64 hex)",
                    value = draft.dnsttPublicKey,
                    onValueChange = { draft = draft.copy(dnsttPublicKey = it) },
                    placeholder = "64 karakter hex dari server DNSTT",
                    required = true,
                    helper = "Tepat 64 karakter hex (32 byte).",
                    fieldKey = "slowDnsKey"
                )
                SlowDnsResolverFields(
                    draft = draft,
                    onDraftChange = { draft = it }
                )
                // Sama seperti SSH: metode TLS/SNI menyala =
                // field SNI di bagian inti, bukan di Lanjutan.
                if (draft.useTls) {
                    SniCoreField(
                        draft = draft,
                        onDraftChange = { draft = it }
                    )
                }
            }
            TunnelMode.PSIPHON -> {
                SectionLabel("Psiphon — Region & Server Entry")
                Text(
                    tr("Pilih region egress (kosong = otomatis). " +
                        "Region nyata nanti = lokasi VPS server " +
                        "Psiphon sendiri; app tidak menjamin " +
                        "region lain tersedia."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
                EditorField(
                    label = "Region (kode negara, opsional)",
                    value = draft.psiphonRegion,
                    onValueChange = {
                        draft = draft.copy(psiphonRegion = it)
                    },
                    placeholder = "mis. SG / US / NL, kosong = otomatis",
                    helper = "Kode negara 2 huruf, atau kosongkan.",
                    fieldKey = "psiphonRegion"
                )
                EditorField(
                    label = "Server entry (isi server-entry.dat, opsional)",
                    value = draft.psiphonServerEntry,
                    onValueChange = {
                        draft = draft.copy(psiphonServerEntry = it)
                    },
                    placeholder = "tempel isi .dat milikmu",
                    singleLine = false,
                    minLines = 4,
                    helper = "Entry dari server Psiphon milikmu sendiri.",
                    fieldKey = "psiphonEntry"
                )
                EditorField(
                    label = "JSON Server Entry (opsional)",
                    value = draft.psiphonServerEntryJson,
                    onValueChange = {
                        draft = draft.copy(
                            psiphonServerEntryJson = it
                        )
                    },
                    placeholder = "{ ... }",
                    singleLine = false,
                    minLines = 4,
                    helper = "Object JSON utuh, atau kosongkan.",
                    fieldKey = "psiphonEntryJson"
                )
                Caption(
                    "Proxy Psiphon (bila chip Payload ON) ada di " +
                        "Lanjutan, di bawah chip Metode Gabungan."
                )
                ModeNote(
                    "Psiphon",
                    "Engine Psiphon belum aktif: jalur yang " +
                        "dipilih adalah server Psiphon sendiri " +
                        "(VPS + server entry kustom milikmu, " +
                        "core GPL proses terpisah) dan VPS-nya " +
                        "belum siap. Region, entry, dan metode " +
                        "tersimpan apa adanya; CONNECT gagal " +
                        "dengan pesan presisi sampai itu siap. " +
                        "Jangan tempel entry/channel aplikasi lain."
                )
            }
        }


        // Lanjutan di BAWAH semua field inti (0.1.79, audit
        // editor): DNS/Custom IP, Metode Gabungan, Remote
        // Proxy, UDPGW. Dulu seksi ini di tengah form,
        // sebelum akun/kredensial mode terpilih.
        AdvancedToggleRow(
            open = advancedOpen,
            subtitle = when (draft.mode) {
                TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
                TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD ->
                    "SSH: DNS, metode gabungan, proxy jarak jauh, UDPGW"
                TunnelMode.V2RAY ->
                    "V2Ray: DNS + metode gabungan (TLS/REALITY di inti)"
                TunnelMode.SLOW_DNS ->
                    "SlowDNS: DNS, metode di atas DNSTT, UDPGW"
                TunnelMode.OPEN_VPN ->
                    "OpenVPN: DNS + metode tersimpan (TLS dari profil)"
                TunnelMode.UDP_CUSTOM ->
                    "UDP Custom: DNS + metode tersimpan"
                TunnelMode.PSIPHON ->
                    "Psiphon: DNS, metode + proxy tersimpan"
                TunnelMode.SHADOWSOCKS, TunnelMode.WIREGUARD,
                TunnelMode.HYSTERIA2 ->
                    "${draft.mode.label}: DNS saja"
            },
            onToggle = { advancedOpen = !advancedOpen }
        )
        if (advancedOpen) {

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorField(
                    label = "DNS Server",
                    value = draft.dnsServer,
                    onValueChange = { draft = draft.copy(dnsServer = it) },
                    placeholder = "1.1.1.1",
                    helper = "IP literal DNS di dalam tunnel. " +
                        "Kosong = 1.1.1.1.",
                    fieldKey = "dns",
                    modifier = Modifier.weight(1f)
                )
                EditorField(
                    label = "DNS Server 2 (opsional)",
                    value = draft.dnsServer2,
                    onValueChange = { draft = draft.copy(dnsServer2 = it) },
                    placeholder = "mis. 8.8.8.8",
                    helper = "IP literal DNS kedua — keduanya " +
                        "dipasang, bukan cadangan. Kosong = " +
                        "hanya DNS utama.",
                    fieldKey = "dns2",
                    modifier = Modifier.weight(1f)
                )
            }
            EditorField(
                label = "Custom IP (opsional)",
                value = draft.customIp,
                onValueChange = { draft = draft.copy(customIp = it) },
                placeholder = "kosong = host asli",
                helper = "Mode SSH: mengganti alamat TCP tujuan. " +
                    "Host asli tetap dipakai SNI & " +
                    "payload [host]. IP literal, kosong = " +
                    "host asli.",
                fieldKey = "customIp"
            )
            if (draft.mode !in setOf(
                    TunnelMode.SSH_DIRECT,
                    TunnelMode.SSH_WEBSOCKET,
                    TunnelMode.SSH_SSL_TLS,
                    TunnelMode.SSH_PAYLOAD
                )
            ) {
                Text(
                    tr("Custom IP hanya dipakai mode " +
                        "SSH; untuk mode " +
                        "${draft.mode.label} nilainya " +
                        "tersimpan saja dan diabaikan " +
                        "saat connect."),
                    color = LuwakTokens.White,
                    fontSize = 12.sp
                )
            }

            when (draft.mode) {
                TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
                TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD -> {

                    MethodSection(
                        draft = draft,
                        onDraftChange = { draft = it },
                        showSshMode = true,
                        showSniField = false,
                        // Payload WS/Payload ada di inti.
                        showPayloadField = draft.mode !in setOf(
                            TunnelMode.SSH_WEBSOCKET,
                            TunnelMode.SSH_PAYLOAD
                        ),
                        note = "Urutan nyata: SlowDNS (bila ON) / TCP+proxy " +
                            "-> HCR -> TLS/SNI -> Payload -> " +
                            "Enhanced (banner SSH dilepas) -> SSH."
                    )
                    Text(
                        tr("Proxy Jarak Jauh / Remote Proxy (opsional)"),
                        color = LuwakTokens.Gold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    ToggleRow(
                        label = "Pakai Proxy Jarak Jauh",
                        checked = proxyOpen,
                        onCheckedChange = { on ->
                            proxyOpen = on
                            if (!on) {
                                // OFF = nilai dikosongkan,
                                // supaya proxy tidak diam-diam
                                // tetap dipakai engine.
                                draft = draft.copy(
                                    proxyHost = "",
                                    proxyPort = "",
                                    proxyScheme = "",
                                    remoteProxyUsername = "",
                                    remoteProxyPassword = ""
                                )
                            }
                        },
                        helper = "OFF = kolom proxy disembunyikan " +
                            "dan nilainya dikosongkan."
                    )
                    if (proxyOpen) {
                    val proxySchemes = listOf(
                        "", "http", "https", "socks5", "socks4a", "socks4"
                    )
                    Caption("Jenis proxy perantara sebelum server SSH; Auto = tebak dari alamat.")
                    ChipGrid(
                        labels = listOf(
                            "Auto", "HTTP", "HTTPS", "SOCKS5",
                            "SOCKS4a", "SOCKS4"
                        ),
                        selectedIndex = proxySchemes.indexOf(
                            draft.proxyScheme.lowercase()
                        ),
                        onSelect = {
                            draft = draft.copy(
                                proxyScheme = proxySchemes[it]
                            )
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorField(
                            label = "Alamat Proxy (opsional)",
                            value = draft.proxyHost,
                            onValueChange = { draft = draft.copy(proxyHost = it) },
                            helper = "Kosong = tanpa proxy. Format: host, host:port, " +
                                "user:pass@host:port, atau URL http:// https:// " +
                                "socks5:// socks4a:// socks4:// — port di URL " +
                                "mengalahkan kolom Proxy Port.",
                            fieldKey = "proxyHost",
                            modifier = Modifier.weight(2f)
                        )
                        EditorField(
                            label = "Proxy Port",
                            value = draft.proxyPort,
                            onValueChange = { draft = draft.copy(proxyPort = it) },
                            keyboardType = KeyboardType.Number,
                            helper = "Angka 1–65535.",
                            fieldKey = "proxyPort",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorField(
                            label = "Nama pengguna Proxy (opsional)",
                            value = draft.remoteProxyUsername,
                            onValueChange = {
                                draft = draft.copy(remoteProxyUsername = it)
                            },
                            helper = "Bila proxy minta login.",
                            fieldKey = "proxyUsername",
                            modifier = Modifier.weight(1f)
                        )
                        PasswordField(
                            label = "Kata sandi Proxy",
                            value = draft.remoteProxyPassword,
                            onValueChange = {
                                draft = draft.copy(remoteProxyPassword = it)
                            },
                            helper = "Pasangan nama pengguna proxy.",
                            fieldKey = "proxyPassword",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    }
                    UdpGwFields(
                        draft = draft,
                        onDraftChange = { draft = it }
                    )

                }
                TunnelMode.V2RAY -> {

                    MethodSection(
                        draft = draft,
                        onDraftChange = { draft = it },
                        showSniField = false,
                        showTlsChip = false,
                        note = "TLS V2Ray diatur di inti grup " +
                            "V2Ray — 4. TLS / REALITY (satu tempat), " +
                            "bukan chip di sini. TLS/SNI/allowInsecure nyata lewat security " +
                            "Xray hanya untuk VMess/VLESS/Trojan; " +
                            "Shadowsocks/WireGuard/SOCKS5/HTTP " +
                            "menyimpannya saja (diabaikan). " +
                            "SlowDNS tempelan nyata untuk " +
                            "VMess/VLESS/Trojan WebSocket tanpa " +
                            "TLS/REALITY/flow; Payload di atas " +
                            "Xray tersimpan saja."
                    )

                }
                TunnelMode.OPEN_VPN -> {

                    MethodSection(
                        draft = draft,
                        onDraftChange = { draft = it },
                        note = "Payload/TLS/SlowDNS tersimpan; OpenVPN " +
                            "memakai TLS dari profil .ovpn-nya sendiri, " +
                            "metode ini belum dipakai engine."
                    )

                }
                TunnelMode.UDP_CUSTOM -> {

                    MethodSection(
                        draft = draft,
                        onDraftChange = { draft = it },
                        note = "SNI kosong = otomatis pakai server host. " +
                            "Semua metode tersimpan — engine UDP Custom " +
                            "belum ada."
                    )

                }
                TunnelMode.SLOW_DNS -> {

                    MethodSection(
                        draft = draft,
                        onDraftChange = { draft = it },
                        showSshMode = true,
                        showSniField = false,
                        showSlowDnsFields = false,
                        note = "TLS/Payload/HCR/Enhanced di atas " +
                            "stream DNSTT nyata."
                    )
                    UdpGwFields(
                        draft = draft,
                        onDraftChange = { draft = it }
                    )

                }
                TunnelMode.PSIPHON -> {

                    MethodSection(
                        draft = draft,
                        onDraftChange = { draft = it },
                        note = "Metode tersimpan apa adanya; engine " +
                            "Psiphon belum aktif (server " +
                            "sendiri/VPS belum siap)."
                    )

                    if (draft.usePayload) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EditorField(
                                label = "Proxy Host (opsional)",
                                value = draft.proxyHost,
                                onValueChange = {
                                    draft = draft.copy(proxyHost = it)
                                },
                                helper = "Kosong = tanpa proxy. Format: host, host:port, user:pass@host:port, atau URL http:// https:// socks5:// socks4a:// socks4:// (tersimpan saja).",
                                fieldKey = "proxyHost",
                                modifier = Modifier.weight(2f)
                            )
                            EditorField(
                                label = "Proxy Port",
                                value = draft.proxyPort,
                                onValueChange = {
                                    draft = draft.copy(proxyPort = it)
                                },
                                keyboardType = KeyboardType.Number,
                                helper = "Angka 1–65535.",
                                fieldKey = "proxyPort",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                TunnelMode.SHADOWSOCKS, TunnelMode.WIREGUARD,
                TunnelMode.HYSTERIA2 -> Unit
            }
        }

        ToggleRow(
            label = "Jadikan konfig aktif",
            checked = makeActive,
            enabled = true,
            onCheckedChange = { makeActive = it },
            helper = "Konfig aktif yang dipakai tombol CONNECT di Beranda."
        )
        if (initiallyActive && makeActive) {
            Text(
                tr("Konfig ini sedang aktif — tetap aktif setelah disimpan."),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }
        if (initiallyActive && !makeActive) {
            Text(
                tr("Konfig ini akan BERHENTI jadi aktif setelah " +
                    "disimpan — tidak ada konfig aktif sampai kamu " +
                    "memilih satu di Daftar Server, dan CONNECT " +
                    "tidak jalan sebelum itu."),
                color = LuwakTokens.Danger,
                fontSize = 12.sp
            )
        }

        if (error.isNotBlank()) {
            Text(tr(error), color = LuwakTokens.Danger, fontSize = 13.sp)
        }

        // Tes Host (Ping) dari editor (0.1.79): validasi penuh
        // dulu (kolom salah ditandai + di-scroll), lalu ping
        // ICMP host tujuan. JUJUR: ini BUKAN CONNECT dan
        // tidak membuktikan username/password/tunnel jalan —
        // hanya host terjangkau dari jaringan saat ini.
        // Server bisa memblokir ICMP walau tunnel-nya sehat.
        Button(
            onClick = {
                val validationError = validateDraftDetailed(draft)
                if (validationError != null) {
                    showValidationError(validationError)
                } else {
                    error = ""
                    errorField = null
                    testing = true
                    testOk = null
                    testResult = "Validasi lolos. Ping host " +
                        "berjalan (maks ~15 detik)…"
                    val target = pingTargetFor(draft)
                    val mode = draft.mode
                    testScope.launch {
                        if (target.isNullOrBlank()) {
                            testing = false
                            testOk = false
                            testResult = "Validasi lolos, tapi " +
                                "tidak ada host yang bisa " +
                                "di-ping untuk mode ini " +
                                "(mis. hanya server entry) — " +
                                "tes jaringan tidak dijalankan."
                        } else {
                            val (ms, _) = withContext(
                                Dispatchers.IO
                            ) {
                                Ping.pingHost(target)
                            }
                            testing = false
                            if (ms != null) {
                                testOk = true
                                testResult = "Validasi lolos. " +
                                    "Ping host berhasil: " +
                                    "$ms ms. Ini hanya host " +
                                    "terjangkau — bukan bukti " +
                                    "akun/tunnel/CONNECT jalan" +
                                    when (mode) {
                                        TunnelMode.SLOW_DNS ->
                                            " (yang di-ping " +
                                                "nameserver DNSTT, " +
                                                "bukan tunnel DNS-nya)."
                                        TunnelMode.UDP_CUSTOM,
                                        TunnelMode.HYSTERIA2 ->
                                            " (ping ICMP, bukan " +
                                                "UDP/QUIC mode ini)."
                                        else -> "."
                                    }
                            } else {
                                testOk = false
                                testResult = "Validasi lolos, " +
                                    "tapi ping host tidak ada " +
                                    "respons. Server bisa " +
                                    "memblokir ICMP — ini " +
                                    "bukan bukti tunnel gagal. " +
                                    "Cek host/port, lalu coba " +
                                    "CONNECT untuk bukti nyata."
                            }
                        }
                    }
                }
            },
            enabled = !testing,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            // 0.1.82: gradasi merah-cyan kayak CONNECT +
            // outline emas + teks putih; saat tes jalan
            // (disabled) latar InnerCard gelap.
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.OnConnectGradient,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = LuwakTokens.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .then(
                    if (testing) {
                        Modifier.background(
                            LuwakTokens.InnerCard,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                    } else {
                        Modifier.background(
                            LuwakTokens.ConnectGradient,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                    }
                )
                .goldCornerLines(LuwakTokens.ButtonRadius)
        ) {
            Text(
                if (testing) {
                    tr("Tes berjalan…")
                } else {
                    tr("Tes Host (Ping)")
                },
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            tr("Validasi isian + ping host server — bukan CONNECT, " +
                "tidak membuktikan akun/tunnel jalan."),
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        if (testResult.isNotBlank()) {
            Text(
                tr(testResult),
                color = when (testOk) {
                    true -> LuwakTokens.Green
                    false -> LuwakTokens.Danger
                    null -> LuwakTokens.White
                },
                fontSize = 13.sp
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Mock editor: Batal outline pink, Simpan
            // gradien cyan -> pink. Tinggi/radius seragam.
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Pink),
                colors = ButtonDefaults.outlinedButtonColors(
                    // Teks tombol putih; aksen merah di border.
                    contentColor = LuwakTokens.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .goldCornerLines(LuwakTokens.ButtonRadius)
            ) {
                Text(tr("Batal"), fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    val validationError = validateDraftDetailed(draft)
                    if (validationError != null) {
                        showValidationError(validationError)
                    } else if (onSave(draftToConfig(draft, initial), makeActive)) {
                        error = ""
                        errorField = null
                    } else {
                        error = "Gagal menyimpan — konfig tidak ditemukan " +
                            "di daftar (mungkin sudah dihapus). Batal, lalu coba lagi."
                    }
                },
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = LuwakTokens.OnConnectGradient
                ),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .goldCornerLines(LuwakTokens.ButtonRadius)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            LuwakTokens.ConnectGradient,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tr("Simpan"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
    }
}

/**
 * Host yang di-ping tombol Tes Host (Ping) editor: tujuan
 * sebenarnya per mode (remote .ovpn, outbound Raw JSON,
 * nameserver DNSTT untuk SlowDNS), bukan selalu kolom
 * host. Null/kosong = tidak ada yang bisa di-ping jujur.
 * Nilai host tidak pernah ditulis ke log/teks hasil.
 */
private fun pingTargetFor(draft: ConfigDraft): String? =
    when (draft.mode) {
        TunnelMode.SLOW_DNS -> draft.dnsttServerName.trim()
        TunnelMode.OPEN_VPN ->
            if (draft.rawOvpnConfig.isNotBlank()) {
                OpenVpn.parse(draft.rawOvpnConfig)
                    .takeIf { it.hasRemote }?.remoteHost
                    ?: draft.serverHost.trim()
            } else {
                draft.serverHost.trim()
            }
        TunnelMode.V2RAY ->
            if (draft.rawV2rayJson.isNotBlank()) {
                RawV2rayJson.summarize(draft.rawV2rayJson)
                    ?.host?.trim()
                    ?: draft.serverHost.trim()
            } else {
                draft.serverHost.trim()
            }
        else -> draft.serverHost.trim()
    }.takeIf { it.isNotBlank() }

/**
 * Field SNI bagian inti editor (0.1.29): tampil langsung
 * untuk mode SSH + SSL/TLS (SNI) / metode TLS/SNI menyala,
 * tanpa harus membuka Lanjutan. Nilai yang sama dengan
 * field SNI lama di MethodSection (draft.sni) — pemanggil
 * mematikan field di sana (showSniField=false) supaya tidak
 * dobel. Versi SNI/TLS + allowInsecure tetap di Lanjutan >
 * Metode Gabungan.
 */
@Composable
private fun SniCoreField(
    draft: ConfigDraft,
    onDraftChange: (ConfigDraft) -> Unit
) {
    EditorField(
        label = "SNI / Bug Host (opsional)",
        value = draft.sni,
        onValueChange = { onDraftChange(draft.copy(sni = it)) },
        placeholder = "kosong = pakai server host",
        helper = "Kosong = otomatis pakai server host. " +
            "Versi TLS + allowInsecure di Lanjutan.",
        fieldKey = "sni"
    )
}

/**
 * Field UDPGW (0.1.32) di bagian Lanjutan mode SSH/
 * SlowDNS: alamat badvpn-udpgw di sisi server SSH untuk
 * UDP non-DNS lewat tunnel. Label jujur: bukan protokol
 * UDP Custom, akun UDP Custom tidak kompatibel.
 */
@Composable
private fun UdpGwFields(
    draft: ConfigDraft,
    onDraftChange: (ConfigDraft) -> Unit
) {
    Text(
        tr("UDP lewat SSH — UDPGW/BadVPN (opsional)"),
        color = LuwakTokens.Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
    Text(
        tr("UDP non-DNS (QUIC/game/VoIP) diteruskan ke " +
            "badvpn-udpgw di server SSH lewat channel SSH, " +
            "bila server menjalankannya. Kosong = default " +
            "127.0.0.1:7300. Ini bukan protokol UDP Custom — " +
            "akun UDP Custom tidak kompatibel dengan jalur " +
            "ini. Tanpa udpgw di server, UDP non-DNS " +
            "dibuang dan kegagalannya ditulis di log."),
        color = LuwakTokens.White,
        fontSize = 12.sp
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorField(
            label = "Host UDPGW (di server)",
            value = draft.udpGwHost,
            onValueChange = {
                onDraftChange(draft.copy(udpGwHost = it))
            },
            placeholder = "127.0.0.1",
            helper = "Kosong = 127.0.0.1.",
            fieldKey = "udpGwHost",
            modifier = Modifier.weight(2f)
        )
        EditorField(
            label = "Port UDPGW",
            value = draft.udpGwPort,
            onValueChange = {
                onDraftChange(draft.copy(udpGwPort = it))
            },
            placeholder = "7300",
            keyboardType = KeyboardType.Number,
            helper = "Kosong = 7300.",
            fieldKey = "udpGwPort",
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Seksi Metode Gabungan (0.1.23) gaya Luwaklieuk: chip
 * Payload/Enhanced/TLS/SlowDNS bisa digabung, field adaptif
 * muncul mengikuti metode yang ON. [note] menyebut jujur
 * mana yang nyata dipakai engine mode ini.
 */
@Composable
private fun MethodSection(
    draft: ConfigDraft,
    onDraftChange: (ConfigDraft) -> Unit,
    showSshMode: Boolean = false,
    showSniField: Boolean = true,
    showSlowDnsFields: Boolean = true,
    // SSH WS/Payload: payload sudah di inti (0.1.79).
    showPayloadField: Boolean = true,
    // V2Ray: TLS diatur di inti grup TLS/REALITY saja,
    // chip di sini disembunyikan supaya satu tempat.
    showTlsChip: Boolean = true,
    note: String
) {
    SectionLabel("Metode Gabungan")
    Caption("Lapisan tambahan yang bisa digabung; nyalakan hanya yang akunmu pakai.")
    if (showSshMode) {
        Text(
            tr("SSH Mode"),
            color = LuwakTokens.Gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Caption("Standard = SSH langsung; HCR = lewat HTTP CONNECT dulu.")
        ChipGrid(
            labels = SshMode.entries.map { it.label },
            selectedIndex = SshMode.entries.indexOf(draft.sshMode),
            onSelect = {
                onDraftChange(draft.copy(sshMode = SshMode.entries[it]))
            }
        )
        if (draft.sshMode == SshMode.HCR) {
            Text(
                tr("HCR: HTTP CONNECT ke host:port akun, lalu TLS " +
                    "opsional + payload di atasnya. Proxy Host " +
                    "harus kosong."),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }
    }
    Caption("Payload=request HTTP awal; Enhanced=lepas banner SSH; TLS/SNI=bungkus TLS; SlowDNS=lewat DNS.")
    // Preset stunnel 0.1.111: SSH dibungkus TLS polos
    // (tanpa payload/proxy/SlowDNS/Enhanced) — kabel yang
    // sama dengan TLS/SNI kita, satu ketuk menyetelnya.
    if (draft.mode in setOf(
            TunnelMode.SSH_DIRECT,
            TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS,
            TunnelMode.SSH_PAYLOAD
        )
    ) {
        val stunnelActive = draft.mode ==
            TunnelMode.SSH_SSL_TLS && draft.useTls &&
            !draft.usePayload && !draft.useEnhanced &&
            !draft.useSlowDns && draft.proxyHost.isBlank() &&
            draft.sshMode == SshMode.STANDARD
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MethodChip(
                "Preset TLS polos (stunnel)",
                stunnelActive,
                Modifier.weight(1f)
            ) {
                if (it) {
                    onDraftChange(
                        draft.copy(
                            mode = TunnelMode.SSH_SSL_TLS,
                            useTls = true,
                            usePayload = false,
                            psiphonUsePayload = false,
                            useEnhanced = false,
                            payloadEnhanced = false,
                            useSlowDns = false,
                            psiphonUseSlowDns = false,
                            proxyHost = "",
                            proxyPort = "",
                            sshMode = SshMode.STANDARD
                        )
                    )
                }
            }
        }
        Caption(
            "Preset stunnel = mode SSH SSL/TLS + TLS/SNI saja. " +
                "Sebelum ketuk, ketahui yang berubah: chip " +
                "Payload/Enhanced/SlowDNS dimatikan, alamat + " +
                "port proxy dikosongkan, SSH Mode jadi Standard, " +
                "mode pindah ke SSH SSL/TLS. Teks payload & SNI " +
                "tetap tersimpan."
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MethodChip("Payload", draft.usePayload, Modifier.weight(1f)) {
            onDraftChange(
                draft.copy(
                    usePayload = it,
                    psiphonUsePayload = it
                )
            )
        }
        MethodChip("Enhanced", draft.useEnhanced, Modifier.weight(1f)) {
            onDraftChange(
                draft.copy(useEnhanced = it, payloadEnhanced = it)
            )
        }
        if (showTlsChip) {
        MethodChip(
            "TLS/SNI",
            // 0.2.39 point 1: terkunci ON di SSH SSL/TLS.
            draft.useTls ||
                draft.mode == TunnelMode.SSH_SSL_TLS,
            Modifier.weight(1f)
        ) {
            // Ketuk di SSH SSL/TLS tidak mematikan TLS:
            // mode itu memang hidup dari TLS.
            if (draft.mode != TunnelMode.SSH_SSL_TLS) {
            onDraftChange(
                draft.copy(
                    useTls = it,
                    psiphonUseTls = it,
                    v2rayTls = if (draft.mode == TunnelMode.V2RAY) {
                        it
                    } else {
                        draft.v2rayTls
                    }
                )
            )
            }
        }
        }
        MethodChip("SlowDNS", draft.useSlowDns, Modifier.weight(1f)) {
            onDraftChange(
                if (it && draft.mode == TunnelMode.V2RAY) {
                    // Tempelan V2Ray wajib WS tanpa
                    // TLS/REALITY/flow (0.2.25) — disetel
                    // terang-terangan di sini, caption di
                    // bawah menyebutnya.
                    draft.copy(
                        useSlowDns = true,
                        psiphonUseSlowDns = true,
                        v2rayTransport =
                            V2RayTransport.WEBSOCKET,
                        v2rayTls = false,
                        useTls = false,
                        psiphonUseTls = false,
                        v2rayReality = false,
                        v2rayFlow = ""
                    )
                } else {
                    draft.copy(
                        useSlowDns = it,
                        psiphonUseSlowDns = it
                    )
                }
            )
        }
    }
    when {
        draft.mode == TunnelMode.SSH_WEBSOCKET ||
            draft.mode == TunnelMode.SSH_PAYLOAD -> Caption(
            "Chip Payload sudah otomatis ON untuk mode ini — " +
                "jangan dimatikan; simpan ditolak bila OFF."
        )
        draft.mode == TunnelMode.SSH_SSL_TLS -> Caption(
            "TLS wajib di mode SSH SSL/TLS. Untuk SSH " +
                "tanpa TLS pakai mode SSH Direct atau " +
                "SSH Payload."
        )
        draft.mode == TunnelMode.SLOW_DNS -> Caption(
            "Chip SlowDNS sudah otomatis ON untuk mode ini — " +
                "jangan dimatikan."
        )
        draft.mode == TunnelMode.V2RAY -> Caption(
            "Sebelum ketuk chip SlowDNS ON, ketahui yang " +
                "dihapus/diubah: transport dipaksa WebSocket, " +
                "TLS/SNI dan REALITY dimatikan, Flow " +
                "dikosongkan (syarat tempelan SlowDNS V2Ray)."
        )
        else -> Unit
    }
    if (draft.mode == TunnelMode.SSH_SSL_TLS) {
        // Antrean 2 pilihan A (0.2.8): keterangan jujur,
        // perilaku engine tidak diubah.
        Caption(
            "Mode ini mencoba otomatis sampai 6x: TLS " +
                "langsung, lalu payload otomatis + Enhanced " +
                "bila handshake belum dapat. Chip Payload/" +
                "Enhanced/TLS di sini tidak mematikan " +
                "percobaan otomatis itu."
        )
    }
    if (draft.usePayload && showPayloadField) {
        EditorField(
            label = "Payload (teks opsional)",
            value = draft.payload,
            onValueChange = { onDraftChange(draft.copy(payload = it)) },
            placeholder = "GET / HTTP/1.1[crlf]Host: [host][crlf]" +
                "User-Agent: [ua][crlf][crlf]",
            singleLine = false,
            minLines = 3,
            helper = "Teks kosong = request bawaan; chip Payload di atas yang wajib ON.",
            fieldKey = "payload"
        )
        Text(
            tr("Token: [host] [port] [sni] [ua] [auth] [crlf] " +
                "[split] [delay] [rotate=a;b] — lengkap di " +
                "drawer > Panduan Token & Proxy."),
            color = LuwakTokens.White,
            fontSize = 12.sp
        )
    }
    if (draft.useEnhanced) {
        Text(
            tr("Enhanced: sesudah payload, banner SSH server " +
                "(SSH-2.0-dropbear/OpenSSH) dibaca & dilepas " +
                "sebelum handshake. Centang bila server macet " +
                "di banner; banner tidak datang dalam 5 dtk " +
                "= lanjut seperti biasa (terlambat 5 dtk). " +
                "Hanya jalur SSH; framing WebSocket aktif = " +
                "banner tidak dilepas terpisah."),
            color = LuwakTokens.White,
            fontSize = 12.sp
        )
    }
    if (draft.useTls ||
        draft.mode == TunnelMode.SSH_SSL_TLS
    ) {
        if (showSniField) {
            EditorField(
                label = "SNI / Bug Host (opsional)",
                value = draft.sni,
                onValueChange = { onDraftChange(draft.copy(sni = it)) },
                placeholder = "kosong = pakai server host",
                helper = "Kosong = otomatis pakai server host.",
                fieldKey = "sni"
            )
        }
        Text(
            tr("Versi SNI / TLS"),
            color = LuwakTokens.Gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        val versions = listOf("", "TLSv1.2", "TLSv1.3")
        Caption("Otomatis disarankan; paksa versi hanya bila server menolak.")
        ChipGrid(
            labels = listOf("Otomatis", "TLS 1.2", "TLS 1.3"),
            selectedIndex = versions.indexOf(draft.sniVersion),
            onSelect = {
                onDraftChange(draft.copy(sniVersion = versions[it]))
            }
        )
        // Versi TLS hanya dipaksa lapisan TLS SSH
        // (termasuk SSH di atas SlowDNS). V2Ray TLS/REALITY
        // negosiasi sendiri di Xray; mode lain tidak
        // membangun TLS dari config (0.1.68).
        if (draft.mode !in setOf(
                TunnelMode.SSH_DIRECT,
                TunnelMode.SSH_WEBSOCKET,
                TunnelMode.SSH_SSL_TLS,
                TunnelMode.SSH_PAYLOAD,
                TunnelMode.SLOW_DNS
            )
        ) {
            Text(
                tr("Versi SNI/TLS di atas tersimpan saja untuk " +
                    "mode ${draft.mode.label} — hanya TLS " +
                    "SSH yang memakainya, diabaikan saat " +
                    "connect."),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }
        Text(
            if (draft.allowInsecure) {
                "Status sertifikat: verifikasi OFF " +
                    "(allowInsecure ON)."
            } else {
                "Status sertifikat: rantai CA sistem " +
                    "diverifikasi; hostname terhadap SNI OFF " +
                    "(SNI sering bug-host)."
            },
            color = if (draft.allowInsecure) {
                LuwakTokens.Danger
            } else {
                LuwakTokens.White
            },
            fontSize = 12.sp
        )
        ToggleRow(
            label = "allowInsecure (tidak aman)",
            checked = draft.allowInsecure,
            onCheckedChange = {
                onDraftChange(draft.copy(allowInsecure = it))
            },
            helper = "Lewati verifikasi sertifikat. Hanya untuk server sertifikat self-signed."
        )
        if (draft.allowInsecure) {
            // Hanya TLS SSH + TLS Xray VMess/VLESS/Trojan
            // non-REALITY yang memakainya (0.1.68).
            val insecureApplies = draft.mode in setOf(
                TunnelMode.SSH_DIRECT,
                TunnelMode.SSH_WEBSOCKET,
                TunnelMode.SSH_SSL_TLS,
                TunnelMode.SSH_PAYLOAD,
                TunnelMode.SLOW_DNS
            ) || (draft.mode == TunnelMode.V2RAY &&
                draft.v2rayProtocol in setOf(
                    V2RayProtocol.VMESS,
                    V2RayProtocol.VLESS,
                    V2RayProtocol.TROJAN
                ) && !draft.v2rayReality)
            Text(
                if (insecureApplies) {
                    "Sertifikat server tidak diverifikasi — " +
                        "koneksi bisa di-MITM. Hanya untuk " +
                        "server self-signed."
                } else {
                    "allowInsecure tersimpan saja untuk " +
                        "mode/protokol ini — tidak dipakai " +
                        "saat connect."
                },
                color = LuwakTokens.Danger,
                fontSize = 12.sp
            )
        }
    }
    if (draft.useSlowDns && showSlowDnsFields) {
        EditorField(
            label = "NS (Nameserver DNSTT)",
            value = draft.dnsttServerName,
            onValueChange = {
                onDraftChange(draft.copy(dnsttServerName = it))
            },
            placeholder = "mis. t.example.com",
            required = true,
            helper = "Domain nameserver DNSTT dari penyedia.",
            fieldKey = "slowDnsNs"
        )
        EditorField(
            label = "Kunci Publik DNSTT (64 hex)",
            value = draft.dnsttPublicKey,
            onValueChange = {
                onDraftChange(draft.copy(dnsttPublicKey = it))
            },
            placeholder = "64 karakter hex dari server DNSTT",
            required = true,
            helper = "Tepat 64 karakter hex (32 byte).",
            fieldKey = "slowDnsKey"
        )
        SlowDnsResolverFields(draft, onDraftChange)
    }
    Text(tr(note), color = LuwakTokens.White, fontSize = 12.sp)
}

@Composable
private fun MethodChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit
) {
    Box(
        modifier = modifier
            .height(LuwakTokens.ChipHeight)
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            // 0.1.82: chip terpilih gradasi merah-cyan +
            // outline emas + teks putih (rata tombol primer).
            .then(
                if (selected) {
                    Modifier.background(LuwakTokens.ConnectGradient)
                } else {
                    Modifier.background(LuwakTokens.InnerCard)
                }
            )
            .border(
                1.dp,
                if (selected) LuwakTokens.Gold else LuwakTokens.CardBorder,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .clickable { onToggle(!selected) }
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            tr(label),
            color = if (selected) {
                LuwakTokens.OnConnectGradient
            } else {
                LuwakTokens.White
            },
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** Jenis + nilai resolver SlowDNS (Otomatis/UDP/DoH/DoT). */
@Composable
private fun SlowDnsResolverFields(
    draft: ConfigDraft,
    onDraftChange: (ConfigDraft) -> Unit
) {
    Text(
        tr("Jenis SlowDNS"),
        color = LuwakTokens.Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
    Caption("Jalur DNS ke nameserver: UDP biasa, DoH lewat HTTPS, DoT lewat TLS.")
    // H1 point 3: chip TCP tidak ditawarkan lagi —
    // client DNSTT terpin tidak punya jalur DNS-over-TCP,
    // memilihnya selalu gagal. Konfig lama tersimpan TCP
    // tetap gagal jujur saat CONNECT (SlowDnsV2Ray),
    // tidak diam-diam berubah jalur; chip di bawah
    // tidak ada yang terpilih untuk nilai lama itu.
    val offeredSlowDnsTypes = SlowDnsType.entries
        .filter { it != SlowDnsType.TCP }
    ChipGrid(
        labels = offeredSlowDnsTypes.map { it.label },
        selectedIndex = offeredSlowDnsTypes
            .indexOf(draft.slowDnsType),
        onSelect = {
            onDraftChange(
                draft.copy(
                    slowDnsType = offeredSlowDnsTypes[it]
                )
            )
        }
    )
    if (draft.slowDnsType == SlowDnsType.TCP) {
        Caption(
            "Konfig lama ini tersimpan resolver TCP — " +
                "client DNSTT belum mendukungnya, " +
                "CONNECT gagal jujur. Pilih UDP/DoH/DoT " +
                "untuk menggantinya."
        )
    }
    // Preset resolver publik siap pakai (0.2.27):
    // ketuk mengisi jenis + alamat, tetap bisa diubah
    // manual di kolom bawah. Preset tidak mengganti
    // nameserver/kunci pasangan penyedia akun.
    Caption(
        "Preset resolver publik siap pakai — ketuk " +
            "untuk mengisi jenis + alamat, tetap bisa " +
            "diubah manual."
    )
    ChipGrid(
        labels = SlowDnsResolverPresets.all.map { it.label },
        selectedIndex = SlowDnsResolverPresets.matchingIndex(
            draft.slowDnsType, draft.slowDnsResolver
        ),
        onSelect = { index ->
            val preset = SlowDnsResolverPresets.all[index]
            onDraftChange(
                draft.copy(
                    slowDnsType = preset.type,
                    slowDnsResolver = preset.resolver
                )
            )
        },
        columns = 4
    )
    EditorField(
        label = when (draft.slowDnsType) {
            SlowDnsType.DOH -> "Resolver DoH (URL https)"
            SlowDnsType.DOT -> "Resolver DoT (host:853)"
            SlowDnsType.UDP -> "Resolver DNS UDP (host:53)"
            SlowDnsType.TCP -> "Resolver DNS TCP (host:53)"
            SlowDnsType.AUTO -> "Resolver (otomatis dari bentuk)"
        },
        value = draft.slowDnsResolver,
        onValueChange = {
            onDraftChange(draft.copy(slowDnsResolver = it))
        },
        placeholder = when (draft.slowDnsType) {
            SlowDnsType.DOH -> "https://dns.example/dns-query"
            SlowDnsType.DOT -> "dns.example:853"
            SlowDnsType.TCP -> "kosong = 8.8.8.8:53 (TCP)"
            SlowDnsType.UDP -> "kosong = 8.8.8.8:53 (UDP)"
            SlowDnsType.AUTO -> "kosong = 8.8.8.8:53 (UDP)"
        },
        required = draft.slowDnsType == SlowDnsType.DOH ||
            draft.slowDnsType == SlowDnsType.DOT,
        helper = when (draft.slowDnsType) {
            SlowDnsType.DOH ->
                "Satu alamat saja, jangan digabung garis miring. Wajib URL https; kosong ditolak saat simpan."
            SlowDnsType.DOT ->
                "Satu alamat saja, jangan digabung garis miring. Wajib host:853 — tanpa :853 ditolak saat simpan."
            SlowDnsType.UDP ->
                "Satu alamat saja, jangan digabung garis miring. Kosong = 8.8.8.8:53."
            SlowDnsType.TCP ->
                "Satu alamat saja, kosong = 8.8.8.8:53 lewat TCP. Tersimpan — client DNSTT terpin belum mendukung TCP, CONNECT gagal jujur."
            SlowDnsType.AUTO ->
                "Satu alamat saja, jangan digabung " +
                    "garis miring. UDP: angka IP mis. " +
                    "1.1.1.1 — DoH: alamat https — " +
                    "DoT: host:853. Kosong = UDP 8.8.8.8:53."
        },
        fieldKey = "slowDnsResolver"
    )
    // H1 point 3: record NULL/TXT eksplisit tidak
    // ditawarkan lagi — client DNSTT terpin tidak punya
    // pilihan record. Otomatis = bawaan client. Konfig
    // lama tersimpan NULL/TXT tetap gagal jujur saat
    // CONNECT, tidak diam-diam berubah.
    if (draft.slowDnsRecord != SlowDnsRecord.AUTO) {
        Caption(
            "Konfig lama ini tersimpan record " +
                draft.slowDnsRecord.label +
                " — client DNSTT belum mendukungnya, " +
                "CONNECT gagal jujur. Ketuk untuk " +
                "memakai record Otomatis."
        )
        ChipGrid(
            labels = listOf(SlowDnsRecord.AUTO.label),
            selectedIndex = -1,
            onSelect = {
                onDraftChange(
                    draft.copy(
                        slowDnsRecord = SlowDnsRecord.AUTO
                    )
                )
            }
        )
    }
}

/** Field khusus mode V2Ray: protokol, kredensial, transport, TLS/REALITY. */
@Composable
private fun V2RayFields(
    draft: ConfigDraft,
    onDraftChange: (ConfigDraft) -> Unit
) {
    // 7 protokol yang didukung engine. HYSTERIA2 tidak
    // ditawarkan untuk config baru (Xray-core tidak
    // mendukungnya); config impor lama berprotokol itu tetap
    // tampil dengan peringatan dan boleh disimpan apa adanya.
    val offered = listOf(
        V2RayProtocol.VMESS, V2RayProtocol.VLESS, V2RayProtocol.TROJAN,
        V2RayProtocol.SHADOWSOCKS, V2RayProtocol.WIREGUARD,
        V2RayProtocol.SOCKS5, V2RayProtocol.HTTP
    )
    SectionLabel("V2Ray — 1. Protokol")
    Caption("Pilih sesuai akun dari penyedia; kolom kredensial di bawah mengikuti pilihan ini.")
    ChipGrid(
        labels = offered.map { it.label },
        selectedIndex = offered.indexOf(draft.v2rayProtocol),
        onSelect = { onDraftChange(draft.copy(v2rayProtocol = offered[it])) }
    )
    if (draft.v2rayProtocol == V2RayProtocol.HYSTERIA2) {
        Text(
            tr("Konfig ini berprotokol Hysteria2 dari impor — engine V2Ray " +
                "(Xray-core) tidak mendukungnya dan akan gagal jujur saat " +
                "connect. Pindah ke mode Hysteria2 di atas untuk engine " +
                "Hysteria2 standalone, pilih protokol lain, atau simpan apa adanya."),
            color = LuwakTokens.Danger,
            fontSize = 13.sp
        )
    }

    SectionLabel("V2Ray — 2. Kredensial")
    when (draft.v2rayProtocol) {
        V2RayProtocol.VMESS -> {
            EditorField(
                label = "UUID",
                value = draft.v2rayUuid,
                onValueChange = { onDraftChange(draft.copy(v2rayUuid = it)) },
                required = true,
                helper = "UUID akun VMess dari penyedia, bentuk 8-4-4-4-12 hex.",
                fieldKey = "uuid"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorField(
                    label = "AlterId",
                    value = draft.v2rayAlterId,
                    onValueChange = { onDraftChange(draft.copy(v2rayAlterId = it)) },
                    keyboardType = KeyboardType.Number,
                    helper = "ID tambahan VMess lama; umumnya 0, isi sesuai akun.",
                    fieldKey = "alterId",
                    modifier = Modifier.weight(1f)
                )
                EditorField(
                    label = "Security (enkripsi VMess)",
                    value = draft.v2raySecurity,
                    onValueChange = { onDraftChange(draft.copy(v2raySecurity = it)) },
                    placeholder = "auto",
                    helper = "Enkripsi VMess; kosong/auto = bawaan, isi persis dari akun bila diberi.",
                    fieldKey = "v2raySecurity",
                    modifier = Modifier.weight(1f)
                )
            }
        }
        V2RayProtocol.VLESS -> {
            EditorField(
                label = "UUID",
                value = draft.v2rayUuid,
                onValueChange = { onDraftChange(draft.copy(v2rayUuid = it)) },
                required = true,
                helper = "UUID akun VLESS dari penyedia, bentuk 8-4-4-4-12 hex.",
                fieldKey = "uuid"
            )
        }
        V2RayProtocol.TROJAN -> {
            PasswordField(
                label = "Kata sandi",
                value = draft.v2rayPassword,
                onValueChange = { onDraftChange(draft.copy(v2rayPassword = it)) },
                required = true,
                helper = "Kata sandi akun Trojan dari penyedia.",
                fieldKey = "v2rayPassword"
            )
        }
        V2RayProtocol.SHADOWSOCKS -> {
            PasswordField(
                label = "Kata sandi",
                value = draft.v2rayPassword,
                onValueChange = { onDraftChange(draft.copy(v2rayPassword = it)) },
                required = true,
                helper = "Kata sandi Shadowsocks dari penyedia.",
                fieldKey = "v2rayPassword"
            )
            EditorField(
                label = "Method (cipher Shadowsocks)",
                value = draft.v2rayMethod,
                onValueChange = { onDraftChange(draft.copy(v2rayMethod = it)) },
                placeholder = "aes-128-gcm",
                required = true,
                helper = "Harus sama persis dengan method server.",
                fieldKey = "ssMethod"
            )
        }
        V2RayProtocol.WIREGUARD -> {
            WireGuardKeyFields(draft = draft, onDraftChange = onDraftChange)
        }
        V2RayProtocol.SOCKS5, V2RayProtocol.HTTP -> {
            EditorField(
                label = "Nama pengguna (opsional)",
                value = draft.sshUsername,
                onValueChange = { onDraftChange(draft.copy(sshUsername = it)) },
                helper = "Bila proxy minta login. Kolom bersama " +
                    "akun SSH/OpenVPN/UDP Custom — mengubahnya " +
                    "mengubah akun itu juga.",
                fieldKey = "username"
            )
            PasswordField(
                label = "Kata sandi (opsional)",
                value = draft.proxyAuthPassword,
                onValueChange = { onDraftChange(draft.copy(proxyAuthPassword = it)) },
                helper = "Pasangan nama pengguna di atas; kolom " +
                    "bersama yang sama.",
                fieldKey = "password"
            )
        }
        V2RayProtocol.HYSTERIA2 -> {
            PasswordField(
                label = "Kata sandi",
                value = draft.v2rayPassword,
                onValueChange = { onDraftChange(draft.copy(v2rayPassword = it)) },
                helper = "Tersimpan; pakai mode Hysteria2 untuk connect.",
                fieldKey = "v2rayPassword"
            )
        }
    }

    // Transport + path/host/service hanya dibangun
    // VMess/VLESS/Trojan (0.1.68).
    val streamProtocol = draft.v2rayProtocol in setOf(
        V2RayProtocol.VMESS,
        V2RayProtocol.VLESS,
        V2RayProtocol.TROJAN
    )
    SectionLabel(
        if (streamProtocol) {
            "V2Ray — 3. Transport"
        } else {
            "V2Ray — 3. Transport (tersimpan saja untuk " +
                "${draft.v2rayProtocol.label})"
        }
    )
    if (!streamProtocol) {
        Text(
            tr("Protokol ${draft.v2rayProtocol.label} tidak " +
                "memakai transport — pilihan di bawah " +
                "tersimpan saja dan diabaikan saat connect."),
            color = LuwakTokens.White,
            fontSize = 12.sp
        )
    }
    Caption("Cara koneksi dibungkus; pilih sesuai akun (umum WebSocket/RAW).")
    ChipGrid(
        labels = V2RayTransport.entries.map { it.label },
        selectedIndex = V2RayTransport.entries.indexOf(draft.v2rayTransport),
        onSelect = {
            onDraftChange(draft.copy(v2rayTransport = V2RayTransport.entries[it]))
        }
    )
    when (draft.v2rayTransport) {
        V2RayTransport.WEBSOCKET, V2RayTransport.HTTP_UPGRADE,
        V2RayTransport.XHTTP -> {
            EditorField(
                label = "Path (opsional)",
                value = draft.v2rayPath,
                onValueChange = { onDraftChange(draft.copy(v2rayPath = it)) },
                placeholder = "/",
                helper = "Path WebSocket/HTTP Upgrade/XHTTP " +
                    "dari penyedia.",
                fieldKey = "v2rayPath"
            )
            EditorField(
                label = "Host Header (opsional)",
                value = draft.v2rayHost,
                onValueChange = { onDraftChange(draft.copy(v2rayHost = it)) },
                placeholder = "kosong = pakai server host",
                helper = "Kosong = otomatis pakai server host.",
                fieldKey = "v2rayHost"
            )
        }
        V2RayTransport.GRPC -> {
            EditorField(
                label = "gRPC Service Name (opsional)",
                value = draft.v2rayServiceName,
                onValueChange = { onDraftChange(draft.copy(v2rayServiceName = it)) },
                helper = "Nama service gRPC dari penyedia.",
                fieldKey = "v2rayServiceName"
            )
        }
        V2RayTransport.RAW, V2RayTransport.MKCP -> Unit
    }
    // Flow di bawah transport (34): hanya VLESS + RAW
    // yang memakainya; di transport lain tersimpan saja.
    if (draft.v2rayProtocol == V2RayProtocol.VLESS &&
        draft.v2rayTransport == V2RayTransport.RAW
    ) {
        EditorField(
            label = "Flow (opsional, RAW saja)",
            value = draft.v2rayFlow,
            onValueChange = { onDraftChange(draft.copy(v2rayFlow = it)) },
            placeholder = "mis. xtls-rprx-vision",
            helper = "Isi hanya bila penyedia memberi; selain itu kosongkan. Butuh TLS/REALITY.",
            fieldKey = "v2rayFlow"
        )
    } else if (draft.v2rayProtocol == V2RayProtocol.VLESS &&
        draft.v2rayFlow.isNotBlank()
    ) {
        Caption(
            "Flow tersimpan tapi tidak dipakai di transport " +
                "${draft.v2rayTransport.label} — hanya RAW " +
                "yang memakainya."
        )
    }

    // Mux hanya dibangun VMess/VLESS tanpa flow
    // (V2RayConfigBuilder.muxApplies) — label jujur
    // tersimpan-saja di luar itu (0.1.81), pola sama
    // TLS/REALITY di bawah.
    val muxApplies = draft.v2rayProtocol in setOf(
        V2RayProtocol.VMESS, V2RayProtocol.VLESS
    ) && draft.v2rayFlow.isBlank()
    ToggleRow(
        label = if (muxApplies) {
            "Mux (VMess/VLESS tanpa flow)"
        } else {
            "Mux (tersimpan saja untuk " +
                "${draft.v2rayProtocol.label}" +
                if (draft.v2rayFlow.isNotBlank()) {
                    " + flow"
                } else {
                    ""
                } + ")"
        },
        checked = draft.v2rayMux,
        onCheckedChange = { onDraftChange(draft.copy(v2rayMux = it)) },
        helper = "Gabung banyak koneksi jadi satu. Probe gagal dengan Mux = coba sekali tanpa Mux; server penolak Mux diingat."
    )
    // Kualifikasi 0.1.67: TLS/REALITY hanya dibangun untuk
    // VMess/VLESS/Trojan; protokol lain tersimpan saja.
    val tlsApplies = streamProtocol
    SectionLabel("V2Ray — 4. TLS / REALITY")
    Caption(
        "TLS V2Ray diatur di sini saja (satu tempat). " +
            "Bila TLS dan REALITY dua-duanya ON, REALITY " +
            "yang menang/dipakai — TLS biasa diabaikan."
    )
    ToggleRow(
        label = if (tlsApplies) {
            "TLS/SNI"
        } else {
            "TLS/SNI (tersimpan saja untuk " +
                "${draft.v2rayProtocol.label})"
        },
        checked = draft.v2rayTls,
        onCheckedChange = {
            onDraftChange(draft.copy(v2rayTls = it, useTls = it))
        },
        helper = "Bungkus koneksi dengan TLS memakai nama SNI di bawah."
    )
    ToggleRow(
        label = if (tlsApplies) {
            "REALITY"
        } else {
            "REALITY (tersimpan saja untuk " +
                "${draft.v2rayProtocol.label})"
        },
        checked = draft.v2rayReality,
        onCheckedChange = { onDraftChange(draft.copy(v2rayReality = it)) },
        helper = "Penyamaran TLS REALITY; butuh public key dari penyedia."
    )
    if (draft.v2rayTls || draft.v2rayReality) {
        EditorField(
            label = if (tlsApplies) {
                "SNI (opsional)"
            } else {
                "SNI (tersimpan saja untuk " +
                    "${draft.v2rayProtocol.label})"
            },
            value = draft.sni,
            onValueChange = { onDraftChange(draft.copy(sni = it)) },
            placeholder = "kosong = pakai server host",
            helper = "Kosong = otomatis pakai server host.",
            fieldKey = "sni"
        )
        // Fingerprint dipakai TLS dan REALITY protokol
        // stream (0.1.68: dulu field ini hanya tampil
        // saat REALITY, padahal nilai impornya juga
        // diam-diam dipakai TLS). ALPN hanya TLS
        // non-REALITY protokol stream; dulu tidak ada
        // field-nya sama sekali padahal impor mengisinya.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorField(
                label = if (tlsApplies) {
                    "Fingerprint (TLS/REALITY)"
                } else {
                    "Fingerprint (tersimpan saja)"
                },
                value = draft.v2rayRealityFingerprint,
                onValueChange = {
                    onDraftChange(draft.copy(v2rayRealityFingerprint = it))
                },
                placeholder = "chrome",
                helper = "Sidik jari browser untuk TLS; umum chrome.",
                fieldKey = "fingerprint",
                modifier = Modifier.weight(1f)
            )
            EditorField(
                label = when {
                    !tlsApplies ->
                        "ALPN (tersimpan saja)"
                    draft.v2rayReality ->
                        "ALPN (tersimpan saja, REALITY)"
                    else -> "ALPN (opsional, TLS)"
                },
                value = draft.v2rayAlpn,
                onValueChange = {
                    onDraftChange(draft.copy(v2rayAlpn = it))
                },
                placeholder = "mis. h2,http/1.1",
                helper = "Protokol TLS yang ditawarkan, dipisah koma; kosong = bawaan.",
                fieldKey = "alpn",
                modifier = Modifier.weight(1f)
            )
        }
    }
    if (draft.v2rayReality) {
        EditorField(
            label = if (tlsApplies) {
                "REALITY Public Key"
            } else {
                "REALITY Public Key (tersimpan saja untuk " +
                    "${draft.v2rayProtocol.label})"
            },
            value = draft.v2rayRealityPublicKey,
            onValueChange = { onDraftChange(draft.copy(v2rayRealityPublicKey = it)) },
            required = tlsApplies,
            helper = "Public key REALITY dari penyedia.",
            fieldKey = "realityPublicKey"
        )
        EditorField(
            label = "Short ID (opsional)",
            value = draft.v2rayRealityShortId,
            onValueChange = { onDraftChange(draft.copy(v2rayRealityShortId = it)) },
            helper = "Short ID REALITY bila penyedia memberi.",
            fieldKey = "realityShortId"
        )
    }

    SectionLabel("V2Ray — 5. JSON Xray Mentah (opsional)")
    // Peringatan SEBELUM kolom (0.1.79): user harus tahu
    // field di atas mati sebelum menempel JSON, bukan
    // sesudahnya.
    Text(
        tr("⚠ PERINGATAN: Raw JSON terisi = field grup 1–4 " +
            "di atas DIABAIKAN saat CONNECT — yang dipakai " +
            "hanya JSON ini. Kosongkan JSON untuk memakai " +
            "field di atas lagi."),
        color = LuwakTokens.Danger,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
    EditorField(
        label = "Raw V2Ray JSON",
        value = draft.rawV2rayJson,
        onValueChange = { onDraftChange(draft.copy(rawV2rayJson = it)) },
        placeholder = "{ \"outbounds\": [ ... ] }",
        singleLine = false,
        minLines = 3,
        helper = "Kosong = pakai field grup 1–4 di atas.",
        fieldKey = "rawV2rayJson"
    )
    Caption("Inbound JSON diganti SOCKS lokal Luwaklieuk; host/port ringkasan dari outbound utama.")
}

@Composable
private fun WireGuardKeyFields(
    draft: ConfigDraft,
    onDraftChange: (ConfigDraft) -> Unit
) {
    PasswordField(
        label = "Private Key",
        value = draft.wireguardPrivateKey,
        onValueChange = { onDraftChange(draft.copy(wireguardPrivateKey = it)) },
        required = true,
        helper = "Base64 32 byte (44 karakter, diakhiri '=').",
        fieldKey = "wgPrivate"
    )
    EditorField(
        label = "Public Key (peer)",
        value = draft.wireguardPublicKey,
        onValueChange = { onDraftChange(draft.copy(wireguardPublicKey = it)) },
        required = true,
        helper = "Public key server/peer, format sama.",
        fieldKey = "wgPublic"
    )
    PasswordField(
        label = "Preshared Key (opsional)",
        value = draft.wireguardPresharedKey,
        onValueChange = { onDraftChange(draft.copy(wireguardPresharedKey = it)) },
        helper = "Hanya bila server memakainya.",
        fieldKey = "wgPreshared"
    )
    EditorField(
        label = "Address lokal (CIDR)",
        value = draft.wireguardAddress,
        onValueChange = { onDraftChange(draft.copy(wireguardAddress = it)) },
        placeholder = "10.0.0.2/32",
        helper = "Alamat tunnel perangkat ini; kosong = 10.0.0.2/32.",
        fieldKey = "wgAddress"
    )
    EditorField(
        label = "Allowed IPs peer",
        value = draft.wireguardAllowedIps,
        onValueChange = { onDraftChange(draft.copy(wireguardAllowedIps = it)) },
        placeholder = "0.0.0.0/0",
        helper = "Rute yang lewat peer ini; kosong = 0.0.0.0/0.",
        fieldKey = "wgAllowedIps"
    )
    EditorField(
        label = "MTU",
        value = draft.wireguardMtu,
        onValueChange = { onDraftChange(draft.copy(wireguardMtu = it)) },
        placeholder = "1420",
        keyboardType = KeyboardType.Number,
        helper = "Angka 576–9000; kosong = 1420.",
        fieldKey = "wgMtu"
    )
}

/** Chip obfs Hysteria2: label tampilan <-> nilai tersimpan. */
private val HYSTERIA_OBFS_LABELS = listOf("Tanpa Obfs", "salamander", "gecko")
private val HYSTERIA_OBFS_VALUES = listOf("", "salamander", "gecko")

/** Chip cipher Shadowsocks umum; daftar penuh di V2RayConfigBuilder. */
private val SS_METHOD_CHIPS = listOf(
    "aes-128-gcm", "aes-256-gcm", "chacha20-poly1305",
    "xchacha20-poly1305", "2022-blake3-aes-128-gcm",
    "2022-blake3-aes-256-gcm"
)

/**
 * Info hasil parse profil .ovpn di editor: remote/proto/CA/
 * auth-user-pass + peringatan jujur (tap, tanpa CA inline,
 * direktif berbahaya, file eksternal). Hanya tampilan —
 * config sebagian tetap boleh disimpan (engine belum ada),
 * tapi user melihat persis apa yang kurang/berbahaya.
 */
@Composable
private fun OpenVpnParseInfo(rawOvpnConfig: String) {
    if (rawOvpnConfig.isBlank()) {
        Text(
            tr("Profil .ovpn belum diisi — impor file .ovpn atau " +
                "paste isinya di atas. Profil wajib: tanpa " +
                "profil konfig ini tidak bisa disimpan."),
            color = LuwakTokens.White,
            fontSize = 12.sp
        )
        return
    }
    val parsed = OpenVpn.parse(rawOvpnConfig)
    // Ringkasan bersama OpenVpn.parseSummary (0.2.40
    // point 8): rangkaian `+ if-else +` lama menelan
    // info CA/auth saat proto bawaan (proto == null).
    Text(
        tr(OpenVpn.parseSummary(parsed)),
        color = LuwakTokens.White,
        fontSize = 12.sp
    )
    Text(
        tr("Host/port di atas disamakan ke remote profil saat disimpan."),
        color = LuwakTokens.White,
        fontSize = 12.sp
    )
    val warnings = mutableListOf<String>()
    if (parsed.isTap) {
        warnings.add(
            "dev tap (layer 2) tidak didukung Android — " +
                "butuh profil dev tun."
        )
    }
    if (!parsed.hasInlineCa) {
        warnings.add(
            if (parsed.hasExternalCa) {
                "CA menunjuk file eksternal yang tidak ikut — " +
                    "butuh CA inline <ca>...</ca>."
            } else {
                "Tidak ada CA inline <ca>...</ca> — server " +
                    "tidak bisa diverifikasi."
            }
        )
    }
    if (parsed.dangerousDirectives.isNotEmpty()) {
        warnings.add(
            "Direktif berbahaya terdeteksi (" +
                parsed.dangerousDirectives.joinToString(", ") +
                ") — tidak dieksekusi; engine membuangnya " +
                "sebelum profil dipakai."
        )
    }
    if (parsed.externalFileRefs.isNotEmpty()) {
        warnings.add(
            "Menunjuk file eksternal (" +
                parsed.externalFileRefs.joinToString(", ") +
                ") yang tidak ikut — butuh versi inline."
        )
    }
    if (parsed.invalidProto.isNotEmpty()) {
        warnings.add(
            "Proto '${parsed.invalidProto}' tidak dikenal — " +
                "OpenVPN hanya udp atau tcp."
        )
    }
    for (warning in warnings) {
        Text(tr(warning), color = LuwakTokens.Danger, fontSize = 12.sp)
    }
}

@Composable
private fun ModeNote(modeLabel: String, text: String? = null) {
    Text(
        tr(
            text ?: (
                "Engine $modeLabel belum aktif — konfig tetap bisa " +
                    "disimpan, tapi CONNECT akan gagal dengan pesan " +
                    "jelas sampai engine-nya jadi."
                )
        ),
        color = LuwakTokens.White,
        fontSize = 13.sp
    )
}

/**
 * Baris lipat "Lanjutan" editor (0.1.28): metode gabungan,
 * remote proxy, dan DNS/Custom IP disembunyikan di baliknya
 * supaya editor inti sederhana. Ketuk membuka/menutup;
 * field di dalamnya tetap tersimpan apa adanya walau tertutup.
 */
@Composable
private fun AdvancedToggleRow(
    open: Boolean,
    subtitle: String = "Di bawah field inti: metode gabungan, proxy, DNS",
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .background(LuwakTokens.InnerCard)
            .goldCornerLines(LuwakTokens.ButtonRadius)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr("Lanjutan"),
                color = LuwakTokens.Gold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                tr(subtitle),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }
        Text(
            if (open) tr("Tutup ▲") else tr("Buka ▼"),
            color = LuwakTokens.Cyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun Caption(text: String) {
    Text(tr(text), color = LuwakTokens.White, fontSize = 11.sp)
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        tr(text),
        color = LuwakTokens.Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** Label chip mode di editor — versi pendek supaya muat utuh
 * 1 baris di grid 3 kolom (nama penuh ada di judul kartu
 * keterangan di bawah chip). Urutan mengikuti TunnelMode. */
private fun TunnelMode.editorChipLabel(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH Direct"
    TunnelMode.SSH_WEBSOCKET -> "SSH WS"
    TunnelMode.SSH_SSL_TLS -> "SSH TLS/SNI"
    TunnelMode.SSH_PAYLOAD -> "SSH Payload"
    TunnelMode.V2RAY -> "V2Ray"
    TunnelMode.UDP_CUSTOM -> "UDP Custom"
    TunnelMode.SLOW_DNS -> "SlowDNS"
    TunnelMode.OPEN_VPN -> "OpenVPN"
    TunnelMode.PSIPHON -> "Psiphon"
    TunnelMode.SHADOWSOCKS -> "Shadowsocks"
    TunnelMode.WIREGUARD -> "WireGuard"
    TunnelMode.HYSTERIA2 -> "Hysteria2"
}

/** Keterangan singkat BERBEDA tiap mode (0.1.40), tampil di
 * bawah chip mode terpilih: cara kerja + field wajibnya.
 * Jujur untuk mode kerangka: engine menyusul, CONNECT
 * gagal — tidak dijanjikan bisa connect. */
private fun TunnelMode.modeDescription(): String = when (this) {
    TunnelMode.SSH_DIRECT ->
        "SSH langsung ke server tanpa payload/TLS. " +
            "Wajib: host, port, nama pengguna, kata sandi."
    TunnelMode.SSH_WEBSOCKET ->
        "SSH lewat WebSocket (upgrade HTTP). Wajib: host, " +
            "port, nama pengguna, kata sandi. Chip Payload sudah " +
            "otomatis ON untuk mode ini — jangan dimatikan. " +
            "Payload kosong = request bawaan."
    TunnelMode.SSH_SSL_TLS ->
        "SSH di dalam TLS; SNI (bug host) yang terlihat " +
            "jaringan. Wajib: host, port, nama pengguna, " +
            "kata sandi. Chip TLS/SNI sudah otomatis ON " +
            "untuk mode ini. SNI kosong = host server."
    TunnelMode.SSH_PAYLOAD ->
        "Payload HTTP dikirim sebelum handshake SSH. " +
            "Wajib: host, port, nama pengguna, kata sandi. Chip " +
            "Payload sudah otomatis ON untuk mode ini — " +
            "jangan dimatikan. Payload kosong = request bawaan."
    TunnelMode.V2RAY ->
        "VMess/VLESS/Trojan/Shadowsocks/WireGuard/SOCKS5/" +
            "HTTP. Wajib: host, port, dan UUID/kata sandi/" +
            "key sesuai protokol di bawah. TLS otomatis ON " +
            "saat pindah ke mode ini — matikan di grup " +
            "TLS/REALITY bila akunmu tanpa TLS."
    TunnelMode.UDP_CUSTOM ->
        "Akun bisa disimpan/diimpor, engine belum tersedia " +
            "— CONNECT gagal jujur. Wajib: host, port, " +
            "nama pengguna, kata sandi."
    TunnelMode.SLOW_DNS ->
        "SSH lewat pertanyaan DNS (DNSTT), untuk jaringan " +
            "yang hanya membuka DNS. Wajib: nameserver " +
            "(NS), kunci publik hex 64, akun SSH. Chip " +
            "SlowDNS sudah otomatis ON untuk mode ini — " +
            "jangan dimatikan."
    TunnelMode.OPEN_VPN ->
        "Profil .ovpn ditempel utuh di bawah. Wajib: isi " +
            "profil; nama pengguna/kata sandi bila profil meminta."
    TunnelMode.PSIPHON ->
        "Fondasi saja, engine belum tersedia — CONNECT " +
            "gagal jujur sampai server sendiri (VPS) siap. " +
            "Isi: region + server entry milik sendiri."
    TunnelMode.SHADOWSOCKS ->
        "Proxy Shadowsocks. Wajib: host, port, kata sandi, " +
            "method sama dengan server. Plugin SIP003 " +
            "tidak didukung."
    TunnelMode.WIREGUARD ->
        "WireGuard langsung ke peer. Wajib: private key, " +
            "public key peer, endpoint host:port."
    TunnelMode.HYSTERIA2 ->
        "Hysteria2 lewat QUIC/UDP, cepat di jaringan " +
            "lossy. Wajib: host, port, auth/kata sandi."
}

/** Kartu keterangan mode terpilih di bawah chip editor
 * (0.1.40): judul "Mode Terpilih: <nama penuh>" + keterangan
 * singkat mode itu. Mode kerangka judulnya merah supaya
 * status engine-menyusul langsung terlihat. */
@Composable
private fun ModeDescriptionCard(mode: TunnelMode) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.CardGradientCyanToPink,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .goldCornerLines()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            tr("Mode Terpilih: ${mode.label}"),
            // Judul kartu emas (0.1.79); status engine
            // kerangka tetap tertulis di keterangan bawah.
            color = LuwakTokens.Gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tr(mode.modeDescription()),
            color = LuwakTokens.White,
            fontSize = 12.sp
        )
    }
}

/** Grid chip 3 kolom (tanpa FlowRow supaya tidak bergantung API eksperimental).
 *
 * Poles chip (temuan screenshot 0.1.13): label mode penuh
 * "SSH + Websocket" dulu membungkus 2 baris dan tinggi chip
 * tidak seragam. Sekarang label TAMPILAN dipersingkat
 * ("SSH Websocket", data/index tidak berubah), font 11sp,
 * maxLines 1 + ellipsis, tinggi seragam ChipHeight, radius
 * ChipRadius. Terpilih = isi cyan + teks GELAP OnCyan
 * (kontras tinggi, gaya mock editor); tidak terpilih =
 * slate InnerCard + teks putih. */
@Composable
private fun ChipGrid(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    columns: Int = 3
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.chunked(columns).forEachIndexed { rowIndex, rowLabels ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowLabels.forEachIndexed { columnIndex, label ->
                    val index = rowIndex * columns + columnIndex
                    val selected = index == selectedIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (columns >= 4) 38.dp else LuwakTokens.ChipHeight)
                            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                            // 0.1.82: chip terpilih gradasi
                            // merah-cyan + outline emas.
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        LuwakTokens.ConnectGradient
                                    )
                                } else {
                                    Modifier.background(
                                        LuwakTokens.InnerCard
                                    )
                                }
                            )
                            .border(
                                1.dp,
                                if (selected) LuwakTokens.Gold
                                else LuwakTokens.CardBorder,
                                RoundedCornerShape(LuwakTokens.ChipRadius)
                            )
                            .clickable { onSelect(index) }
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            // Tampilan saja: "SSH + Websocket"
                            // -> "SSH Websocket" supaya muat
                            // 1 baris; label data tidak berubah.
                            tr(label.replace(" + ", " ")),
                            color = if (selected) {
                                LuwakTokens.OnConnectGradient
                            } else {
                                LuwakTokens.White
                            },
                            fontSize = if (columns >= 4) 9.sp else 10.sp,
                            fontWeight = if (selected) FontWeight.Bold
                            else FontWeight.Normal,
                            // 0.2.17: label chip panjang
                            // (cipher SS) membungkus 2 baris,
                            // ekor pembeda tidak kepotong.
                            maxLines = 2,
                            softWrap = true,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                // Baris terakhir yang tidak penuh: pengisi kosong
                // supaya lebar chip tetap sama dengan baris lain.
                repeat(columns - rowLabels.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    helper: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr(label),
                color = if (enabled) LuwakTokens.White else LuwakTokens.Muted,
                fontSize = 13.sp
            )
            if (helper.isNotBlank()) {
                Text(tr(helper), color = LuwakTokens.White, fontSize = 11.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LuwakTokens.White,
                checkedTrackColor = LuwakTokens.Cyan,
                uncheckedThumbColor = LuwakTokens.Muted,
                uncheckedTrackColor = LuwakTokens.InnerCard,
                uncheckedBorderColor = LuwakTokens.CardBorder
            )
        )
    }
}

/**
 * Keadaan error editor (0.1.79) dibagikan ke semua kolom
 * lewat CompositionLocal: kolom dengan [fieldKey] yang
 * sama dengan error ditandai merah + teks error di bawahnya,
 * dan form men-scroll ke kolom itu (BringIntoViewRequester
 * yang didaftarkan tiap kolom di [requesters]).
 */
private class EditorErrorState(
    val fieldKey: String?,
    val message: String,
    val requesters: MutableMap<String, BringIntoViewRequester>,
    val onEdited: (String) -> Unit
)

private val LocalEditorError =
    compositionLocalOf<EditorErrorState?> { null }

/**
 * Kolom editor (0.1.79): label wajib bertanda " *", teks
 * bantuan kecil ([helper]) di bawah kolom, dan error
 * validasi tampil di kolom yang salah (bukan hanya di
 * bawah form) + bisa di-scroll ke sana dari form.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    required: Boolean = false,
    helper: String = "",
    fieldKey: String? = null
) {
    val errorState = LocalEditorError.current
    val isError = fieldKey != null &&
        errorState?.fieldKey == fieldKey
    val requester = remember { BringIntoViewRequester() }
    if (fieldKey != null) {
        SideEffect { errorState?.requesters?.put(fieldKey, requester) }
    }
    OutlinedTextField(
        textStyle = TextStyle(fontSize = 13.sp),
        value = value,
        onValueChange = { newValue ->
            if (isError && fieldKey != null) {
                errorState?.onEdited?.invoke(fieldKey)
            }
            onValueChange(newValue)
        },
        label = {
            Text(tr(label) + if (required) " *" else "", fontSize = 12.sp)
        },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(tr(placeholder)) }
        } else {
            null
        },
        supportingText = if (isError || helper.isNotBlank()) {
            {
                Column {
                    if (isError) {
                        Text(tr(errorState?.message ?: ""), fontSize = 11.sp)
                    }
                    if (helper.isNotBlank()) {
                        Text(tr(helper), fontSize = 11.sp)
                    }
                }
            }
        } else {
            null
        },
        isError = isError,
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = editorFieldColors(),
        shape = RoundedCornerShape(LuwakTokens.FieldRadius),
        // 0.1.76 A1: garis emas ujung memudar di semua
        // kolom editor (field terpusat ini + PasswordField).
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (fieldKey != null) {
                    Modifier.bringIntoViewRequester(requester)
                } else {
                    Modifier
                }
            )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    helper: String = "",
    fieldKey: String? = null
) {
    var visible by remember { mutableStateOf(false) }
    val errorState = LocalEditorError.current
    val isError = fieldKey != null &&
        errorState?.fieldKey == fieldKey
    val requester = remember { BringIntoViewRequester() }
    if (fieldKey != null) {
        SideEffect { errorState?.requesters?.put(fieldKey, requester) }
    }
    OutlinedTextField(
        textStyle = TextStyle(fontSize = 13.sp),
        value = value,
        onValueChange = { newValue ->
            if (isError && fieldKey != null) {
                errorState?.onEdited?.invoke(fieldKey)
            }
            onValueChange(newValue)
        },
        label = {
            Text(tr(label) + if (required) " *" else "", fontSize = 12.sp)
        },
        supportingText = if (isError || helper.isNotBlank()) {
            {
                Column {
                    if (isError) {
                        Text(tr(errorState?.message ?: ""), fontSize = 11.sp)
                    }
                    if (helper.isNotBlank()) {
                        Text(tr(helper), fontSize = 11.sp)
                    }
                }
            }
        } else {
            null
        },
        isError = isError,
        singleLine = true,
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) {
                        LuwakIcons.VisibilityOff
                    } else {
                        LuwakIcons.Visibility
                    },
                    contentDescription = if (visible) {
                        "${tr("Sembunyikan")} ${tr(label)}"
                    } else {
                        "${tr("Lihat")} ${tr(label)}"
                    },
                    tint = LuwakTokens.Muted
                )
            }
        },
        colors = editorFieldColors(),
        shape = RoundedCornerShape(LuwakTokens.FieldRadius),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (fieldKey != null) {
                    Modifier.bringIntoViewRequester(requester)
                } else {
                    Modifier
                }
            )
    )
}

/**
 * Warna kolom editor (0.1.79): label putih (fokus cyan),
 * isi putih, bantuan putih, error merah muda terang
 * (Danger, kontras >= 4,5:1 di kartu gelap). Emas hanya
 * untuk judul, bukan label kolom.
 */
@Composable
private fun editorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LuwakTokens.White,
    unfocusedTextColor = LuwakTokens.White,
    focusedContainerColor = LuwakTokens.InnerCard,
    unfocusedContainerColor = LuwakTokens.InnerCard,
    cursorColor = LuwakTokens.Cyan,
    focusedBorderColor = LuwakTokens.Cyan,
    unfocusedBorderColor = LuwakTokens.CardBorder,
    errorBorderColor = LuwakTokens.Danger,
    focusedLabelColor = LuwakTokens.Cyan,
    unfocusedLabelColor = LuwakTokens.White,
    errorLabelColor = LuwakTokens.Danger,
    focusedPlaceholderColor = LuwakTokens.Muted,
    unfocusedPlaceholderColor = LuwakTokens.Muted,
    focusedSupportingTextColor = LuwakTokens.White,
    unfocusedSupportingTextColor = LuwakTokens.White,
    errorSupportingTextColor = LuwakTokens.Danger,
    focusedTrailingIconColor = LuwakTokens.Muted,
    unfocusedTrailingIconColor = LuwakTokens.Muted
)
