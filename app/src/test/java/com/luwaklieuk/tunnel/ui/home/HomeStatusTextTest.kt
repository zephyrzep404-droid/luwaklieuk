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
    fun `connected selalu teks polos tanpa kedipan`() {
        // 0.2.19 mock conk: tiga keadaan bukti
        // internet, teksnya sama persis CONNECTED.
        assertEquals(
            "CONNECTED", status(InternetProof.CHECKING)
        )
        assertEquals(
            "CONNECTED", status(InternetProof.UNPROVEN)
        )
    }
}
