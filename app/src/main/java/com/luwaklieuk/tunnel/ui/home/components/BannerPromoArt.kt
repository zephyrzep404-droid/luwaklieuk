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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.theme.ResolvedTheme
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
 * Point 17 Batch 3: animasi banner hanya jalan saat
 * kartunya benar-benar terlihat di jendela (bukan
 * sekadar terkomposisi di bawah lipatan gulir) dan
 * animasi sistem hidup. Di luar layar = diam, tetap
 * tampil bagus. Modifier hasil dipasang di kotak
 * terluar banner.
 */
@Composable
private fun rememberVisibleModifier(): Pair<Modifier, Boolean> {
    var visible by remember { mutableStateOf(false) }
    val windowHeightPx =
        LocalContext.current.resources.displayMetrics.heightPixels
    val modifier = Modifier.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        val nowVisible = bounds.bottom > 0f &&
            bounds.top < windowHeightPx.toFloat()
        if (nowVisible != visible) visible = nowVisible
    }
    return modifier to visible
}

/**
 * Banner kosong: gambar aurora kiriman conk transparan
 * ~45% + teks "Luwaklieuk" 3D huruf bergelombang halus
 * kiri ke kanan, kilau gradasi emas-merah-cyan.
 * Banner HTML konfig tidak memakai ini.
 *
 * Point 43 Batch 3 (pilihan A conk): aurora mengisi
 * penuh kotak banner dari tepi ke tepi — pemanggil
 * melebarkan kotak ini sampai tepi kartu (judul pill
 * BANNER PROMOSI tetap di atas latar kartu, di luar
 * kotak ini) dan tulisan kecil [caption] kini di
 * DALAM area aurora, bukan di bawahnya. Gambar
 * di-zoom seragam 1,6x (crop-to-fill, tidak gepeng):
 * tepi kiri-kanan gambar aslinya gelap, zoom memotong
 * tepi gelap itu supaya aurora terang mengisi penuh;
 * sudut ikut lengkung clip.
 *
 * Point 16 Batch 3: tema terang diberi lapisan gelap
 * di belakang huruf + bayangan lebih kuat supaya
 * terbaca; tema Gelap utama tidak berubah (tanpa
 * lapisan). Point 14: TalkBack membaca "Luwaklieuk"
 * (+ caption) sekali, bukan huruf satu-satu.
 * Point 15: ukuran huruf menyesuaikan lebar kotak dan
 * skala font sistem supaya tidak terpotong; caption
 * membungkus. Point 17: fase gelombang dibaca di fase
 * layout (offset lambda), node teks tidak
 * dikomposisi ulang per frame; lapisan 3D 2 lapis
 * (dulu 3) — total node teks 30, dulu 40.
 */
