package com.luwaklieuk.tunnel.ui.home.components

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Tombol CONNECT/DISCONNECT — gradient merah -> cyan.
 *
 * 0.1.40 (mock connect-atas): tombol ini separuh lebar Home,
 * sejajar sama besar dengan pill status di kirinya
 * (StatusConnectRow di ConnectRow.kt) — satu baris teks
 * seperti pill, subteks "Ketuk untuk ..." dihapus supaya
 * ukurannya persis pill. Status tetap terbaca dari pill
 * kiri; ketukan saat CONNECTING tetap membatalkan (arti
 * ketukan diputuskan HomeViewModel per status, tombol
 * SENGAJA selalu enabled).
 *
 * 0.1.68: serasi dengan pill status di kirinya — latar
 * gradien merah-cyan, garis emas PENUH melingkari.
 * 0.1.76 (audit kontras): teks/ikon/spinner PUTIH tebal
 * ber-shadow di gradien yang digelapkan (emas di ujung
 * cyan hanya 1,46:1); emas tetap garis melingkarinya.
 *
 * Audit v0.2.32: status proses tampil "CONNECTING…
 * (ketuk = batal)" supaya arti ketukan jelas, font proses
 * 13sp. Pemetaan teks di sini saja; perilaku ketuk
 * (batal saat CONNECTING) tidak berubah.
 */
@Composable
fun ConnectButton(
    buttonText: String,
    isConnected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    connectionState: ConnectionState? = null
) {
    val state = connectionState ?: when {
        isConnected -> ConnectionState.CONNECTED
        buttonText.startsWith("MENGHUBUNGKAN") -> ConnectionState.CONNECTING
        buttonText.startsWith("MEMUTUS") -> ConnectionState.DISCONNECTING
        else -> ConnectionState.DISCONNECTED
    }
    val busy = state == ConnectionState.CONNECTING ||
        state == ConnectionState.DISCONNECTING
    Button(
        onClick = onClick,
        modifier = modifier
            .height(LuwakTokens.ConnectHeight)
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(LuwakTokens.ConnectRadius),
                clip = false,
                ambientColor = LuwakTokens.Cyan,
                spotColor = LuwakTokens.Pink
            ),
        contentPadding = PaddingValues(0.dp),
        shape = RoundedCornerShape(LuwakTokens.ConnectRadius),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LuwakTokens.ConnectGradient, RoundedCornerShape(LuwakTokens.ConnectRadius))
                .border(
                    2.dp,
                    LuwakTokens.Gold,
                    RoundedCornerShape(LuwakTokens.ConnectRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(
                        color = LuwakTokens.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        LuwakIcons.PowerSettingsNew,
                        contentDescription = null,
                        tint = LuwakTokens.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    tr(
                        when (state) {
                            ConnectionState.CONNECTING ->
                                "CONNECTING\u2026 (ketuk = batal)"
                            ConnectionState.DISCONNECTING ->
                                "DISCONNECTING\u2026"
                            else -> buttonText
                        }
                    ),
                    fontWeight = FontWeight.Bold,
                    // CONNECT/DISCONNECT 15sp; teks proses
                    // 13sp (audit v0.2.32, dulu 11sp).
                    fontSize = if (busy) 13.sp else 15.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = LuwakTokens.White,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.55f),
                            offset = Offset(0f, 1f),
                            blurRadius = 3f
                        )
                    ),
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}
