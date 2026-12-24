package com.luwaklieuk.tunnel.ui.home.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.R
import kotlin.math.abs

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

/**
 * v0.2.84 mock A disetujui conk: logo koin logam
 * realistis hidup. TANPA bintang, TANPA kilau putih
 * berjalan. Koin miring kiri-kanan +-14 derajat,
 * siklus 7 detik bolak-balik, naik-turun halus,
 * ketebalan sisi gelap-emas, kubah cahaya TETAP
 * kiri-atas (logo bergerak di bawah cahaya),
 * bayangan lantai bergeser berlawanan arah, kedua
 * mata merah-biru lebih menyala bergantian bernapas.
 * Fase dibaca di graphicsLayer/Canvas saja.
 */
@Composable
fun CoinLogoArt(size: Dp, animate: Boolean, modifier: Modifier = Modifier) {
    val tiltState: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "koinMiring")
        tr.animateFloat(
            initialValue = -1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(7000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ), label = "koinMiringPhase"
        )
    } else remember { mutableFloatStateOf(0f) }
    val eyeState: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "mataMenyala")
        tr.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ), label = "mataMenyalaPhase"
        )
    } else remember { mutableFloatStateOf(0.7f) }
    val breatheState: State<Float> = if (animate) {
        val tr = rememberInfiniteTransition(label = "kubahNapas")
        tr.animateFloat(
            initialValue = 0.82f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ), label = "kubahNapasPhase"
        )
    } else remember { mutableFloatStateOf(0.9f) }

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        // Bayangan lantai: bergeser berlawanan miring.
        Canvas(Modifier.size(size)) {
            val t = tiltState.value
            val w = this.size.width * 0.76f
            val h = this.size.height * 0.12f
            val cx = center.x - t * this.size.width * 0.035f
            val cy = this.size.height * 0.985f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.85f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy), radius = w / 2f
                ),
                topLeft = Offset(cx - w / 2f, cy - h / 2f),
                size = Size(w, h)
            )
        }
        // Ketebalan koin: dua lapis sisi gelap-emas
        // di bawah muka, ikut miring bersama muka.
        Box(
            Modifier.size(size).graphicsLayer {
                val t = tiltState.value
                val mid = 1f - abs(t)
                rotationY = 14f * t
                rotationX = 8f - 11f * mid
                translationY = (3f - 7f * mid) * density
                scaleX = 1f + 0.014f * mid
                scaleY = 1f + 0.014f * mid
                cameraDistance = 900f * density / 2.6f
            },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(size).offset(y = size * 0.025f)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFF2A1A05), Color(0xFF8A5D18),
                            Color(0xFFE8BD62), Color(0xFF5C3D0D),
                            Color(0xFF1D1204), Color(0xFF7A5214),
                            Color(0xFFD9AB4C), Color(0xFF2A1A05)
                        ), center = center
                    ), radius = this.size.minDimension / 2f, center = center
                )
            }
            Canvas(Modifier.size(size).offset(y = size * 0.014f)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFF241605), Color(0xFF75500F),
                            Color(0xFFC79F4E), Color(0xFF4E330A),
                            Color(0xFF180E03), Color(0xFF66450F),
                            Color(0xFFB99240), Color(0xFF241605)
                        ), center = center
                    ), radius = this.size.minDimension / 2f, center = center
                )
            }
            Image(
                painter = painterResource(R.drawable.luwak_logo_emblem),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
                    .graphicsLayer {
                        shape = CircleShape; clip = true
                        shadowElevation = 22f
                        spotShadowColor = Color(0xFFBE872D)
                        ambientShadowColor = Color(0xFFBE872D)
                    }
                    .border(3.dp, Color(0xFFD8A94E), CircleShape)
            )
            // Mata merah-biru lebih menyala, bergantian.
            Canvas(Modifier.size(size).clip(CircleShape)) {
                val e = eyeState.value
                val w = this.size.width; val h = this.size.height
                fun eye(cx: Float, core: Color, glow: Color, alpha: Float) {
                    val c = Offset(w * cx, h * 0.433f)
                    val r = w * 0.075f
                    drawOval(
                        brush = Brush.radialGradient(
                            listOf(glow.copy(alpha = alpha), Color.Transparent),
                            center = c, radius = r
                        ),
                        topLeft = Offset(c.x - r, c.y - r * 0.65f),
                        size = Size(r * 2f, r * 1.3f)
                    )
                    drawCircle(core.copy(alpha = alpha), w * 0.016f, c)
                }
                eye(0.420f, Color(0xFFFF7878), Color(0xFFFF1928),
                    0.45f + 0.55f * e)
                eye(0.580f, Color(0xFFAAEBFF), Color(0xFF00A0FF),
                    0.45f + 0.55f * (1f - e))
            }
        }
        // Kubah cahaya TETAP (tidak ikut miring):
        // terang kiri-atas, gelap bawah = bulat 3D.
        Canvas(Modifier.size(size).clip(CircleShape)) {
            val a = breatheState.value
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF6CD).copy(alpha = 0.34f * a),
                        Color(0xFFFFE196).copy(alpha = 0.10f * a),
                        Color.Transparent
                    ),
                    center = Offset(this.size.width * 0.34f, this.size.height * 0.24f),
                    radius = this.size.width * 0.62f
                ), radius = this.size.minDimension / 2f, center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.42f * a)
                    ),
                    center = Offset(this.size.width * 0.5f, this.size.height * 1.12f),
                    radius = this.size.width * 0.75f
                ), radius = this.size.minDimension / 2f, center = center
            )
        }
    }
}
