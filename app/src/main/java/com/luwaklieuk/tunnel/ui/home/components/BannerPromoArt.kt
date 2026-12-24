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
import androidx.compose.ui.geometry.Rect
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
            .clip(RoundedCornerShape(LuwakTokens.CardRadius))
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
 * Banner HTML terisi (v0.2.61, mock gabungan
 * disetujui conk): tanpa background — latar kartu
 * tetap gelap polos, isi/warna teks HTML pembuat
 * konfig tetap paling depan apa adanya. Garis
 * otomatis ada begitu banner terisi teks HTML;
 * banner kosong aurora + kedaluwarsa tidak memakai
 * ini. Tanpa icon kaki, tanpa penghitung/label
 * fase (itu hanya alat bantu mock, tidak masuk
 * APK).
 *
 * Urutan satu putaran 25 detik, sama seperti mock:
 * Fase A 10 detik — dua garis kecil biru -> cyan ->
 * merah -> emas -> cyan keluar dari satu sudut,
 * berjalan berlawanan arah mengelilingi tepi kartu,
 * bertemu/bertabrakan di sudut seberangnya lalu
 * memudar menghilang, muncul lagi dari sudut itu.
 * Sudut keluar dan sudut tabrakan bergantian hanya
 * di sudut KANAN ATAS dan KIRI BAWAH (permintaan
 * conk): tabrakan 1 di kiri bawah, 2 di kanan atas,
 * 3 di kiri bawah, 4 di kanan atas, 5 di kiri
 * bawah. Satu tabrakan 2 detik, 5 tabrakan.
 * Fase B 15 detik — sesudah tabrakan ke-5, garis
 * penuh Versi 5: seluruh pinggir kartu bergaris,
 * warna biru -> cyan -> merah -> emas -> cyan
 * mengalir mengelilingi kartu (satu putaran warna
 * 5 detik) sambil cahayanya bernapas pelan
 * (2,5 detik), tampil 15 detik penuh.
 * Sesudah itu kembali Fase A, berulang terus
 * selama banner terisi dan kartu terlihat.
 *
 * Animasi hanya saat kartu terlihat + animasi
 * sistem hidup; animasi sistem mati / kartu di
 * luar layar = dua garis tampil diam, tidak
 * berganti fase. Fase dibaca di fase gambar
 * Canvas, isi HTML tidak recompose per frame.
 * Kartu dilipat = tidak dikomposisi sama sekali
 * oleh pemanggil.
 */
