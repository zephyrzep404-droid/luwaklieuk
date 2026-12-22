package com.luwaklieuk.tunnel.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitSelectionTest {
    private val own = "com.luwaklieuk.tunnel"

    @Test
    fun `semua aplikasi hanya mengecualikan app sendiri`() {
        val (allowed, disallowed) = SplitSelection(
            SplitMode.ALL, listOf("com.a", "com.b")
        ).builderLists(own)
        assertEquals(emptyList<String>(), allowed)
        assertEquals(listOf(own), disallowed)
    }

    @Test
    fun `hanya terpilih masuk allowed app sendiri dibuang`() {
        val (allowed, disallowed) = SplitSelection(
            SplitMode.ONLY_SELECTED, listOf("com.a", own, "com.a")
        ).builderLists(own)
        assertEquals(listOf("com.a"), allowed)
        assertEquals(emptyList<String>(), disallowed)
    }

    @Test
    fun `kecualikan terpilih masuk disallowed bersama app sendiri`() {
        val (allowed, disallowed) = SplitSelection(
            SplitMode.EXCLUDE_SELECTED, listOf("com.a", "com.b")
        ).builderLists(own)
        assertEquals(emptyList<String>(), allowed)
        assertEquals(listOf(own, "com.a", "com.b"), disallowed)
    }

    @Test
    fun `mode terpilih daftar kosong efektif semua dan ditandai`() {
        val only = SplitSelection(SplitMode.ONLY_SELECTED)
        val exclude = SplitSelection(SplitMode.EXCLUDE_SELECTED)
        assertTrue(only.emptySelectionFallsBackToAll)
        assertTrue(exclude.emptySelectionFallsBackToAll)
        assertFalse(
            SplitSelection(SplitMode.ALL).emptySelectionFallsBackToAll
        )
        assertEquals(
            listOf(own), only.builderLists(own).second
        )
        assertEquals(
            listOf(own), exclude.builderLists(own).second
        )
    }
}
