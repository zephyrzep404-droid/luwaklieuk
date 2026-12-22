package com.luwaklieuk.tunnel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlowDnsResolverPresetsTest {
    @Test
    fun `preset bawaan kosong dan jenis otomatis`() {
        val first = SlowDnsResolverPresets.all.first()
        assertEquals(SlowDnsType.AUTO, first.type)
        assertEquals("", first.resolver)
    }

    @Test
    fun `semua preset satu alamat tanpa spasi`() {
        SlowDnsResolverPresets.all.forEach { preset ->
            assertTrue(
                preset.label,
                preset.resolver.none { it.isWhitespace() }
            )
            assertTrue(
                preset.label,
                !preset.resolver.contains("/")
                    || preset.resolver.startsWith("https://")
            )
        }
    }

    @Test
    fun `bentuk preset sesuai jenisnya`() {
        SlowDnsResolverPresets.all.forEach { preset ->
            when (preset.type) {
                SlowDnsType.DOH -> assertTrue(
                    preset.label,
                    preset.resolver.startsWith("https://")
                )
                SlowDnsType.DOT -> assertTrue(
                    preset.label,
                    preset.resolver.endsWith(":853")
                )
                else -> Unit
            }
        }
    }

    @Test
    fun `cocok persis terdeteksi isian manual tidak`() {
        assertEquals(
            1,
            SlowDnsResolverPresets.matchingIndex(
                SlowDnsType.UDP, " 1.1.1.1 "
            )
        )
        assertEquals(
            -1,
            SlowDnsResolverPresets.matchingIndex(
                SlowDnsType.UDP, "1.0.0.1"
            )
        )
    }
}
