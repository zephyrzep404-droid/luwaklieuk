package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.RemovedModeException
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.RemoteProxy
import com.luwaklieuk.tunnel.core.config.ShadowsocksMethod
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pemetaan JSON flat generik lintas app VPN (0.1.19).
 *
 * Satu jalur bersama untuk JSON terbuka yang bukan skema
 * khusus A/B/C/semi-terbaca: alias kunci umum (host/server/
 * address/endpoint, user/username, pass/password,
 * sni/servername, ns/nameserver, pubkey/publickey,
 * customDns1/2, remoteProxy + auth, protocol/mode/methods)
 * dibaca toleran huruf besar/underscore lewat JsonLenient.
 *
 * Routing mode: protokol eksplisit menang; tanpa itu hanya
 * sinyal KUAT yang menebak mode non-SSH (UUID, cipher
 * Shadowsocks dikenal, pasangan key WireGuard, auth+obfs
 * Hysteria2, ns+pubkey DNSTT) dan tebakan selalu disebut
 * di catatan impor. Trojan/SOCKS/HTTP tidak ditebak dari
 * password+SNI karena terlalu mirip SSH SSL/TLS.
 *
 * Mode terhapus: token protokol/mode UDP Custom/Psiphon,
 * akun gabungan ber-range port, dan konfig entry-only
 * Psiphon melempar [RemovedModeException] — batas importer
 * mengubahnya jadi penolakan jelas, TIDAK jatuh ke rute
 * lain jadi SSH. Field lama psiphon_* dan
 * udp_port_range pada konfig mode yang masih
 * didukung diabaikan + dicatat.
 */
internal object FlatJsonMapper {

    private val SS_CIPHERS = setOf(
        "aes-128-gcm", "aes-192-gcm", "aes-256-gcm",
        "chacha20-ietf-poly1305", "xchacha20-ietf-poly1305",
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm",
        "2022-blake3-chacha20-poly1305",
        "aes-128-cfb", "aes-192-cfb", "aes-256-cfb",
        "aes-128-ctr", "aes-192-ctr", "aes-256-ctr",
        "camellia-128-cfb", "camellia-192-cfb", "camellia-256-cfb",
        "rc4-md5", "chacha20", "chacha20-ietf", "salsa20"
    )

    private val TRANSPORT_VALUES = setOf(
        "ws", "websocket", "grpc", "tcp", "raw", "kcp", "mkcp",
        "xhttp", "splithttp", "httpupgrade", "http-upgrade", "h2"
    )

