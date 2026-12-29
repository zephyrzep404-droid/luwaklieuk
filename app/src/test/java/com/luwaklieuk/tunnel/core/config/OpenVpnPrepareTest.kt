package com.luwaklieuk.tunnel.core.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Persiapan runtime profil OpenVPN — dummy saja.
 * Bukti HP 2026-12-28: profil #auth-user-pass terkomentar
 * membuat core autologin (kredensial editor diabaikan).
 * verify-x509-name TIDAK ditebak dari remote (v0.3.4):
 * CN sertifikat server sering beda dari host remote, dan
 * error mbedTLS expected-hostname diperbaiki di build
 * native, bukan direktif profil.
 */
class OpenVpnPrepareTest {

    private val caBlock = "<ca>\nDUMMYCA\n</ca>\n"

    @Test
    fun authTerkomentarDitambahRuntimeVerifyTidakDitebak() {
        val prepared = OpenVpn.prepareForEngine(
            "client\ndev tun\nproto udp\n" +
                "remote server.example.com 1195\n" +
                "#auth-user-pass\n" + caBlock,
            hasEditorCredentials = true
        )
        assertTrue(prepared.addedAuthUserPass)
        assertTrue(
            prepared.text.contains("\nauth-user-pass\n")
        )
        assertFalse(
            prepared.text.contains("verify-x509-name")
        )
    }

    @Test
    fun profilLengkapTidakDitambahApaApa() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote server.example.com 1194\n" +
                "auth-user-pass\n" +
                "verify-x509-name server.example.com name\n" +
                caBlock,
            hasEditorCredentials = true
        )
        assertFalse(prepared.addedAuthUserPass)
        // Cek nama dari profil diteruskan apa adanya.
        assertTrue(
            prepared.text.contains(
                "verify-x509-name server.example.com name"
            )
        )
    }

    @Test
    fun tanpaKredensialEditorAuthTidakDitambah() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote server.example.com 1194\n" +
                caBlock,
            hasEditorCredentials = false
        )
        assertFalse(prepared.addedAuthUserPass)
        assertFalse(
            prepared.text.contains("auth-user-pass")
        )
        assertFalse(
            prepared.text.contains("verify-x509-name")
        )
    }

    @Test
    fun remoteIpLiteralTidakDitambahApaApa() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote 203.0.113.10 1194\n" +
                "auth-user-pass\n" + caBlock,
            hasEditorCredentials = true
        )
        assertFalse(prepared.addedAuthUserPass)
        assertFalse(
            prepared.text.contains("verify-x509-name")
        )
    }

    @Test
    fun tlsRemoteProfilDiteruskanApaAdanya() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote server.example.com 1194\n" +
                "auth-user-pass\n" +
                "tls-remote server.example.com\n" + caBlock,
            hasEditorCredentials = true
        )
        assertFalse(prepared.addedAuthUserPass)
        assertTrue(
            prepared.text.contains(
                "tls-remote server.example.com"
            )
        )
        assertFalse(
            prepared.text.contains("verify-x509-name")
        )
    }

    @Test
    fun cipherCbcSoftEtherDiteruskanApaAdanyaVerbDibatasi() {
        val prepared = OpenVpn.prepareForEngine(
            "client\ndev tun\nproto tcp\n" +
                "remote server.example.com 443\n" +
                "cipher AES-128-CBC\n" +
                "data-ciphers AES-128-CBC\n" +
                "auth SHA1\nverb 3\n#auth-user-pass\n" +
                caBlock,
            hasEditorCredentials = true
        )
        assertTrue(prepared.cappedVerbosity)
        // v0.3.7: negosiasi ulang CBC dicabut (CHACHA
        // juga DECRYPT_ERROR di HP), cipher apa adanya.
        assertTrue(
            prepared.text.contains("cipher AES-128-CBC")
        )
        assertFalse(
            prepared.text.contains("CHACHA20-POLY1305")
        )
        assertFalse(prepared.text.contains("verb 3"))
        assertTrue(prepared.text.contains("\nverb 4\n"))
        assertTrue(prepared.addedAuthUserPass)
    }

    @Test
    fun cipherAeadProfilTidakDisentuh() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote server.example.com 1194\n" +
                "cipher AES-256-GCM\nauth-user-pass\n" +
                "verb 1\n" + caBlock,
            hasEditorCredentials = true
        )
        // v0.3.21 verb runtime selalu 4 (diagnostik data
        // channel), verb profil diganti apa pun nilainya.
        assertTrue(prepared.cappedVerbosity)
        assertTrue(prepared.text.contains("\nverb 4\n"))
        assertFalse(prepared.text.contains("verb 1"))
        assertTrue(prepared.text.contains("cipher AES-256-GCM"))
    }

    @Test
    fun profilTanpaKompresiTidakMemintaCompression() {
        val parsed = OpenVpn.parse(
            "client\ndev tun\nproto udp\n" +
                "remote server.example.com 1195\n" +
                "cipher AES-128-CBC\nauth SHA1\n" + caBlock
        )
        assertFalse(parsed.usesCompression)
        assertFalse(parsed.usesCompLzo)
    }

    @Test
    fun compLzoNoBukanKompresiAktif() {
        val parsed = OpenVpn.parse(
            "client\nremote server.example.com 1195\n" +
                "comp-lzo no\n" + caBlock
        )
        assertFalse(parsed.usesCompression)
    }

    @Test
    fun compressLz4MemintaCompression() {
        val parsed = OpenVpn.parse(
            "client\nremote server.example.com 1195\n" +
                "compress lz4\n" + caBlock
        )
        assertTrue(parsed.usesCompression)
        assertFalse(parsed.usesCompLzo)
    }
}
