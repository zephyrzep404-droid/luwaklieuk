package com.luwaklieuk.tunnel.ui.home.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Tombol CONNECT/DISCONNECT — gradient merah -> cyan.
 *
 * Point 15 (mock disetujui conk 23 Des 2026): isi tombol
 * HANYA ikon daya + CONNECT atau DISCONNECT. Teks
 * "(ketuk = batal)" dan teks proses lain dihapus total;
 * selama proses menghubungkan/memutus tombol tetap
 * bertuliskan DISCONNECT (ketuk membatalkan/memutus,
 * arti ketukan diputuskan HomeViewModel per status,
 * tombol SENGAJA selalu enabled). Status proses terbaca
 * dari baris status dan Panel Log.
 *
 * Garis keliling: DISCONNECTED emas tipis 2dp diam.
 * CONNECTED hijau menyala sekitar 4dp, cahayanya berjalan
 * pelan mengitari kolom (satu putaran ~3,2 detik) di atas
 * garis hijau redup penuh. Animasi sistem dimatikan =
 * garis hijau menyala diam. Sesudah DISCONNECT selesai
 * kembali emas. Animasi hanya garis luar; teks diam.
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
    val connected = state == ConnectionState.CONNECTED
    val label = when (state) {
        ConnectionState.DISCONNECTED -> buttonText
        else -> "DISCONNECT"
    }
    val context = LocalContext.current
    val animationsOn = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    }
    val transition = rememberInfiniteTransition(label = "connectRing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "connectRingPhase"
    )
    val shape = RoundedCornerShape(LuwakTokens.ConnectRadius)
    Button(
        onClick = onClick,
        modifier = modifier
            .height(LuwakTokens.ConnectHeight)
            .shadow(
                elevation = 12.dp,
                shape = shape,
                clip = false,
                ambientColor = if (connected) Color(0xFF22C55E) else LuwakTokens.Cyan,
                spotColor = if (connected) Color(0xFF22C55E) else LuwakTokens.Pink
            ),
        contentPadding = PaddingValues(0.dp),
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LuwakTokens.ConnectGradient, shape)
                .then(
                    if (connected) Modifier
                    else Modifier.border(2.dp, LuwakTokens.Gold, shape)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (connected) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 4.dp.toPx()
                    val inset = stroke / 2f
                    val radius = LuwakTokens.ConnectRadius.toPx() - inset
                    val path = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = inset,
                                top = inset,
                                right = size.width - inset,
                                bottom = size.height - inset,
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        )
                    }
                    val bright = Color(0xFF4ADE80)
                    if (!animationsOn) {
                        drawPath(
                            path, bright,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    } else {
                        drawPath(
                            path, bright.copy(alpha = 0.45f),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        val measure = PathMeasure()
                        measure.setPath(path, false)
                        val length = measure.length
                        val segment = Path()
                        val start = phase * length
                        val segLen = length * 0.30f
                        if (start + segLen <= length) {
                            measure.getSegment(start, start + segLen, segment, true)
                        } else {
                            measure.getSegment(start, length, segment, true)
                            val rest = Path()
                            measure.getSegment(0f, start + segLen - length, rest, true)
                            segment.addPath(rest)
                        }
                        drawPath(
                            segment, Color(0xFFBBF7D0),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    LuwakIcons.PowerSettingsNew,
                    contentDescription = null,
                    tint = LuwakTokens.OnConnectGradient,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    tr(label),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = LuwakTokens.OnConnectGradient,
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
