package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Kartu 1 — Active Configuration, sesuai referensi: inner card + tombol Edit/Import. */
@Composable
fun ActiveConfigCard(
    config: TunnelConfig,
    onEditImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "ACTIVE CONFIGURATION", modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.InnerCard, RoundedCornerShape(12.dp))
                .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(LuwakTokens.Card, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Description, contentDescription = "Config file", tint = LuwakTokens.Muted)
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(config.fileName, fontWeight = FontWeight.Bold, color = LuwakTokens.White, fontSize = 16.sp)
                    Text("${config.protocol} • Expired: ${config.expiredInDays}d", color = LuwakTokens.Muted, fontSize = 13.sp)
                }
            }
            OutlinedButton(
                onClick = onEditImportClick,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White)
            ) {
                Text("Edit/Import", fontSize = 13.sp)
            }
        }
    }
}
