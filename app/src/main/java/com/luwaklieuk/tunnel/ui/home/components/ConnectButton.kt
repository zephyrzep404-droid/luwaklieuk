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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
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
 * Point 21 Batch 3 (keputusan conk): isi tombol HANYA
 * ikon daya + CONNECT atau DISCONNECT. Selama proses
 * menghubungkan/memutus tombol tetap bertuliskan
 * DISCONNECT saja, tanpa teks proses tambahan (ketuk
 * membatalkan/memutus, arti ketukan diputuskan
 * HomeViewModel per status, tombol SENGAJA selalu
 * enabled). Tanda proses terbaca dari baris status,
 * Panel Log, dan stateDescription TalkBack di bawah.
 *
 * Point 22 Batch 3: status diambil dari
 * [connectionState] asli (enum), bukan ditebak dari
 * teks tombol — kode tebakan teks lama dihapus.
 *
 * Garis keliling: DISCONNECTED emas tipis 2dp diam.
 * CONNECTED hijau menyala #00FF66 sekitar 4dp,
 * cahayanya berjalan mengitari kolom (satu putaran
 * ~2,4 detik, koreksi mock v0.2.51) di atas garis
 * hijau redup penuh dengan cahaya luar lebih lebar.
 * Point 17 Batch 3: animasi hijau HANYA dibuat saat
 * CONNECTED + animasi sistem hidup; selain itu tidak
 * ada transisi berjalan sama sekali. Animasi sistem
 * dimatikan = garis hijau menyala diam. Sesudah
 * DISCONNECT selesai kembali emas. Animasi hanya
 * garis luar; teks diam. Fase dibaca di fase gambar
 * Canvas, tombol tidak recompose per frame.
 * Target sentuh 52dp (>=48dp, point 14); label
 * membungkus maks 2 baris di font besar (point 15),
 * tidak terpotong diam-diam.
 */
@Composable
fun ConnectButton(
    connectionState: ConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connected = connectionState == ConnectionState.CONNECTED
    val label = when (connectionState) {
        ConnectionState.DISCONNECTED -> "CONNECT"
        else -> "DISCONNECT"
    }
    val talkBackState = tr(
        when (connectionState) {
            ConnectionState.CONNECTED ->
                "Terhubung, ketuk untuk memutus"
            ConnectionState.CONNECTING ->
                "Sedang menghubungkan, ketuk untuk membatalkan"
            ConnectionState.DISCONNECTING ->
                "Sedang memutus koneksi"
            ConnectionState.DISCONNECTED ->
                "Belum terhubung, ketuk untuk menghubungkan"
        }
    )
    val context = LocalContext.current
    val animationsOn = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    }
    val animateRing = connected && animationsOn
    val phaseState: State<Float> = if (animateRing) {
        val transition = rememberInfiniteTransition(label = "connectRing")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "connectRingPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val shape = RoundedCornerShape(LuwakTokens.ConnectRadius)
    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .height(LuwakTokens.ConnectHeight)
            .semantics { stateDescription = talkBackState }
            .shadow(
                elevation = 12.dp,
                shape = shape,
                clip = false,
                ambientColor = if (connected) Color(0xFF00FF66) else LuwakTokens.Cyan,
                spotColor = if (connected) Color(0xFF00FF66) else LuwakTokens.Pink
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
                    val bright = Color(0xFF00FF66)
                    // Cahaya luar lebar (mock: drop-shadow
                    // hijau) digambar sebagai stroke lebih
                    // tebal transparan di bawah garis utama.
                    drawPath(
                        path, bright.copy(alpha = 0.28f),
                        style = Stroke(
                            width = stroke * 2.2f,
                            cap = StrokeCap.Round
                        )
                    )
                    if (!animateRing) {
                        drawPath(
                            path, bright,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    } else {
                        drawPath(
                            path, Color(0xFF00C853).copy(alpha = 0.55f),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        val measure = PathMeasure()
                        measure.setPath(path, false)
                        val length = measure.length
                        val segment = Path()
                        // Fase dibaca di fase gambar saja.
                        val start = phaseState.value * length
                        val segLen = length * 0.38f
                        if (start + segLen <= length) {
                            measure.getSegment(start, start + segLen, segment, true)
                        } else {
                            measure.getSegment(start, length, segment, true)
                            val rest = Path()
                            measure.getSegment(0f, start + segLen - length, rest, true)
                            segment.addPath(rest)
                        }
                        drawPath(
                            segment, bright.copy(alpha = 0.55f),
                            style = Stroke(
                                width = stroke * 2.0f,
                                cap = StrokeCap.Round
                            )
                        )
                        drawPath(
                            segment, Color(0xFFCCFFDD),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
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
                    maxLines = 2,
                    softWrap = true,
                    textAlign = TextAlign.Center,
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
