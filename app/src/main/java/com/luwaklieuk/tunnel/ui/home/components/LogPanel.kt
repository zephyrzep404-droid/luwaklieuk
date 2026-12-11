package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu 3+4 — Log Aktivitas VPN + tombol CONNECT, dalam SATU kartu
 * luar, persis seperti gambar referensi.
 * Header: ikon terminal + judul + pill LIVE • AUTO-SCROLL.
 * Isi log: baris NORMAL putih, CYAN cyan, PINK pink.
 * Di bawah divider: ConnectButton.
 */
@Composable
fun LogPanel(
    logs: List<LogLine>,
    buttonText: String,
    isConnected: Boolean,
    liveText: String,
    onConnectClick: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LuwakTokens.CardGradientCyanToPink, RoundedCornerShape(LuwakTokens.CardRadius))
            .border(1.dp, LuwakTokens.CardBorderTintCyan, RoundedCornerShape(LuwakTokens.CardRadius))
            .padding(LuwakTokens.CardPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                Text(">_", color = LuwakTokens.Cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "LOG AKTIVITAS VPN",
                    color = LuwakTokens.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            Text(
                liveText,
                color = LuwakTokens.Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clickable { onToggleAutoScroll() }
                    .background(LuwakTokens.InnerCardTintCyan, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.LogGradientCyanToPink, RoundedCornerShape(12.dp))
                .border(1.dp, LuwakTokens.CardBorderTintCyan, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Column {
                logs.forEach { line ->
                    val color = when (line.kind) {
                        LogKind.NORMAL -> LuwakTokens.White
                        LogKind.CYAN -> LuwakTokens.Cyan
                        LogKind.PINK -> LuwakTokens.Pink
                    }
                    Text(line.text, color = color, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))
        ConnectButton(buttonText = buttonText, isConnected = isConnected, onClick = onConnectClick)
    }
}