    fun map(
        fileName: String,
        json: JSONObject,
        sourceFormat: ConfigFormat,
        objects: List<JSONObject> = JsonLenient.flatten(json),
        baseNotes: List<String> = emptyList(),
        defaultSshWebsocket: Boolean = false,
        dnsAsDnsttResolver: Boolean = false
    ): LuwakConfig? {
        val notes = baseNotes.toMutableList()
        val combined = JsonLenient.findCombinedAccount(objects)
        val slowSettings = findNestedObject(objects, "slowDnsSettings")
            ?: findNestedObject(objects, "slowdns_settings")
            ?: findNestedObject(objects, "dnsttSettings")
            // xray+slowdns: xray.slowdns {mode, nameserver,
            // publicKey} — object SlowDNS bersarang.
            ?: findNestedObject(objects, "slowdns")
        val slowObjects = if (slowSettings != null) {
            listOf(slowSettings)
        } else {
            emptyList()
        }
        val slowEnabled = slowSettings?.let {
            JsonLenient.firstBoolean(listOf(it), "enabled")
        }
        val slowNs = JsonLenient.firstString(
            slowObjects, "nameserver", "ns", "serverName",
            "dnsttServerName", "dnstt_server_name"
        )
        val slowPub = JsonLenient.firstString(
            slowObjects, "pubKey", "pubkey", "publicKey",
            "public_key", "dnsttPublicKey"
        )
        val slowModeRaw = JsonLenient.firstString(slowObjects, "mode")
        val slowResolverRaw = JsonLenient.firstString(
            slowObjects, "dns", "resolver", "dnsResolver",
            "udpDnsHost", "dnsttUdpDnsHost", "resolverAddr",
            "dohUrl", "doh", "dotAddr", "dot"
        ).ifBlank {
            // xray+slowdns slowdns.mode: "auto" = resolver
            // otomatis; selain itu nilainya alamat resolver
            // (IP/host/URL) apa adanya.
            if (slowModeRaw.isNotBlank() &&
                slowModeRaw.lowercase() !in setOf(
                    "auto", "udp", "doh", "dot", "dns", "plain"
                ) && ('.' in slowModeRaw || "://" in slowModeRaw)
            ) {
                slowModeRaw
            } else {
                ""
            }
        }
        if (slowModeRaw.equals("auto", ignoreCase = true)) {
            notes.add(
                "SlowDNS resolver otomatis (mode auto) — " +
                    "engine memakai resolver default"
            )
        }
        // Setting SlowDNS app asal yang TIDAK punya flag di
        // dnstt-client terpin (hanya -udp/-dot/-doh/-pubkey):
        // dicatat jujur, tidak dikarang jadi perilaku.
        val unsupportedSlow = mutableListOf<String>()
        for (key in listOf(
            "sessions", "kcpWindow", "qnameLimit", "ednsLimit",
            "loginMode", "autoCalibrate"
        )) {
            if (JsonLenient.hasNormalized(slowObjects, key)) {
                unsupportedSlow.add(key)
            }
        }
        if (JsonLenient.hasNormalized(objects, "slowDnsKcpWindow")) {
            unsupportedSlow.add("slowDnsKcpWindow")
        }
        if (unsupportedSlow.isNotEmpty()) {
            notes.add(
                "Setting SlowDNS " +
                    unsupportedSlow.distinct().joinToString(", ") +
                    " tidak didukung dnstt-client terpin " +
                    "(tanpa flag sessions/kcp) — diabaikan, " +
                    "bukan diterapkan diam-diam"
            )
        }
        val slowTypeRaw = JsonLenient.firstString(
            slowObjects, "type", "resolverType", "dnsType", "mode"
        ).ifBlank {
            JsonLenient.firstString(
                objects, "slowDnsType", "slowdns_type",
                "dnsttType", "resolverType"
            )
        }
        if (slowSettings == null &&
            JsonLenient.hasNormalized(objects, "slowDnsSettings")
        ) {
            notes.add(
                "slowDnsSettings ada tapi bentuknya bukan object " +
                    "yang dikenal — isinya belum diparse"
            )
        }

        val username = JsonLenient.firstString(
            objects, "username", "user", "sshUsername",
            "ssh_username", "login", "accountUsername"
        ).ifBlank { combined?.username ?: "" }
        val password = JsonLenient.firstString(
            objects, "password", "pass", "sshPassword",
            "ssh_password"
        ).ifBlank { combined?.password ?: "" }
        val payload = JsonLenient.firstString(
            objects, "customPayload", "payload", "injectPayload",
            "httpPayload"
        )
        val uuid = JsonLenient.firstString(objects, "uuid", "id")
            .takeIf { looksLikeUuid(it) } ?: ""
        val method = JsonLenient.firstString(
            objects, "method", "cipher", "encryptionMethod"
        ).lowercase()
        val hasWgPrivate = JsonLenient.hasNormalized(
            objects, "private_key", "privateKey",
            "wg_private_key", "v2ray_wireguard_private_key"
        )
        val hasWgPeer = JsonLenient.hasNormalized(
            objects, "public_key", "publicKey", "peerPublicKey",
            "allowed_ips", "allowedIPs", "local_address"
        )
        val dnsttNs = JsonLenient.firstString(
            objects, "dnsttNameserver", "dnsttServerName",
            "dnstt_server_name", "slowDnsNs", "slowDnsNameserver",
            "nameserver", "ns",
            // vmess JSON: "slowdns" string = nameserver DNSTT
            // (object slowdns dilewati firstString).
            "slowdns"
        ).ifBlank { slowNs }
        val dnsttPub = JsonLenient.firstString(
            objects, "dnsttPublicKey", "dnstt_public_key",
            "slowDnsPubKey", "slowDnsPublicKey", "slowdnskey",
            "slowDnsKey", "pubKey", "pubkey"
        ).ifBlank { slowPub }

        // Akun gabungan ber-range port adalah akun UDP
        // Custom lama (dulu menang atas mode eksplisit):
        // tolak jelas, jangan impor sebagai SSH.
        if (combined != null && combined.portRange.isNotBlank()) {
            throw RemovedModeException("UDP Custom")
        }
        val explicit = explicitMode(objects, uuid.isNotBlank())
        var protocolHint: V2RayProtocol? = explicit?.second
        val mode: TunnelMode
        when {
            explicit != null -> mode = explicit.first
            slowEnabled != false && slowSettings != null &&
                uuid.isBlank() &&
                (slowNs.isNotBlank() || slowPub.isNotBlank() ||
                    slowResolverRaw.isNotBlank()) -> {
                mode = TunnelMode.SLOW_DNS
                notes.add(
                    "Mode SlowDNS ditebak dari isi slowDnsSettings " +
                        "(nameserver/pubkey/resolver terbaca)"
                )
            }
            dnsttNs.isNotBlank() && dnsttPub.isNotBlank() &&
                payload.isBlank() && uuid.isBlank() -> {
                mode = TunnelMode.SLOW_DNS
                notes.add(
                    "Mode SlowDNS ditebak dari nameserver + " +
                        "public key DNSTT"
                )
            }
            hasWgPrivate && hasWgPeer -> {
                mode = TunnelMode.WIREGUARD
                protocolHint = V2RayProtocol.WIREGUARD
                notes.add(
                    "Mode WireGuard ditebak dari private key + " +
                        "public key/allowed IPs"
                )
            }
            method in SS_CIPHERS && password.isNotBlank() &&
                username.isBlank() && payload.isBlank() -> {
                mode = TunnelMode.SHADOWSOCKS
                protocolHint = V2RayProtocol.SHADOWSOCKS
                notes.add(
                    "Mode Shadowsocks ditebak dari cipher " +
                        "\"$method\" + password"
                )
            }
            JsonLenient.hasNormalized(objects, "auth") &&
                JsonLenient.hasNormalized(
                    objects, "obfs", "obfs-password", "obfsPassword",
                    "pinSHA256", "mport", "server_ports", "ports",
                    "up", "down", "hysteria_auth"
                ) -> {
                mode = TunnelMode.HYSTERIA2
                protocolHint = V2RayProtocol.HYSTERIA2
                notes.add(
                    "Mode Hysteria2 ditebak dari auth + " +
                        "obfs/bandwidth/port hopping"
                )
            }
            uuid.isNotBlank() && username.isBlank() &&
                payload.isBlank() -> {
                mode = TunnelMode.V2RAY
                protocolHint = when {
                    JsonLenient.hasNormalized(
                        objects, "flow", "pbk", "sid",
                        "reality_public_key"
                    ) -> V2RayProtocol.VLESS
                    else -> V2RayProtocol.VMESS
                }
                notes.add(
                    "Mode V2Ray ${protocolHint.name} ditebak " +
                        "dari UUID (tidak ada field protocol)"
                )
            }
            payload.contains("websocket", ignoreCase = true) ||
                payload.contains("upgrade", ignoreCase = true) -> {
                mode = TunnelMode.SSH_WEBSOCKET
            }
            payload.isNotBlank() -> mode = TunnelMode.SSH_PAYLOAD
            JsonLenient.firstString(
                objects, "sniHostname", "sni", "serverName",
                "server_name", "servername"
            ).isNotBlank() -> mode = TunnelMode.SSH_SSL_TLS
            defaultSshWebsocket -> mode = TunnelMode.SSH_WEBSOCKET
            else -> mode = TunnelMode.SSH_DIRECT
        }

        // Host: endpoint/serverAddress bisa "host:port".
        // address CIDR pada WireGuard adalah alamat lokal,
        // bukan server.
        val endpointRaw = JsonLenient.firstString(
            objects, "endpoint", "serverAddress", "server_address"
        )
        val addressRaw = JsonLenient.firstString(
            objects, "address", "add"
        )
        var host = JsonLenient.firstString(
            objects, "sshServer", "ssh_server", "serverHost",
            "server_host", "host", "server", "hostname",
            "host_name", "remoteHost", "remote_host"
        )
        var hostPort = 0
        if (endpointRaw.isNotBlank()) {
            val (h, p) = JsonLenient.splitHostPort(endpointRaw)
            if (host.isBlank()) host = h
            hostPort = p
        }
        if (host.isBlank() && addressRaw.isNotBlank() &&
            '/' !in addressRaw
        ) {
            val (h, p) = JsonLenient.splitHostPort(addressRaw)
            host = h
            if (hostPort == 0) hostPort = p
        }
        if (host.isBlank() && combined != null) host = combined.host
        // Field Psiphon lama: entry kustom adalah alamat
        // sebenarnya konfig Psiphon. Host kosong + entry
        // ada = konfig Psiphon -> tolak jelas. Entry pada
        // konfig mode yang masih didukung diabaikan +
        // dicatat di bawah, tidak disimpan diam-diam.
        val legacyPsiphonEntry = JsonLenient.firstString(
            objects, "psiphonServerEntry", "serverEntry",
            "server_entry", "targetServerEntry",
            "TargetServerEntry", "psiphonServerEntryJson",
            "jsonServerEntry", "serverEntryJson",
            "psiphonRegion", "psiphon_region"
        )
        if (host.contains(':') && host.count { it == ':' } == 1) {
            val (h, p) = JsonLenient.splitHostPort(host)
            if (p != 0) {
                host = h
                if (hostPort == 0) hostPort = p
            }
        }
        if (host.isBlank() && legacyPsiphonEntry.isNotBlank()) {
            throw RemovedModeException("Psiphon")
        }
        if (host.isBlank()) return null
        if (legacyPsiphonEntry.isNotBlank()) {
            notes.add(
                "Field Psiphon lama di konfig ini diabaikan " +
                    "karena mode Psiphon sudah dihapus; konfig " +
                    "mode ${mode.label} tetap diimpor apa adanya"
            )
        }
        // Range port UDP Custom lama pada konfig mode yang
        // masih didukung: diabaikan + dicatat (portRange
        // generik milik port hopping Hysteria2, bukan ini).
        if (JsonLenient.firstString(
                objects, "udpPortRange", "udp_port_range"
            ).isNotBlank()
        ) {
            notes.add(
                "Field range port UDP Custom lama di konfig " +
                    "ini diabaikan karena mode UDP Custom " +
                    "sudah dihapus; konfig mode ${mode.label} " +
                    "tetap diimpor apa adanya"
            )
        }

        val merged = JsonLenient.merge(objects)
        val isV2Mode = mode in setOf(
            TunnelMode.V2RAY, TunnelMode.SHADOWSOCKS,
            TunnelMode.WIREGUARD, TunnelMode.HYSTERIA2
        )
        val v2 = V2RayImportKeys.parse(merged, isV2Mode, protocolHint)
        var port = JsonLenient.firstInt(
            objects, 0, "serverPort", "server_port", "port",
            "sshPort", "ssh_port", "remotePort", "remote_port"
        )
        if (port == 0) port = hostPort
        if (port == 0 && combined != null) port = combined.port
        if (port == 0 && v2 != null && v2.hysteriaPortRange.isNotBlank()) {
            port = v2.hysteriaPortRange.substringBefore('-')
                .toIntOrNull() ?: 0
        }
        if (port !in 1..65535) port = mode.defaultPort

        val sni = JsonLenient.firstString(
            objects, "sniHostname", "sni_hostname", "sni",
            "payloadSni", "serverName", "server_name",
            "servername", "bug"
            // hostHeader SENGAJA bukan SNI (0.1.24): itu WS
            // Host header, dibaca V2RayImportKeys.host.
        )

        // Remote proxy + auth.
        var proxyHost = JsonLenient.firstString(
            objects, "proxyHost", "proxy_host",
            "remoteProxyHost", "encryptedProxyHost"
        )
        var proxyPort = JsonLenient.firstInt(
            objects, 0, "proxyPort", "proxy_port",
            "remoteProxyPort", "encryptedProxyPort"
        )
        var proxyUsername = JsonLenient.firstString(
            objects, "remoteProxyUsername", "remoteProxyUser",
            "proxyUsername", "proxyUser", "proxy_username",
            "proxy_user", "encryptedProxyUsername"
        )
        var proxyPassword = JsonLenient.firstString(
            objects, "remoteProxyPassword", "remoteProxyPass",
            "proxyPassword", "proxyPass", "proxy_password",
            "proxy_pass", "encryptedProxyPassword"
        )
        val proxyRaw = JsonLenient.firstString(
            objects, "remoteProxy", "remote_proxy", "proxy",
            "proxyServer", "proxy_server", "proxyAddress"
        )
        var proxyScheme = RemoteProxy.normalizeScheme(
            JsonLenient.firstString(
                objects, "proxyScheme", "proxy_scheme",
                "remoteProxyScheme"
            )
        )
        if (proxyRaw.isNotBlank()) {
            // Format utuh: skema://user:pass@host:port,
            // IPv6 kurung, port default per skema.
            val endpoint = RemoteProxy.parse(proxyRaw)
            if (endpoint.scheme.isNotBlank()) {
                proxyScheme = endpoint.scheme
            }
            if (!endpoint.isSupported) {
                notes.add(
                    "Remote proxy skema ${endpoint.scheme} tidak " +
                        "didukung (http/https/socks4/socks4a/" +
                        "socks5 yang jalan) — CONNECT akan gagal " +
                        "presisi menyebut skema ini"
                )
            }
            if (proxyHost.isBlank()) proxyHost = endpoint.host
            if (proxyPort == 0) {
                // Proxy tanpa port eksplisit (config HC lama):
                // simpan 0 supaya engine memakai default jujur
                // per skema/jalur TLS (http 80, https/TLS 443,
                // socks 1080) + log saat CONNECT.
                val authority = proxyRaw.substringAfterLast('@')
                val hasExplicitPort = Regex(":\\d{1,5}([/?#]|$)")
                    .containsMatchIn(authority)
                if (hasExplicitPort) {
                    proxyPort = endpoint.port
                } else if (endpoint.host.isNotBlank()) {
                    notes.add(
                        "Proxy tanpa port di konfig — port " +
                            "default dipakai saat CONNECT " +
                            "(80, atau 443 bila jalur TLS; " +
                            "socks 1080), periksa bila proxy " +
                            "memakai port lain"
                    )
                }
            }
            if (proxyUsername.isBlank()) {
                proxyUsername = endpoint.username
            }
            if (proxyPassword.isEmpty()) {
                proxyPassword = endpoint.password
            }
        }

        // DNS 1/2: array dns atau key terpisah; hanya IP literal.
        val dnsArray = dnsArrayValues(objects)
        val dns1Raw = JsonLenient.firstString(
            objects, "customDns1", "custom_dns_1", "dns1",
            "primaryDns", "dnsServer", "dns_server", "dns"
        ).ifBlank { dnsArray.getOrElse(0) { "" } }
        val dns2Raw = JsonLenient.firstString(
            objects, "customDns2", "custom_dns_2", "dns2",
            "secondaryDns", "dnsServer2", "dns_server_2"
        ).ifBlank { dnsArray.getOrElse(1) { "" } }
        var dns1 = JsonLenient.validDns(dns1Raw)
        val dns2 = JsonLenient.validDns(dns2Raw)
        if (dns1Raw.isNotBlank() && dns1.isBlank()) {
            notes.add(
                "DNS \"$dns1Raw\" bukan IP literal — tidak " +
                    "dipasang (addDnsServer menolak hostname)"
            )
        }
        if (dns2Raw.isNotBlank() && dns2.isBlank()) {
            notes.add(
                "DNS kedua \"$dns2Raw\" bukan IP literal — " +
                    "tidak dipasang"
            )
        }
        if (dns1.isBlank() && dns2.isNotBlank()) {
            dns1 = dns2
        }
        val dnsServer2 = if (dns2.isNotBlank() && dns2 != dns1) {
            dns2
        } else {
            ""
        }

        // Resolver DNSTT: field eksplisit, slowDnsSettings,
        // atau dns host:port.
        val resolverRawInput = JsonLenient.firstString(
            objects, "dnsttDnsResolverAddr", "dnsttResolver",
            "dnsttUdpDnsHost", "udpDnsHost", "udp_dns_host",
            "slowDnsDns", "slowdnsDns", "dnsResolver", "resolver"
        ).ifBlank { slowResolverRaw }
        // slowDnsDns "auto://" / "auto" = resolver otomatis:
        // kosongkan supaya engine memakai default-nya.
        val resolverRaw = if (
            resolverRawInput.trim().lowercase() in
            setOf("auto", "auto://", "auto:///")
        ) {
            notes.add(
                "SlowDNS resolver otomatis (auto://) — " +
                    "engine memakai resolver default"
            )
            ""
        } else {
            resolverRawInput
        }
        val (resolverHost, resolverPortFromRaw) =
            JsonLenient.splitHostPort(resolverRaw)
        var resolverPort = JsonLenient.firstInt(
            objects, 0, "dnsttUdpDnsPort", "udpDnsPort",
            "udp_dns_port", "dnsttDnsPort", "resolverPort"
        )
        if (resolverPort == 0) {
            resolverPort = JsonLenient.firstInt(
                slowObjects, 0, "dnsPort", "resolverPort",
                "udpDnsPort", "port"
            )
        }
        if (resolverPort == 0) resolverPort = resolverPortFromRaw
        val effectiveResolverHost = if (
            resolverHost.isBlank() && dnsAsDnsttResolver &&
            mode == TunnelMode.SLOW_DNS
        ) {
            JsonLenient.splitHostPort(dns1Raw).first
        } else {
            resolverHost
        }
        val effectiveResolverPort = if (
            resolverPort == 0 && dnsAsDnsttResolver &&
            mode == TunnelMode.SLOW_DNS
        ) {
            JsonLenient.splitHostPort(dns1Raw).second
        } else {
            resolverPort
        }

        val expiryRaw = JsonLenient.firstLong(
            objects, "configExpiryTimestamp", "expiryTime",
            "expirationTime", "expiredAt", "expiryTimestamp",
            "configExpiredAt", "validUntil", "expiresAt", "expires_at"
        )
        val expiredInDays = JsonLenient.expiryDaysFromEpoch(expiryRaw)
            ?: JsonLenient.firstInt(
                objects, -1, "expiredInDays", "expiryDays"
            ).takeIf { it >= 0 }
        if (expiredInDays == 0 && expiryRaw != 0L) {
            notes.add(
                "Konfig sudah kedaluwarsa menurut pembuatnya " +
                    "— tetap diimpor, server mungkin menolak"
            )
        }

        val name = JsonLenient.firstString(
            objects, "name", "configName", "config_name",
            "accountName", "label", "remark", "ps", "title"
        ).ifBlank { fileName.substringBeforeLast('.') }

        if (v2 != null && v2.ssPlugin.isNotBlank()) {
            notes.add(
                "Plugin Shadowsocks \"${v2.ssPlugin}\" tersimpan; " +
                    "engine belum mendukung SIP003 dan CONNECT " +
                    "akan gagal menyebut plugin ini"
            )
        }

        when (mode) {
            TunnelMode.OPEN_VPN -> notes.add(
                "Mode OpenVPN tersimpan; engine native jalan " +
                    "sejak 0.1.20 tapi butuh profil .ovpn utuh " +
                    "— lengkapi profil di editor bila CONNECT " +
                    "menolak profil kosong"
            )
            TunnelMode.SLOW_DNS -> notes.add(
                "SlowDNS: engine nyata SSH over DNSTT; resolver " +
                    "kosong memakai default 8.8.8.8:53"
            )
            TunnelMode.HYSTERIA2 -> {
                if ((v2?.hysteriaAuth ?: "").isBlank()) {
                    notes.add(
                        "Konfig Hysteria2 terbaca tapi auth/" +
                            "password kosong — lengkapi manual"
                    )
                }
                if ((v2?.hysteriaObfsType ?: "").isNotBlank() &&
                    (v2?.hysteriaObfsPassword ?: "").isBlank()
                ) {
                    notes.add(
                        "Obfs ${v2?.hysteriaObfsType} tanpa " +
                            "obfs-password — lengkapi manual"
                    )
                }
            }
            else -> Unit
        }

        // host server yang tersalin jadi WS Host header /
        // alamat WireGuard oleh alias generik dibersihkan
        // bila tidak ada key eksplisitnya.
        val explicitWsHost = JsonLenient.hasNormalized(
            objects, "v2ray_host", "wsHeaderHost", "ws_host",
            "hostHeader", "host_header"
        )
        val v2Host = if (!explicitWsHost && v2?.host == host) {
            ""
        } else {
            v2?.host ?: ""
        }
        val wgAddress = when {
            v2 == null -> ""
            '/' in v2.wireguardAddress -> v2.wireguardAddress
            v2.wireguardAddress == host -> ""
            else -> v2.wireguardAddress
        }

        // Metode gabungan 0.1.23: methods[] skema A +
        // boolean eksplisit + slowDnsSettings dipetakan.
        // Tanpa sinyal metode, default turunan mode dipakai
        // (dihitung sama seperti default LuwakConfig).
        val methodTokens = methodTokens(objects)
        fun methodFlag(vararg names: String): Boolean? {
            if (methodTokens.isEmpty()) return null
            return methodTokens.any { token ->
                names.any { token.contains(it) }
            }
        }
        val usePayload = JsonLenient.firstBoolean(
            objects, "usePayload", "use_payload",
            "psiphonUsePayload"
        ) ?: methodFlag("payload", "inject")
            ?: (mode == TunnelMode.SSH_PAYLOAD ||
                mode == TunnelMode.SSH_WEBSOCKET)
        val useEnhanced = JsonLenient.firstBoolean(
            objects, "useEnhanced", "use_enhanced",
            "payloadEnhanced", "enhanced"
        ) ?: methodFlag("enhanced") ?: false
        val useTls = JsonLenient.firstBoolean(
            objects, "useTls", "use_tls", "psiphonUseTls"
        ) ?: methodFlag("tls", "ssl")
            ?: (mode == TunnelMode.SSH_SSL_TLS ||
                (mode == TunnelMode.V2RAY && (v2?.tls ?: true)))
        val useSlowDns = JsonLenient.firstBoolean(
            objects, "useSlowDns", "use_slowdns", "useSlowDNS",
            "psiphonUseSlowDns", "slowdnsEnabled", "slowDnsEnabled"
        ) ?: methodFlag("slowdns", "dnstt")
            ?: (mode == TunnelMode.SLOW_DNS ||
                (slowEnabled == true && slowSettings != null) ||
                (dnsttNs.isNotBlank() && dnsttPub.isNotBlank()))
        val sshMode = if (
            JsonLenient.firstString(
                objects, "sshMode", "ssh_mode", "sshTransportMode"
            ).trim().equals("HCR", ignoreCase = true)
        ) {
            SshMode.HCR
        } else {
            SshMode.STANDARD
        }
        val slowDnsType = when (
            slowTypeRaw.lowercase().filter { it.isLetterOrDigit() }
        ) {
            "doh", "dnsoverhttps", "https" -> SlowDnsType.DOH
            "dot", "dnsovertls", "tls" -> SlowDnsType.DOT
            "udp", "dns", "plain" -> SlowDnsType.UDP
            else -> SlowDnsType.AUTO
        }
        // Resolver bentuk utuh (URL DoH tidak boleh dipotong
        // splitHostPort): field baru slowDnsResolver, else
        // resolverRaw apa adanya, else host:port lama.
        val slowDnsResolver = JsonLenient.firstString(
            objects, "slowDnsResolver", "slowdns_resolver"
        ).ifBlank { resolverRaw }
            .ifBlank {
                if (effectiveResolverHost.isNotBlank() &&
                    effectiveResolverPort in 1..65535
                ) {
                    "$effectiveResolverHost:$effectiveResolverPort"
                } else {
                    effectiveResolverHost
                }
            }
        if (methodTokens.isNotEmpty()) {
            notes.add(
                "Metode gabungan terbaca: " +
                    listOfNotNull(
                        if (usePayload) "Payload" else null,
                        if (useEnhanced) "Enhanced (banner SSH " +
                            "dilepas sebelum handshake)" else null,
                        if (useTls) "TLS" else null,
                        if (useSlowDns) "SlowDNS" else null
                    ).joinToString("+").ifBlank { "Standar" }
            )
        }

        return LuwakConfig(
            name = name,
            mode = mode,
            serverHost = host,
            serverPort = port,
            sshUsername = username,
            sshPassword = password,
            payload = payload,
            sni = sni,
            proxyHost = proxyHost,
            proxyPort = proxyPort,
            customIp = JsonLenient.firstString(
                objects, "customIp", "custom_ip", "customIP"
            ),
            dnsServer = dns1.ifBlank { "1.1.1.1" },
            expiredInDays = expiredInDays,
            v2rayProtocol = v2?.protocol
                ?: protocolHint ?: V2RayProtocol.VMESS,
            v2rayTransport = v2?.transport ?: V2RayTransport.WEBSOCKET,
            v2rayTls = v2?.tls ?: true,
            v2rayReality = v2?.reality ?: false,
            v2rayUuid = v2?.uuid?.ifBlank { uuid } ?: uuid,
            v2rayAlterId = v2?.alterId ?: 0,
            v2raySecurity = v2?.security ?: "auto",
            v2rayFlow = v2?.flow ?: "",
            v2rayPassword = v2?.password?.ifBlank { password }
                ?: password,
            v2rayMethod = ShadowsocksMethod.normalize(
                v2?.method ?: method.ifBlank { "aes-128-gcm" }
            ),
            v2rayPath = v2?.path ?: "",
            v2rayHost = v2Host,
            v2rayServiceName = v2?.serviceName ?: "",
            v2rayRealityPublicKey = v2?.realityPublicKey ?: "",
            v2rayRealityShortId = v2?.realityShortId ?: "",
            v2rayRealityFingerprint = v2?.realityFingerprint
                ?: "chrome",
            v2rayWireguardPrivateKey = v2?.wireguardPrivateKey ?: "",
            v2rayWireguardPublicKey = v2?.wireguardPublicKey ?: "",
            v2rayWireguardPresharedKey =
                v2?.wireguardPresharedKey ?: "",
            sourceFormat = sourceFormat,
            sourceFileName = fileName,
            dnsttServerName = dnsttNs,
            dnsttPublicKey = dnsttPub,
            dnsttUdpDnsHost = effectiveResolverHost,
            dnsttUdpDnsPort = effectiveResolverPort,
            configMessage = JsonLenient.firstString(
                objects, "configMessage", "message"
            ),
            configConnectedMessage = JsonLenient.firstString(
                objects, "configConnectedMessage", "connectedMessage"
            ),
            udpGwPort = JsonLenient.firstInt(
                objects, 0, "udpgwPort", "udpGwPort", "udpgw_port"
            ),
            udpGwHost = JsonLenient.firstString(
                objects, "udpgwHost", "udpGwHost", "udpgw_host"
            ),
            localHttpPort = JsonLenient.firstInt(
                objects, 0, "httpPort", "localHttpPort"
            ),
            socksPort = JsonLenient.firstInt(
                objects, 1080, "socksPort", "socks5Port",
                "localPort", "socks_port"
            ).takeIf { it in 1..65535 } ?: 1080,
            importNote = notes.distinct().joinToString(". "),
            ssPlugin = v2?.ssPlugin ?: "",
            wireguardAddress = wgAddress,
            wireguardAllowedIps = v2?.wireguardAllowedIps ?: "",
            wireguardMtu = v2?.wireguardMtu ?: 0,
            v2rayMux = v2?.mux ?: false,
            hysteriaAuth = v2?.hysteriaAuth ?: "",
            hysteriaObfsType = v2?.hysteriaObfsType ?: "",
            hysteriaObfsPassword = v2?.hysteriaObfsPassword ?: "",
            hysteriaInsecure = v2?.hysteriaInsecure ?: false,
            hysteriaUpMbps = v2?.hysteriaUpMbps ?: 0,
            hysteriaDownMbps = v2?.hysteriaDownMbps ?: 0,
            hysteriaPortRange = v2?.hysteriaPortRange ?: "",
            hysteriaPinSha256 = v2?.hysteriaPinSha256 ?: "",
            dnsServer2 = dnsServer2,
            proxyUsername = proxyUsername,
            proxyPassword = proxyPassword,
            usePayload = usePayload,
            useEnhanced = useEnhanced,
            payloadEnhanced = useEnhanced,
            useTls = useTls,
            useSlowDns = useSlowDns,
            sshMode = sshMode,
            sniVersion = normalizeTlsVersion(
                JsonLenient.firstString(
                    objects, "sniVersion", "sni_version",
                    "payloadSniVersion", "tlsVersion", "tls_version"
                )
            ),
            allowInsecure = JsonLenient.firstBoolean(
                objects, "allowInsecure", "allow_insecure",
                "payloadSslBypass", "ignoreCertErrors",
                "ignore_cert_errors"
            ) ?: (v2?.allowInsecure ?: false),
            v2rayAlpn = v2?.alpn ?: JsonLenient.firstString(
                objects, "alpn"
            ),
            slowDnsType = slowDnsType,
            slowDnsResolver = slowDnsResolver,
            slowDnsMtu = JsonLenient.firstInt(
                objects, 0, "slowDnsMtu", "slowdns_mtu",
                "slowdnsMtu"
            ),
            proxyScheme = proxyScheme
        )
    }

