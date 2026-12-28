package com.luwaklieuk.tunnel.core.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Persiapan runtime profil OpenVPN (v0.3.3) — dummy saja.
 * Bukti HP 2026-12-28: profil #auth-user-pass terkomentar
 * membuat core autologin (kredensial editor diabaikan) dan
 * tanpa verify-x509-name mbedTLS menolak verifikasi
 * sertifikat tanpa expected hostname.
 */
class OpenVpnPrepareTest {

    private val caBlock = "<ca>\nDUMMYCA\n</ca>\n"

    @Test
    fun authTerkomentarDanTanpaVerifyDitambahRuntime() {
        val prepared = OpenVpn.prepareForEngine(
            "client\ndev tun\nproto udp\n" +
                "remote server.example.com 1195\n" +
                "#auth-user-pass\n" + caBlock,
            hasEditorCredentials = true
        )
        assertTrue(prepared.addedAuthUserPass)
        assertTrue(prepared.addedVerifyX509Name)
        assertTrue(
            prepared.text.contains("\nauth-user-pass\n")
        )
        assertTrue(
            prepared.text.contains(
                "verify-x509-name server.example.com name"
            )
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
        assertFalse(prepared.addedVerifyX509Name)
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
        assertTrue(prepared.addedVerifyX509Name)
    }

    @Test
    fun remoteIpLiteralVerifyTidakDitebak() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote 203.0.113.10 1194\n" +
                "auth-user-pass\n" + caBlock,
            hasEditorCredentials = true
        )
        assertFalse(prepared.addedVerifyX509Name)
        assertFalse(
            prepared.text.contains("verify-x509-name")
        )
    }

    @Test
    fun tlsRemoteDianggapVerifySudahAda() {
        val prepared = OpenVpn.prepareForEngine(
            "client\nremote server.example.com 1194\n" +
                "auth-user-pass\n" +
                "tls-remote server.example.com\n" + caBlock,
            hasEditorCredentials = true
        )
        assertFalse(prepared.addedVerifyX509Name)
    }
}
