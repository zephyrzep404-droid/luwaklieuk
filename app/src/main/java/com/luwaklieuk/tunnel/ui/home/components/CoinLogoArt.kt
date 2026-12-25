package com.luwaklieuk.tunnel.ui.home.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.R

@Composable
internal fun coinAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) > 0f
    }
}

enum class RingLogoVariant { B, C }

/**
 * v0.2.85 mock disetujui conk: logo DIAM FULL,
 * hanya tiga ring berputar di tempat, ritme 3 Hidup
 * (dalam 12 detik searah jarum jam, tengah 18 detik
 * berlawanan, luar 24 detik searah jarum jam).
 * Varian B = tiga ring full emas (splash).
 * Varian C = ring tengah aksen merah-cyan (banner).
 * TANPA warna tambahan/glow mata, TANPA bintang,
 * TANPA kilau putih berjalan, TANPA garis kecil.
 * Fase dibaca di Canvas saja.
 */
@Composable
fun RingLogoArt(
    stageSize: Dp,
    logoSize: Dp,
    ringRadii: List<Dp>,
    variant: RingLogoVariant,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val inner: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "ringDalam")
        tr.animateFloat(0.95f, 1.95f, infiniteRepeatable(
            tween(12000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringDalamPhase")
    } else remember { mutableFloatStateOf(0.95f) }
    val middle: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "ringTengah")
        tr.animateFloat(0.9028f, 1.9028f, infiniteRepeatable(
            tween(18000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringTengahPhase")
    } else remember { mutableFloatStateOf(0.9028f) }
    val outer: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "ringLuar")
        tr.animateFloat(0.8472f, 1.8472f, infiniteRepeatable(
            tween(24000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringLuarPhase")
    } else remember { mutableFloatStateOf(0.8472f) }
    val scale = stageSize / 372.dp

    Box(modifier.size(stageSize), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.luwak_logo_emblem),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // Warna persis mock splash A: gambar emblem
            // yang sama + filter mock contrast 1,08,
            // saturate 0,96, brightness 1,02.
            colorFilter = ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        1.067f, 0.032f, 0.003f, 0f, -10f,
                        0.009f, 1.080f, 0.003f, 0f, -10f,
                        0.009f, 0.032f, 1.062f, 0f, -10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            ),
            modifier = Modifier.size(logoSize)
                .graphicsLayer {
                    shape = CircleShape; clip = true
                    shadowElevation = 22f
                    spotShadowColor = Color(0xFFBE872D)
                    ambientShadowColor = Color(0xFFBE872D)
                }
                .border(2.dp, Color(0xFFFFE296).copy(alpha = 0.55f), CircleShape)
        )
        // Kubah cahaya diam di atas logo diam.
        Canvas(Modifier.size(logoSize).clip(CircleShape)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF6CD).copy(alpha = 0.30f),
                        Color(0xFFFFE196).copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.34f, size.height * 0.24f),
                    radius = size.width * 0.62f
                ), radius = size.minDimension / 2f, center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                    center = Offset(size.width * 0.5f, size.height * 1.12f),
                    radius = size.width * 0.75f
                ), radius = size.minDimension / 2f, center = center
            )
        }
        Canvas(Modifier.size(stageSize)) {
            fun arc(radiusDp: Dp, start: Float, sweep: Float, color: Color, widthDp: Float) {
                val r = radiusDp.toPx()
                val w = widthDp.dp.toPx() * scale
                drawArc(
                    color = color.copy(alpha = color.alpha * 0.35f),
                    startAngle = start, sweepAngle = sweep, useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = w * 2.4f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = color, startAngle = start, sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = w, cap = StrokeCap.Round)
                )
            }
            val goldA = Color(0xFFD8A94E)
            val goldB = Color(0xFFD8A94E).copy(alpha = 0.55f)
            val goldC = Color(0xFFC9973F)
            // Ring dalam kecil: busur panjang + pendek.
            val a1 = inner.value * 360f
            arc(ringRadii[0], a1, 93.6f, goldA, 5f)
            arc(ringRadii[0], a1 + 190.8f, 39.6f, goldA, 5f)
            // Ring tengah berlawanan arah.
            val a2 = -middle.value * 360f
            if (variant == RingLogoVariant.B) {
                arc(ringRadii[1], a2, 61.2f, goldB, 2.5f)
                arc(ringRadii[1], a2 + 216f, 25.2f, goldB, 2.5f)
            } else {
                arc(ringRadii[1], a2 + 126f, 50.4f,
                    Color(0xFFFF4646).copy(alpha = 0.70f), 3f)
                arc(ringRadii[1], a2 + 306f, 50.4f,
                    Color(0xFF22D3EE).copy(alpha = 0.75f), 3f)
            }
            // Ring luar besar patah tiga potongan.
            val a3 = outer.value * 360f
            arc(ringRadii[2], a3, 79.2f, goldC, 4f)
            arc(ringRadii[2], a3 + 118.8f, 79.2f, goldC, 4f)
            arc(ringRadii[2], a3 + 237.6f, 79.2f, goldC, 4f)
        }
    }
}