    /** Token methods[] skema A, ternormalisasi alfanumerik. */
    private fun methodTokens(objects: List<JSONObject>): List<String> {
        val tokens = mutableListOf<String>()
        for (obj in objects) {
            // methods[] (skema A lama) dan selectedMethods[]
            // (HC app_version) sama-sama metode gabungan.
            val raw = JsonLenient.optNormalized(obj, "methods")
                ?: JsonLenient.optNormalized(obj, "selectedMethods")
                ?: continue
            when (raw) {
                is JSONArray -> for (i in 0 until raw.length()) {
                    raw.optString(i).takeIf { it.isNotBlank() }
                        ?.let { tokens.add(it) }
                }
                is String -> tokens.addAll(
                    raw.split(',', '+', ' ', ';')
                        .filter { it.isNotBlank() }
                )
            }
        }
        return tokens.map {
            it.lowercase().filter { c -> c.isLetterOrDigit() }
        }
    }

    private fun explicitMode(
        objects: List<JSONObject>,
        hasUuid: Boolean
    ): Pair<TunnelMode, V2RayProtocol?>? {
        val tokens = mutableListOf<String>()
        // Protokol/mode eksplisit menang; methods[] adalah
        // METODE gabungan (Payload/TLS/SlowDNS), bukan mode —
        // hanya dipakai menebak mode bila tidak ada protokol
        // sama sekali (mis. methods ["SlowDns"] sendirian).
        for (key in listOf(
            "protocol", "mode", "tunnelMode", "tunnel_mode",
            "sshTransport", "methodType"
        )) {
            val value = JsonLenient.firstString(objects, key)
            if (value.isNotBlank()) tokens.add(value)
        }
        val type = JsonLenient.firstString(objects, "type")
        if (type.isNotBlank() &&
            !(hasUuid && type.lowercase() in TRANSPORT_VALUES)
        ) {
            tokens.add(type)
        }
        // Urutan token dipertahankan persis perilaku lama:
        // token pertama yang dikenal menang; token mode
        // terhapus yang menang urutan = penolakan jelas.
        for (token in tokens) {
            TunnelMode.removedLabel(token)?.let { label ->
                throw RemovedModeException(label)
            }
            modeForToken(token)?.let { return it }
        }
        for (token in methodTokens(objects)) {
            TunnelMode.removedLabel(token)?.let { label ->
                throw RemovedModeException(label)
            }
            modeForToken(token)?.let { return it }
        }
        return null
    }

