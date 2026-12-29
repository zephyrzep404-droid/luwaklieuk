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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * v0.2.86 mock disetujui conk: logo DIAM FULL,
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
            tween(if (variant == RingLogoVariant.C) 9000 else 12000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringDalamPhase")
    } else remember { mutableFloatStateOf(0.95f) }
    val middle: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "ringTengah")
        tr.animateFloat(0.9028f, 1.9028f, infiniteRepeatable(
            tween(if (variant == RingLogoVariant.C) 13000 else 18000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringTengahPhase")
    } else remember { mutableFloatStateOf(0.9028f) }
    val outer: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "ringLuar")
        tr.animateFloat(0.8472f, 1.8472f, infiniteRepeatable(
            tween(if (variant == RingLogoVariant.C) 17000 else 24000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringLuarPhase")
    } else remember { mutableFloatStateOf(0.8472f) }
    val fourth: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "ringKeempat")
        tr.animateFloat(0.80f, 1.80f, infiniteRepeatable(
            tween(21000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringKeempatPhase")
    } else remember { mutableFloatStateOf(0.80f) }
    val scale = stageSize / 372.dp

    Box(modifier.size(stageSize), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.luwak_logo_emblem),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // v0.2.86: gambar emblem MENTAH persis mock,
            // tanpa filter/kubah/glow/border/shadow.
            modifier = Modifier.size(logoSize).clip(CircleShape)
        )
        Canvas(Modifier.size(stageSize)) {
            fun arc(radiusDp: Dp, start: Float, sweep: Float, color: Color, widthDp: Float) {
                val r = radiusDp.toPx()
                val w = widthDp.dp.toPx() * scale
                drawArc(
                    color = color, startAngle = start, sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = w, cap = StrokeCap.Round)
                )
            }
            val goldA = Color(0xFFC49A4A)
            val goldB = Color(0xFFC49A4A).copy(alpha = 0.55f)
            val goldC = Color(0xFFB98A3E)
            // Ring dalam kecil: busur panjang + pendek.
            val a1 = inner.value * 360f
            arc(ringRadii[0], a1, 93.6f, goldA, 3.5f)
            arc(ringRadii[0], a1 + 190.8f, 39.6f, goldA, 3.5f)
            // Ring tengah berlawanan arah.
            val a2 = -middle.value * 360f
            if (variant == RingLogoVariant.B) {
                arc(ringRadii[1], a2, 61.2f, goldB, 2.5f)
                arc(ringRadii[1], a2 + 216f, 25.2f, goldB, 2.5f)
            } else {
                arc(ringRadii[1], a2 + 126f, 50.4f,
                    Color(0xFFFF4646).copy(alpha = 0.70f), 2.5f)
                arc(ringRadii[1], a2 + 306f, 50.4f,
                    Color(0xFF22D3EE).copy(alpha = 0.75f), 2.5f)
            }
            // Ring luar besar patah tiga potongan.
            val a3 = outer.value * 360f
            arc(ringRadii[2], a3, 79.2f, goldC, 3f)
            arc(ringRadii[2], a3 + 118.8f, 79.2f, goldC, 3f)
            arc(ringRadii[2], a3 + 237.6f, 79.2f, goldC, 3f)
            // v0.3.25 banner: ring keempat cyan
            // berlawanan arah 21 detik (mock conk).
            if (ringRadii.size > 3) {
                val a4 = -fourth.value * 360f
                arc(ringRadii[3], a4, 64.8f,
                    Color(0xFF22D3EE).copy(alpha = 0.65f), 2.5f)
                arc(ringRadii[3], a4 + 180f, 36f,
                    Color(0xFF22D3EE).copy(alpha = 0.65f), 2.5f)
            }
        }
    }
}
