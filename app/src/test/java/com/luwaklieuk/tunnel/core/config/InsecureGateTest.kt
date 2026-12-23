package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gerbang insecure tunggal 0.1.100 — semua nilai dummy. */
class InsecureGateTest {

    private fun config(
        mode: TunnelMode,
        allowInsecure: Boolean = false,
        useTls: Boolean = false,
        hysteriaInsecure: Boolean = false,
        raw: String = "",
        host: String = "server.example.com",
        sni: String = ""
    ) = LuwakConfig(
        name = "Dummy",
        mode = mode,
        serverHost = host,
        serverPort = 443,
        sni = sni,
        allowInsecure = allowInsecure,
        useTls = useTls,
        hysteriaInsecure = hysteriaInsecure,
        rawV2rayJson = raw,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "dummy.lwk"
    )

    @Test
    fun sshTlsAllowInsecureEfektifDigerbang() {
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS,
                    allowInsecure = true, useTls = true
                )
            ).size
        )
        // Tersimpan-saja (TLS mati) tidak digerbang.
        assertTrue(
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_DIRECT,
                    allowInsecure = true, useTls = false
                )
            ).isEmpty()
        )
    }

    @Test
    fun sshSslTlsChipTlsOffTetapDigerbang() {
        // Antrean 2 A: engine memaksa TLS walau chip
        // OFF, gerbang menilai TLS yang dipakai.
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS,
                    useTls = false,
                    sni = "bug.example.com"
                )
            ).size
        )
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS,
                    allowInsecure = true, useTls = false
                )
            ).size
        )
    }

    @Test
    fun hysteriaInsecureDigerbang() {
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.HYSTERIA2,
                    hysteriaInsecure = true
                )
            ).size
        )
    }

    @Test
    fun rawAllowInsecureDanDirectLuasDigerbang() {
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"tls",
                 "tlsSettings":{"allowInsecure":true}}},
              {"tag":"direct","protocol":"freedom"}],
             "routing":{"rules":[
               {"type":"field","ip":["0.0.0.0/0"],
                "outboundTag":"direct"}]}}
        """.trimIndent()
        assertEquals(
            2,
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).size
        )
    }

    @Test
    fun rawSplitTunnelSempitTidakDigerbang() {
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"reality",
                 "tlsSettings":{"allowInsecure":true}}},
              {"tag":"direct","protocol":"freedom"}],
             "routing":{"rules":[
               {"type":"field","ip":["geoip:private"],
                "outboundTag":"direct"}]}}
        """.trimIndent()
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).isEmpty()
        )
    }

    // Antrean keamanan A: hostname TLS SSH.
    @Test
    fun sshTlsSniBedaHostDigerbangSniSamaHostTidak() {
        // Bug-host: hostname tidak terverifikasi.
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS, useTls = true,
                    sni = "bug.example.com"
                )
            ).size
        )
        // SNI kosong = host domain: wrapTls memverifikasi
        // hostname (HTTPS), tidak perlu dialog.
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.SSH_SSL_TLS, useTls = true)
            ).isEmpty()
        )
        // SNI eksplisit sama dengan host: terverifikasi.
        assertTrue(
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS, useTls = true,
                    sni = "server.example.com"
                )
            ).isEmpty()
        )
        // Host IP + SNI kosong: hostname tak terverifikasi.
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS, useTls = true,
                    host = "203.0.113.7"
                )
            ).size
        )
        // TLS mati: tidak ada yang digerbang.
        assertTrue(
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_DIRECT, useTls = false,
                    sni = "bug.example.com"
                )
            ).isEmpty()
        )
    }

    @Test
    fun rawDirectMatcherSemuDigerbang() {
        // network/inboundTag saja bukan pembatas sungguhan.
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless"},
              {"tag":"direct","protocol":"freedom"}],
             "routing":{"rules":[
               {"type":"field","network":"tcp,udp",
                "inboundTag":["socks-in"],
                "outboundTag":"direct"}]}}
        """.trimIndent()
        assertEquals(
            1,
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).size
        )
    }

    @Test
    fun rawChainingKeFreedomDanSecurityHurufBesarDigerbang() {
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"TLS",
                 "tlsSettings":{"allowInsecure":true},
                 "sockopt":{"dialerProxy":"direct"}}},
              {"tag":"direct","protocol":"freedom"}]}
        """.trimIndent()
        assertEquals(
            2,
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).size
        )
    }

    @Test
    fun v2rayRealityAllowInsecureTidakEfektif() {
        val cfg = config(
            TunnelMode.V2RAY, allowInsecure = true
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = true,
            v2rayReality = true
        )
        assertTrue(InsecureGate.assess(cfg).isEmpty())
    }

    @Test
    fun sidikJariPersetujuanBerubahSaatHostAtauSniDiedit() {
        val base = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "bug.example.net"
        )
        val same = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "bug.example.net"
        )
        val otherSni = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "lain.example.net"
        )
        val otherHost = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            host = "server2.example.com",
            sni = "bug.example.net"
        )
        assertEquals(
            InsecureApprovalStore.fingerprint(base),
            InsecureApprovalStore.fingerprint(same)
        )
        assertTrue(
            InsecureApprovalStore.fingerprint(base) !=
                InsecureApprovalStore.fingerprint(otherSni)
        )
        assertTrue(
            InsecureApprovalStore.fingerprint(base) !=
                InsecureApprovalStore.fingerprint(otherHost)
        )
    }

    @Test
    fun sidikJariBerubahSaatCustomIpAtauSlowDnsDiedit() {
        // 0.2.39 point 4: tiap field tujuan baru
        // mengubah sidik jari persetujuan.
        val base = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "bug.example.net"
        )
        val variants = listOf(
            base.copy(customIp = "203.0.113.7"),
            base.copy(useSlowDns = true),
            base.copy(dnsttServerName = "t.example.com"),
            base.copy(slowDnsResolver = "1.1.1.1"),
            base.copy(slowDnsType = SlowDnsType.DOH),
            base.copy(slowDnsRecord = SlowDnsRecord.NULL),
            base.copy(dnsttPublicKey = "a".repeat(64))
        )
        val basePrint = InsecureApprovalStore.fingerprint(base)
        variants.forEach { variant ->
            assertTrue(
                InsecureApprovalStore.fingerprint(variant) !=
                    basePrint
            )
        }
    }

    @Test
    fun sniTidakValidSamaHostTetapDigerbang() {
        // 0.2.39 point 5: SNI = host tapi bukan
        // hostname valid -> tidak terverifikasi.
        val invalid = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            host = "server_host.example.com",
            sni = "server_host.example.com"
        )
        assertTrue(InsecureGate.assess(invalid).isNotEmpty())
        assertTrue(
            !InsecureGate.isValidSniHostname(
                "server_host.example.com"
            )
        )
        assertTrue(
            !InsecureGate.isValidSniHostname("203.0.113.7")
        )
        assertTrue(
            InsecureGate.isValidSniHostname(
                "server.example.com"
            )
        )
        val valid = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "server.example.com"
        )
        assertTrue(InsecureGate.assess(valid).isEmpty())
    }

    @Test
    fun teksSniPanjangJelasPilihanPengguna() {
        val reasons = InsecureGate.assess(
            config(
                TunnelMode.SSH_SSL_TLS, useTls = true,
                sni = "bug.example.net"
            )
        )
        assertEquals(1, reasons.size)
        assertTrue(reasons[0].contains("pilihan yang umum"))
        assertTrue(reasons[0].contains("tampil sekali"))
    }

    @Test
    fun v2rayTlsLewatUseTlsAllowInsecureDigerbang() {
        // Antrean 3: TLS efektif v2rayTls ATAU useTls;
        // dulu useTls saja lolos gerbang.
        val c = config(
            TunnelMode.V2RAY, allowInsecure = true,
            useTls = true
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = false, v2rayReality = false
        )
        assertTrue(InsecureGate.assess(c).isNotEmpty())
    }

    @Test
    fun v2rayTlsSniBedaHostDigerbangSamaHostTidak() {
        val beda = config(
            TunnelMode.V2RAY, sni = "bug.example.net"
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = true, v2rayReality = false
        )
        assertTrue(InsecureGate.assess(beda).isNotEmpty())
        val sama = config(
            TunnelMode.V2RAY, sni = "server.example.com"
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = true, v2rayReality = false
        )
        assertTrue(InsecureGate.assess(sama).isEmpty())
    }

    @Test
    fun rawCampuranSempitDanLebarTetapDigerbang() {
        val raw = """
            {"outbounds":[
              {"protocol":"vless","tag":"proxy"},
              {"protocol":"freedom","tag":"direct"}],
             "routing":{"rules":[
              {"type":"field","ip":["geoip:private","0.0.0.0/0"],
               "outboundTag":"direct"}]}}
        """.trimIndent()
        val c = config(TunnelMode.V2RAY, raw = raw)
        assertTrue(InsecureGate.assess(c).isNotEmpty())
    }

    // Batch 42 point 4: konfig tanpa enkripsi.
    private fun v2ray(
        protocol: V2RayProtocol,
        v2rayTls: Boolean = false,
        useTls: Boolean = false,
        reality: Boolean = false,
        allowInsecure: Boolean = false,
        method: String = "aes-128-gcm",
        transport: V2RayTransport = V2RayTransport.RAW,
        useSlowDns: Boolean = false,
        sni: String = "server.example.com"
    ) = config(
        TunnelMode.V2RAY, allowInsecure = allowInsecure,
        useTls = useTls, sni = sni
    ).copy(
        v2rayProtocol = protocol,
        v2rayTls = v2rayTls,
        v2rayReality = reality,
        v2rayMethod = method,
        v2rayTransport = transport,
        useSlowDns = useSlowDns
    )

    @Test
    fun trojanTanpaTlsDigerbangTlsRealityTidak() {
        val polos = InsecureGate.assess(
            v2ray(V2RayProtocol.TROJAN)
        )
        assertEquals(1, polos.size)
        assertTrue(polos[0].contains("Trojan ini tanpa TLS"))
        assertTrue(polos[0].contains("tampil sekali"))
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.TROJAN, v2rayTls = true)
            ).isEmpty()
        )
        // useTls saja = TLS efektif builder, tidak polos.
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.TROJAN, useTls = true)
            ).isEmpty()
        )
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.TROJAN, reality = true)
            ).isEmpty()
        )
        // allowInsecure + TLS: alasan sertifikat saja,
        // tidak dobel alasan polos.
        assertEquals(
            1,
            InsecureGate.assess(
                v2ray(
                    V2RayProtocol.TROJAN, v2rayTls = true,
                    allowInsecure = true
                )
            ).size
        )
        // allowInsecure tersimpan tanpa TLS tidak efektif;
        // yang digerbang alasan polosnya saja.
        val storedOnly = InsecureGate.assess(
            v2ray(
                V2RayProtocol.TROJAN,
                allowInsecure = true
            )
        )
        assertEquals(1, storedOnly.size)
        assertTrue(storedOnly[0].contains("tanpa TLS"))
    }

    @Test
    fun vlessSecurityNoneDigerbangTlsRealityTidak() {
        val polos = InsecureGate.assess(
            v2ray(V2RayProtocol.VLESS)
        )
        assertEquals(1, polos.size)
        assertTrue(polos[0].contains("security none"))
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.VLESS, v2rayTls = true)
            ).isEmpty()
        )
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.VLESS, useTls = true)
            ).isEmpty()
        )
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.VLESS, reality = true)
            ).isEmpty()
        )
    }

    @Test
    fun slowDnsTempelanSahTidakDigerbangPolos() {
        // WS tanpa TLS di dalam DNSTT terenkripsi bukan
        // konfig polos (SlowDnsV2Ray mewajibkan bentuk
        // ini). Transport RAW = kombinasi tidak sah,
        // tetap digerbang (validator menolaknya juga).
        listOf(
            V2RayProtocol.TROJAN, V2RayProtocol.VLESS
        ).forEach { protocol ->
            assertTrue(
                InsecureGate.assess(
                    v2ray(
                        protocol,
                        transport =
                            V2RayTransport.WEBSOCKET,
                        useSlowDns = true
                    )
                ).isEmpty()
            )
            assertEquals(
                1,
                InsecureGate.assess(
                    v2ray(
                        protocol,
                        transport = V2RayTransport.RAW,
                        useSlowDns = true
                    )
                ).size
            )
        }
    }

    @Test
    fun shadowsocksPlainLegacyDigerbangAeadTidak() {
        listOf(
            "plain", "none", " Plain ",
            "aes-128-ctr", "aes-192-ctr", "aes-256-ctr",
            "aes-128-cfb", "aes-192-cfb", "aes-256-cfb"
        ).forEach { method ->
            val standalone = config(
                TunnelMode.SHADOWSOCKS
            ).copy(
                v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
                v2rayMethod = method
            )
            assertEquals(
                method, 1,
                InsecureGate.assess(standalone).size
            )
            assertEquals(
                method, 1,
                InsecureGate.assess(
                    v2ray(
                        V2RayProtocol.SHADOWSOCKS,
                        method = method
                    )
                ).size
            )
        }
        listOf(
            "aes-128-gcm", "aes-256-gcm",
            "chacha20-poly1305", "xchacha20-poly1305",
            "2022-blake3-aes-128-gcm",
            "2022-blake3-aes-256-gcm",
            "2022-blake3-chacha20-poly1305"
        ).forEach { method ->
            assertTrue(
                method,
                InsecureGate.assess(
                    config(TunnelMode.SHADOWSOCKS).copy(
                        v2rayProtocol =
                            V2RayProtocol.SHADOWSOCKS,
                        v2rayMethod = method
                    )
                ).isEmpty()
            )
        }
        // Legacy di luar dukungan builder gagal jujur di
        // validate(), bukan dialog polos.
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.SHADOWSOCKS).copy(
                    v2rayProtocol =
                        V2RayProtocol.SHADOWSOCKS,
                    v2rayMethod = "rc4-md5"
                )
            ).isEmpty()
        )
        // Teks legacy jujur: terenkripsi, tanpa
        // autentikasi — bukan "tanpa enkripsi".
        val legacy = InsecureGate.assess(
            config(TunnelMode.SHADOWSOCKS).copy(
                v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
                v2rayMethod = "aes-256-cfb"
            )
        )
        assertTrue(legacy[0].contains("enkripsi legacy"))
        assertTrue(legacy[0].contains("tanpa autentikasi"))
    }

    @Test
    fun socks5HttpPolosSelaluDigerbang() {
        // Flag TLS/REALITY tersimpan saja untuk dua
        // protokol ini (builder tidak membangun
        // streamSettings), jadi tetap polos.
        listOf(
            V2RayProtocol.SOCKS5, V2RayProtocol.HTTP
        ).forEach { protocol ->
            assertEquals(
                1,
                InsecureGate.assess(v2ray(protocol)).size
            )
            assertEquals(
                1,
                InsecureGate.assess(
                    v2ray(
                        protocol, v2rayTls = true,
                        useTls = true, reality = true
                    )
                ).size
            )
        }
    }

    @Test
    fun diLuarCakupanPoint4TidakDigerbang() {
        // Batas cakupan persis batch 42 point 4: VMess
        // tanpa TLS dan outbound raw JSON polos BELUM
        // dicakup gerbang ini.
        assertTrue(
            InsecureGate.assess(
                v2ray(V2RayProtocol.VMESS)
            ).isEmpty()
        )
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"none"}}]}
        """.trimIndent()
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).isEmpty()
        )
        // SSH Direct terenkripsi SSH sendiri.
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.SSH_DIRECT)
            ).isEmpty()
        )
    }

    @Test
    fun sidikJariBerubahSaatMethodAtauTransportDiedit() {
        // Transport base eksplisit RAW: default
        // LuwakConfig.v2rayTransport adalah WEBSOCKET,
        // jadi varian WEBSOCKET di bawah harus beda dari
        // base ini, bukan sama dengan default-nya.
        val base = config(TunnelMode.SHADOWSOCKS).copy(
            v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
            v2rayMethod = "plain",
            v2rayTransport = V2RayTransport.RAW
        )
        val basePrint =
            InsecureApprovalStore.fingerprint(base)
        assertTrue(
            InsecureApprovalStore.fingerprint(
                base.copy(v2rayMethod = "aes-128-gcm")
            ) != basePrint
        )
        assertTrue(
            InsecureApprovalStore.fingerprint(
                base.copy(
                    v2rayTransport =
                        V2RayTransport.WEBSOCKET
                )
            ) != basePrint
        )
        // Beda huruf/spasi method = konfig sama.
        assertEquals(
            basePrint,
            InsecureApprovalStore.fingerprint(
                base.copy(v2rayMethod = " PLAIN ")
            )
        )
    }
}