    private fun modeForToken(
        raw: String
    ): Pair<TunnelMode, V2RayProtocol?>? {
        val token = raw.lowercase()
            .filter { it.isLetterOrDigit() }
        return when {
            token.isEmpty() -> null
            "hysteria" in token || token == "hy2" ->
                TunnelMode.HYSTERIA2 to V2RayProtocol.HYSTERIA2
            "vmess" in token ->
                TunnelMode.V2RAY to V2RayProtocol.VMESS
            "vless" in token ->
                TunnelMode.V2RAY to V2RayProtocol.VLESS
            "trojan" in token ->
                TunnelMode.V2RAY to V2RayProtocol.TROJAN
            "shadowsocks" in token || token == "ss" ->
                TunnelMode.SHADOWSOCKS to V2RayProtocol.SHADOWSOCKS
            "wireguard" in token || token == "wg" ->
                TunnelMode.WIREGUARD to V2RayProtocol.WIREGUARD
            "socks" in token ->
                TunnelMode.V2RAY to V2RayProtocol.SOCKS5
            token == "http" ->
                TunnelMode.V2RAY to V2RayProtocol.HTTP
            "v2ray" in token || "xray" in token ->
                TunnelMode.V2RAY to null
            "openvpn" in token || token == "ovpn" ->
                TunnelMode.OPEN_VPN to null
            // Token psiphon/udpcustom/udp tidak sampai sini:
            // explicitMode menolaknya sebagai mode terhapus.
            "slowdns" in token || "dnstt" in token ->
                TunnelMode.SLOW_DNS to null
            "websocket" in token || token == "ws" ->
                TunnelMode.SSH_WEBSOCKET to null
            "ssl" in token || "tls" in token || "sni" in token ->
                TunnelMode.SSH_SSL_TLS to null
            "payload" in token || "inject" in token ->
                TunnelMode.SSH_PAYLOAD to null
            "direct" in token || token == "ssh" ->
                TunnelMode.SSH_DIRECT to null
            else -> null
        }
    }