@Composable
fun HtmlBannerFrame(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) = rememberVisibleModifier()
    val animate = animationsOn && visible
    // Satu putaran penuh 25 detik: Fase A 10 detik
    // (5 tabrakan x 2 detik) + Fase B 15 detik.
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(label = "bannerGabungan")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(25000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bannerGabunganPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    Box(modifier = modifier.then(visibleModifier).fillMaxWidth()) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 2.5.dp.toPx()
            val inset = stroke / 2f + 1.dp.toPx()
            val w = size.width - inset * 2f
            val h = size.height - inset * 2f
            if (w <= 0f || h <= 0f) return@Canvas
            val r = minOf(12.dp.toPx(), w / 2f, h / 2f)
            // Jalur tepi kartu DIMULAI di tengah lengkung
            // sudut KANAN ATAS, jalan searah jarum jam.
            // Karena kartu simetris, tengah lengkung
            // sudut KIRI BAWAH tepat di separuh keliling
            // (jarak length/2 dari titik mulai) — dua
            // sudut itu yang jadi sudut keluar/tabrakan.
            val diag = r * 0.70710678f
            val path = Path().apply {
                moveTo(inset + w - r + diag, inset + r - diag)
                arcTo(
                    Rect(inset + w - 2f * r, inset, inset + w, inset + 2f * r),
                    -45f, 45f, false
                )
                lineTo(inset + w, inset + h - r)
                arcTo(
                    Rect(
                        inset + w - 2f * r, inset + h - 2f * r,
                        inset + w, inset + h
                    ),
                    0f, 90f, false
                )
                lineTo(inset + r, inset + h)
                arcTo(
                    Rect(inset, inset + h - 2f * r, inset + 2f * r, inset + h),
                    90f, 90f, false
                )
                lineTo(inset, inset + r)
                arcTo(
                    Rect(inset, inset, inset + 2f * r, inset + 2f * r),
                    180f, 90f, false
                )
                lineTo(inset + w - r, inset)
                arcTo(
                    Rect(inset + w - 2f * r, inset, inset + w, inset + 2f * r),
                    270f, 45f, false
                )
                close()
            }
            val measure = PathMeasure()
            measure.setPath(path, false)
            val length = measure.length
            if (length <= 0f) return@Canvas

            val paletteA = listOf(
                Color(0xFF2563EB), Color(0xFF22D3EE),
                Color(0xFFEF4444), Color(0xFFF5C542),
                Color(0xFF22D3EE)
            )
            // Garis lawan arah urutan warnanya dibalik,
            // sama seperti mock.
            val paletteB = listOf(
                Color(0xFF22D3EE), Color(0xFFF5C542),
                Color(0xFFEF4444), Color(0xFF22D3EE),
                Color(0xFF2563EB)
            )
            // Garis penuh Versi 5: palet tertutup supaya
            // sambungan warnanya tidak putus.
            val paletteFull = listOf(
                Color(0xFF2563EB), Color(0xFF22D3EE),
                Color(0xFFEF4444), Color(0xFFF5C542),
                Color(0xFF22D3EE), Color(0xFF2563EB)
            )
            fun paletteAt(
                palette: List<Color>,
                t: Float,
                alpha: Float
            ): Color {
                val wrapped = ((t % 1f) + 1f) % 1f
                val scaled = wrapped * (palette.size - 1)
                val index = scaled.toInt()
                    .coerceAtMost(palette.size - 2)
                val frac = scaled - index
                val a = palette[index]
                val b = palette[index + 1]
                return Color(
                    red = a.red + (b.red - a.red) * frac,
                    green = a.green + (b.green - a.green) * frac,
                    blue = a.blue + (b.blue - a.blue) * frac,
                    alpha = alpha
                )
            }
            // Gambar potongan jalur dari jarak [from]
            // ke [to] (boleh negatif / lewat keliling,
            // dibungkus otomatis).
            fun drawWrapped(from: Float, to: Float, color: Color) {
                val lo = minOf(from, to)
                val hi = maxOf(from, to)
                if (hi - lo <= 0f) return
                val fromWrapped = ((lo % length) + length) % length
                val toWrapped = fromWrapped + (hi - lo)
                val piece = Path()
                if (toWrapped <= length) {
                    measure.getSegment(fromWrapped, toWrapped, piece, true)
                } else {
                    measure.getSegment(fromWrapped, length, piece, true)
                    val rest = Path()
                    measure.getSegment(0f, toWrapped - length, rest, true)
                    piece.addPath(rest)
                }
                drawPath(
                    piece, color,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            // Satu garis Fase A: kepala di [headDistance],
            // ekor segmen ~18% keliling tertinggal di
            // belakang arah jalannya ([direction] +1
            // searah jarum jam, -1 berlawanan), warna
            // bergradasi ekor -> kepala per potongan.
            fun drawLine(
                headDistance: Float,
                direction: Float,
                palette: List<Color>,
                alpha: Float
            ) {
                val segLen = length * 0.18f
                val chunks = 24
                for (i in 0 until chunks) {
                    val from = headDistance -
                        direction * segLen * (1f - i.toFloat() / chunks)
                    val to = headDistance -
                        direction * segLen *
                        (1f - (i + 1).toFloat() / chunks)
                    drawWrapped(
                        from, to,
                        paletteAt(palette, (i + 0.5f) / chunks, alpha)
                    )
                }
            }

            // Fase dibaca di fase gambar saja.
            val elapsedMs = if (animate) {
                phaseState.value * 25000f
            } else {
                // Diam: Fase A di tengah jalan tabrakan
                // pertama, dua garis kelihatan di sisi
                // berlawanan, tidak berganti fase.
                800f
            }
            if (elapsedMs < 10000f) {
                // Fase A: 5 tabrakan, satu tabrakan 2 detik.
                val cycle = (elapsedMs / 2000f).toInt().coerceIn(0, 4)
                val p = (elapsedMs - cycle * 2000f) / 2000f
                // Keluar dari kanan atas (jarak 0) pada
                // tabrakan ganjil, dari kiri bawah
                // (jarak length/2) pada tabrakan genap;
                // bertabrakan di sudut seberangnya.
                val startDistance = if (cycle % 2 == 0) {
                    0f
                } else {
                    length / 2f
                }
                // Kepala sampai sudut tabrakan di p=0,79
                // (mock: memudar hilang 72%-86%).
                val travel = (p / 0.79f).coerceIn(0f, 1f)
                val alpha = when {
                    !animate -> 1f
                    p < 0.14f -> p / 0.14f
                    p < 0.72f -> 1f
                    p < 0.86f -> 1f - (p - 0.72f) / 0.14f
                    else -> 0f
                }
                if (alpha > 0f) {
                    val headA = startDistance +
                        travel * length / 2f
                    val headB = startDistance -
                        travel * length / 2f
                    drawLine(headA, 1f, paletteA, alpha)
                    drawLine(headB, -1f, paletteB, alpha)
                }
            } else {
                // Fase B: Versi 5 garis penuh mengalir
                // 15 detik, warna berputar 5 detik sekali
                // (mock), cahaya bernapas 2,5 detik.
                val elapsedB = elapsedMs - 10000f
                val offset = (elapsedB / 5000f) % 1f
                val breathe = 0.775f - 0.225f *
                    kotlin.math.cos(
                        2.0 * Math.PI * elapsedB / 2500.0
                    ).toFloat()
                val chunks = 96
                for (i in 0 until chunks) {
                    val from = length * i / chunks
                    val to = length * (i + 1) / chunks
                    val center = (i + 0.5f) / chunks
                    drawWrapped(
                        from, to,
                        paletteAt(paletteFull, center - offset, breathe)
                    )
                }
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
