package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Kartu 2 — Mode Tunneling. Pilihan mode berasal dari TunnelMode enum. */
@Composable
fun TunnelModeCard(
    customIp: String,
    selectedMode: TunnelMode,
    onModeSelected: (TunnelMode) -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "MODE TUNNELING", modifier = modifier) {
        Text("Custom IP: $customIp", color = LuwakTokens.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        TunnelMode.entries.forEach { mode ->
            Text(
                text = (if (mode == selectedMode) "▣ " else "▢ ") + mode.label,
                color = if (mode == selectedMode) LuwakTokens.Cyan else LuwakTokens.White,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
        // Catatan pondasi: onModeSelected sudah diteruskan ke sini,
        // tapi di skeleton ini mode dipilih lewat state di ViewModel.
        // Klik chip asli (FilterChip) dibuat di tahap UI polish, bukan sekarang.
    }
}
