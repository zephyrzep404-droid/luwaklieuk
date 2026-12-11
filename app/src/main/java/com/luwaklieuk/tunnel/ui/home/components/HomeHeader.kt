package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Header Home: nama app + status DISCONNECTED / CONNECTED. */
@Composable
fun HomeHeader(state: HomeUiState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                "Luwaklieuk",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = LuwakTokens.White
            )
            Text(
                "Luwaklieuk Tunnel VPN",
                fontSize = 12.sp,
                color = LuwakTokens.Muted
            )
        }
        Text(
            text = state.statusText,
            color = if (state.isConnected) LuwakTokens.Cyan else LuwakTokens.Danger,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier
                .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
