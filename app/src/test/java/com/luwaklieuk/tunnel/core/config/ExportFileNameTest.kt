package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit test sanitasi nama file ekspor manual (0.1.76 A3).
 * Semua nilai DUMMY.
 */
class ExportFileNameTest {

    private val config = LuwakConfig(
        name = "Konfig Dummy",
        mode = TunnelMode.SSH_DIRECT,
        serverHost = "ssh.example.com",
        serverPort = 22,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "konfig-dummy.lwk"
    )

    @Test
    fun namaBiasaDapatEkstensiSekali() {
        assertEquals(
            "server-jakarta.lwk",
            ConfigExporter.sanitizeFileName(
                "server-jakarta", config
            )
        )
        assertEquals(
            "server-jakarta.lwk",
            ConfigExporter.sanitizeFileName(
                "server-jakarta.lwk.lwk", config
            )
        )
        assertEquals(
            "server-jakarta.lwk",
            ConfigExporter.sanitizeFileName(
                "server-jakarta.LWK", config
            )
        )
    }

    @Test
    fun pathDanKarakterIlegalDibuang() {
        assertEquals(
            "jahat.lwk",
            ConfigExporter.sanitizeFileName(
                "../../jahat", config
            )
        )
        assertEquals(
            "jahat.lwk",
            ConfigExporter.sanitizeFileName(
                "C:\\folder\\jahat.lwk", config
            )
        )
        assertEquals(
            "ab.lwk",
            ConfigExporter.sanitizeFileName("a<b>:\"|?*", config)
        )
    }

    @Test
    fun kosongJatuhKeNamaUsulanKonfig() {
        val fallback = ConfigExporter.suggestedFileName(config)
        assertEquals(
            fallback,
            ConfigExporter.sanitizeFileName("", config)
        )
        assertEquals(
            fallback,
            ConfigExporter.sanitizeFileName(null, config)
        )
        assertEquals(
            fallback,
            ConfigExporter.sanitizeFileName(" .lwk ", config)
        )
    }
}
