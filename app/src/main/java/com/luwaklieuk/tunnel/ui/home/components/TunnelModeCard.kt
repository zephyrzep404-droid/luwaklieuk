package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu 2 — Mode Tunneling, sesuai referensi:
 * baris Custom IP (checkbox + gear/dropdown di kanan),
 * lalu chip mode dalam FlowRow. Chip aktif: border cyan + teks cyan.
 * Chip lain: border pink, teks putih. Chip BISA DIKLIK — memanggil onModeSelected.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TunnelModeCard(
    customIp: String,
    customIpEnabled: Boolean,
    selectedMode: TunnelMode,
    onModeSelected: (TunnelMode) -> Unit,
    onToggleCustomIp: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "MODE TUNNELING", modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.InnerCard, RoundedCornerShape(12.dp))
                .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(12.dp))
                .padding(8.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = customIpEnabled, onCheckedChange = { onToggleCustomIp() })
                    Text("Custom IP: $customIp", color = LuwakTokens.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("⚙ ⌄", color = LuwakTokens.Muted, fontSize = 16.sp)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TunnelMode.entries.forEach { mode ->
                        val selected = mode == selectedMode
                        OutlinedButton(
                            onClick = { onModeSelected(mode) },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (selected) LuwakTokens.Cyan else LuwakTokens.PinkBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (selected) LuwakTokens.Cyan else LuwakTokens.White
                            )
                        ) {
                            Text(mode.label, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
