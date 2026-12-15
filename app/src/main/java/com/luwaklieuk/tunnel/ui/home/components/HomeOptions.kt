package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Tab Home redesign 0.1.4: SSH (isi Home) | LOG (log layar
 * penuh). Dulu file ini berisi pill Current Tunnel Mode di
 * bawah Home; pill itu hilang karena mode aktif sekarang
 * tampil besar di kartu KONFIG AKTIF + chip mode menyala. */
enum class HomeTab { SSH, LOG }

/**
 * Baris tab SSH | LOG di bawah header. Tab aktif: teks cyan
 * tebal + garis bawah cyan; tidak aktif: teks muted.
 * Dibuat manual (bukan TabRow Material3) supaya persis
 * mockup dan tanpa API tambahan.
 */
@Composable
fun SshLogTabs(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.CardGradientCyanToPink,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .border(
                1.dp,
                LuwakTokens.AccentGradient,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .goldCornerLines(LuwakTokens.ChipRadius)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        TabItem(
            label = "SSH",
            selected = selected == HomeTab.SSH,
            onClick = { onSelect(HomeTab.SSH) },
            modifier = Modifier.weight(1f)
        )
        TabItem(
            label = "LOG",
            selected = selected == HomeTab.LOG,
            onClick = { onSelect(HomeTab.LOG) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            color = if (selected) LuwakTokens.Cyan else LuwakTokens.Muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .fillMaxWidth()
                .height(3.dp)
                .then(
                    if (selected) {
                        Modifier.background(
                            LuwakTokens.ConnectGradient,
                            RoundedCornerShape(2.dp)
                        )
                    } else {
                        Modifier.background(
                            LuwakTokens.Card,
                            RoundedCornerShape(2.dp)
                        )
                    }
                )
        )
    }
}