    private fun findNestedObject(
        objects: List<JSONObject>,
        key: String
    ): JSONObject? {
        for (obj in objects) {
            val value = JsonLenient.optNormalized(obj, key)
            if (value is JSONObject) return value
        }
        return null
    }

    private fun dnsArrayValues(
        objects: List<JSONObject>
    ): List<String> {
        for (obj in objects) {
            for (key in listOf("dns", "dnsServers", "dns_servers")) {
                val raw = JsonLenient.optNormalized(obj, key)
                if (raw is JSONArray) {
                    return (0 until raw.length())
                        .map { raw.optString(it).trim() }
                        .filter { it.isNotEmpty() }
                }
            }
        }
        return emptyList()
    }

    /** "1.2"/"tls1.3"/"TLSv1.2" -> "TLSv1.2"; lain apa adanya. */
    fun normalizeTlsVersion(raw: String): String {
        val text = raw.trim()
        return when (text.lowercase().filter { it.isLetterOrDigit() }) {
            "12", "tls12", "tlsv12" -> "TLSv1.2"
            "13", "tls13", "tlsv13" -> "TLSv1.3"
            "11", "tls11", "tlsv11" -> "TLSv1.1"
            "10", "tls10", "tlsv10" -> "TLSv1"
            else -> text
        }
    }

    private fun looksLikeUuid(value: String): Boolean {
        val text = value.trim()
        if (text.length < 32) return false
        return text.all {
            it.isDigit() || it in 'a'..'f' || it in 'A'..'F' ||
                it == '-'
        }
    }
}