@Composable
fun AuroraBannerArt(
    modifier: Modifier = Modifier,
    caption: String? = null,
    // Koreksi v0.2.51: false bila aurora sudah digambar
    // pemanggil sebagai latar SELURUH kartu (termasuk
    // belakang pill judul + panah) — di sini tinggal
    // teks 3D + caption, gambar tidak digambar dobel.
    drawBackground: Boolean = true
) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) = rememberVisibleModifier()
    val animate = animationsOn && visible
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(label = "bannerWave")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bannerWavePhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val lightTheme = LuwakTokens.resolved != ResolvedTheme.DARK
    val description = if (caption.isNullOrBlank()) {
        "Luwaklieuk"
    } else {
        "Luwaklieuk. $caption"
    }
    BoxWithConstraints(
        modifier = modifier
            .then(visibleModifier)
            .fillMaxWidth()
            .heightIn(min = 118.dp)
            .clip(RoundedCornerShape(14.dp))
            .clearAndSetSemantics {
                contentDescription = description
            },
        contentAlignment = Alignment.Center
    ) {
        if (drawBackground) Image(
            painter = painterResource(R.drawable.aurora_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.45f,
            modifier = Modifier
                .matchParentSize()
                // Zoom seragam: potong tepi gelap gambar
                // asli, aurora terang mengisi tepi ke
                // tepi tanpa gepeng.
                .graphicsLayer(scaleX = 1.6f, scaleY = 1.6f)
        )
        if (lightTheme && drawBackground) {
            // Lapisan gelap khusus tema terang di
            // belakang huruf/caption (point 16). Bila
            // latar digambar pemanggil, lapisan gelap
            // kartunya yang menjaga keterbacaan.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.44f),
                                Color.Black.copy(alpha = 0.32f)
                            )
                        )
                    )
            )
        }
        val fontScale = LocalDensity.current.fontScale
        // Huruf muat lebar kotak di skala font berapa
        // pun: lebar kata ~6,4x ukuran huruf visual.
        val wordSize = (maxWidth.value / (6.4f * fontScale))
            .coerceIn(18f, 36f).sp
        val brush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFFFE29A),
                Color(0xFFF5C542),
                Color(0xFFFF6B4A),
                Color(0xFF00E5FF),
                Color(0xFFFFE29A)
            )
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(
                horizontal = 16.dp,
                vertical = 12.dp
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                "Luwaklieuk".forEachIndexed { index, ch ->
                    Box(
                        modifier = Modifier.offset {
                            // Fase dibaca di fase layout:
                            // teks tidak recompose per frame.
                            val dy = if (animate) {
                                (sin(
                                    phaseState.value - index * 0.55f
                                ) * 3f).roundToInt()
                            } else {
                                0
                            }
                            IntOffset(0, dy)
                        }
                    ) {
                        // Ketebalan 3D: bayangan berlapis
                        // cokelat-emas.
                        for (layer in 2 downTo 1) {
                            Text(
                                ch.toString(),
                                color = Color(0xFF5C3A08),
                                fontSize = wordSize,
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
                            fontSize = wordSize,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(
                                brush = brush,
                                shadow = Shadow(
                                    color = Color.Black.copy(
                                        alpha = if (lightTheme) {
                                            0.85f
                                        } else {
                                            0.65f
                                        }
                                    ),
                                    offset = Offset(0f, 2f),
                                    blurRadius = if (lightTheme) {
                                        6f
                                    } else {
                                        4f
                                    }
                                )
                            )
                        )
                    }
                }
            }
            if (!caption.isNullOrBlank()) {
                Text(
                    caption,
                    color = if (lightTheme) {
                        Color.White
                    } else {
                        LuwakTokens.Muted
                    },
                    fontSize = 11.sp,
                    fontWeight = if (lightTheme) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                    textAlign = TextAlign.Center,
                    softWrap = true,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.7f),
                            offset = Offset(0f, 1f),
                            blurRadius = 3f
                        )
                    ),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

/**
 * Banner HTML terisi: teks promosi berwarna pembuat
 * konfig tetap paling depan apa adanya (TIDAK ditimpa
 * aurora), dikelilingi bingkai cahaya emas-merah-cyan
 * berjalan ~8 detik satu putaran + debu bintang kecil
 * emas/cyan/putih naik sangat pelan di belakang teks.
 * Point 17 Batch 3: animasi hanya saat kartu terlihat
 * + animasi sistem hidup; diam tetap bagus (bingkai
 * emas redup + debu diam). Fase dibaca di fase gambar
 * Canvas, isi HTML tidak recompose per frame. Kartu
 * dilipat = tidak dikomposisi sama sekali oleh
 * pemanggil.
 */
@Composable
fun HtmlBannerFrame(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) = rememberVisibleModifier()
    val animate = animationsOn && visible
    val (phaseState, dustPhaseState) = if (animate) {
        val transition = rememberInfiniteTransition(label = "bannerFrame")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bannerFramePhase"
        ) to transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bannerDustPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) } to
            remember { mutableFloatStateOf(0f) }
    }
    Box(modifier = modifier.then(visibleModifier).fillMaxWidth()) {
        Canvas(Modifier.fillMaxSize()) {
            // Fase dibaca di fase gambar saja.
            val phase = phaseState.value
            val dustPhase = dustPhaseState.value
            // Debu bintang naik pelan (posisi semu-acak tetap).
            val dustColors = listOf(
                Color(0xFFF5C542), Color(0xFF00E5FF), Color.White
            )
            for (i in 0 until 26) {
                val seedX = ((i * 37 + 13) % 100) / 100f
                val seedY = ((i * 53 + 7) % 100) / 100f
                val speed = 0.35f + ((i * 29) % 40) / 100f
                val progress = if (animate) {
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
            if (animate) {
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
