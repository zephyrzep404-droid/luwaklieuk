package com.luwaklieuk.tunnel.ui.home

import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.InternetProof
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeStatusTextTest {

    private fun status(proof: InternetProof): String =
        HomeUiState(
            connectionState = ConnectionState.CONNECTED,
            internetProof = proof
        ).statusText

    @Test
    fun `connected terbukti tanpa keterangan tambahan`() {
        assertEquals(
            "CONNECTED", status(InternetProof.VERIFIED)
        )
    }

    @Test
    fun `connected lagi dites keterangannya jelas`() {
        assertEquals(
            "CONNECTED \u00b7 tes internet\u2026",
            status(InternetProof.CHECKING)
        )
    }

    @Test
    fun `connected belum terbukti keterangannya jelas`() {
        assertEquals(
            "CONNECTED \u00b7 internet belum terbukti",
            status(InternetProof.UNPROVEN)
        )
    }
}
