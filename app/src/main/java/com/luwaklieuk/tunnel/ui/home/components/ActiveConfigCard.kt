package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Kartu 1 — Active Configuration. Data hanya dari TunnelConfig. */
@Composable
fun ActiveConfigCard(
    config: TunnelConfig,
    onEditImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "ACTIVE CONFIGURATION", modifier = modifier) {
        Text(
            config.fileName,
            fontWeight = FontWeight.Bold,
            color = LuwakTokens.White,
            fontSize = 16.sp
        )
        Text(
            "${config.protocol} • Expired: ${config.expiredInDays}d",
            color = LuwakTokens.Muted,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        // Skeleton: teks dulu, nanti diganti tombol Edit/Import asli.
        // onEditImportClick sudah disiapkan, belum dinavigasikan.
        Text("Edit/Import", color = LuwakTokens.Cyan, fontSize = 13.sp)
    }
}
