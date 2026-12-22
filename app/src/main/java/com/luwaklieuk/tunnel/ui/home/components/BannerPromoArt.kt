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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
private fun animationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    }
}

/**
 * Point 16 (mock disetujui conk): banner kosong = gambar
 * aurora kiriman conk ditempel DIAM transparan ~45%
 * sebagai latar, teks "Luwaklieuk" 3D sedikit lebih besar
 * (~36sp) huruf bergelombang halus kiri ke kanan dengan
 * kilau gradasi emas-merah-cyan. Tanpa musang/pohon/
 * equalizer. Banner HTML konfig tidak memakai ini.
 */
@Composable
fun AuroraBannerArt(modifier: Modifier = Modifier) {
    val animationsOn = animationsEnabled()
    val transition = rememberInfiniteTransition(label = "bannerWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bannerWavePhase"
    )
    val shine by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bannerShine"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.aurora_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.45f,
            modifier = Modifier.fillMaxSize()
        )
        val word = "Luwaklieuk"
        val brush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFFFE29A),
                Color(0xFFF5C542),
                Color(0xFFFF6B4A),
                Color(0xFF00E5FF),
                Color(0xFFFFE29A)
            ),
            startX = -400f + shine * 800f,
            endX = 400f + shine * 800f
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            word.forEachIndexed { index, ch ->
                val dy = if (animationsOn) {
                    (sin(phase - index * 0.55f) * 3f).roundToInt()
                } else {
                    0
                }
                Box(modifier = Modifier.offset { IntOffset(0, dy) }) {
                    // Ketebalan 3D: bayangan berlapis cokelat-emas.
                    for (layer in 3 downTo 1) {
                        Text(
                            ch.toString(),
                            color = Color(0xFF5C3A08),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.offset(
                                x = layer.dp,
                                y = layer.dp
                            )
                        )
                    }
                    Text(
                        ch.toString(),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(
                            brush = brush,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.65f),
                                offset = Offset(0f, 2f),
                                blurRadius = 4f
                            )
                        )
                    )
                }
            }
        }
    }
}

/**
 * Point 17 (mock disetujui conk): banner HTML terisi =
 * teks promosi berwarna pembuat konfig tetap paling depan
 * apa adanya, dikelilingi bingkai cahaya emas-merah-cyan
 * berjalan ~8 detik satu putaran + debu bintang kecil
 * emas/cyan/putih naik sangat pelan di belakang teks.
 * Tanpa aurora/kaki luwak. Animasi berhenti (diam) bila
 * animasi sistem dimatikan; kartu dilipat = tidak
 * dikomposisi sama sekali oleh pemanggil.
 */
@Composable
fun HtmlBannerFrame(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val animationsOn = animationsEnabled()
    val transition = rememberInfiniteTransition(label = "bannerFrame")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bannerFramePhase"
    )
    val dustPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bannerDustPhase"
    )
    Box(modifier = modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxSize()) {
            // Debu bintang naik pelan (posisi semu-acak tetap).
            val dustColors = listOf(
                Color(0xFFF5C542), Color(0xFF00E5FF), Color.White
            )
            for (i in 0 until 26) {
                val seedX = ((i * 37 + 13) % 100) / 100f
                val seedY = ((i * 53 + 7) % 100) / 100f
                val speed = 0.35f + ((i * 29) % 40) / 100f
                val progress = if (animationsOn) {
                    (seedY + dustPhase * speed) % 1f
                } else {
                    seedY
                }
                val y = size.height * (1f - progress)
                val alpha = (1f - progress) * 0.55f
                drawCircle(
                    color = dustColors[i % dustColors.size]
                        .copy(alpha = alpha),
                    radius = (1f + (i % 3) * 0.6f).dp.toPx(),
                    center = Offset(size.width * seedX, y)
                )
            }
            // Bingkai cahaya keliling.
            val stroke = 2.dp.toPx()
            val inset = stroke / 2f + 1.dp.toPx()
            val radius = 12.dp.toPx()
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = inset,
                        top = inset,
                        right = size.width - inset,
                        bottom = size.height - inset,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                )
            }
            drawPath(
                path,
                Color(0xFFF5C542).copy(alpha = 0.28f),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animationsOn) {
                val measure = PathMeasure()
                measure.setPath(path, false)
                val length = measure.length
                val segment = Path()
                val start = phase * length
                val segLen = length * 0.28f
                if (start + segLen <= length) {
                    measure.getSegment(start, start + segLen, segment, true)
                } else {
                    measure.getSegment(start, length, segment, true)
                    val rest = Path()
                    measure.getSegment(0f, start + segLen - length, rest, true)
                    segment.addPath(rest)
                }
                drawPath(
                    segment,
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFF5C542),
                            Color(0xFFFF1E2D),
                            Color(0xFF00E5FF)
                        )
                    ),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            content()
        }
    }
}
