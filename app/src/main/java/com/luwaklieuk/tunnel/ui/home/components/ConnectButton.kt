package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Tombol CONNECT — gradient cyan -> pink, sesuai referensi.
 * Ikon power di kiri teks, "Tap to Tunnel" di bawah CONNECT.
 * onClick membalik koneksi lewat HomeViewModel: engine mode yang
 * dipilih jalan beneran (4 mode SSH + V2Ray) lewat VpnService;
 * mode kerangka gagal jujur. Lebar diatur pemanggil
 * (fillMaxWidth di Home), tinggi 76dp di sini.
 *
 * Perbaikan dari tes APK di HP user: ikon power dulu ditulis
 * sebagai karakter Unicode "⏻" (U+23FB) — font Android tidak
 * punya glif itu, jadi tampil sebagai kotak kosong. Sekarang
 * memakai ikon Material PowerSettingsNew yang selalu ter-render.
 *
 * Status CONNECTING (0.1.12): teks MENGHUBUNGKAN... + spinner +
 * subteks "Ketuk untuk membatalkan". Tombol SENGAJA tetap
 * enabled di semua status — ketukan saat CONNECTING adalah
 * cara user membatalkan, dan HomeViewModel yang memutuskan
 * arti ketukan per status (CONNECT / batal / DISCONNECT /
 * abaikan saat MEMUTUS). [connectionState] boleh null untuk
 * pemanggil lama; status lalu ditebak dari [buttonText] /
 * [isConnected] supaya subteks batal tetap benar.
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
        // 76dp (token lama 64dp) + contentPadding nol: di HP
        // user teks CONNECT/"Tap to Tunnel" terpotong vertikal
        // pada 0.1.4 karena padding bawaan Button memakan ruang
        // dua baris teks di dalam tinggi 64dp.
        // Glow neon di sekeliling tombol (0.1.30): bayangan
        // berwarna cyan/pink mengikuti bentuk pill.
        modifier = modifier
            .height(LuwakTokens.ConnectHeight)
            .shadow(
                elevation = 18.dp,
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
                .background(LuwakTokens.ConnectGradient, RoundedCornerShape(LuwakTokens.ConnectRadius)),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Icon(
                        Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(start = 12.dp)
                ) {
                    Text(
                        buttonText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = Color.White
                    )
                    Text(
                        when (state) {
                            ConnectionState.CONNECTED -> "Ketuk untuk putuskan"
                            ConnectionState.CONNECTING -> "Ketuk untuk membatalkan"
                            ConnectionState.DISCONNECTING -> "Memutus koneksi..."
                            ConnectionState.DISCONNECTED -> "Ketuk untuk connect"
                        },
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }
        }
    }
}
