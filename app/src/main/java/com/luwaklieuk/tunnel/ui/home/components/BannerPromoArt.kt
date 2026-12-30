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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.luwaklieuk.tunnel.R
import kotlin.random.Random
import kotlinx.coroutines.delay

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
 * v0.2.81 (mock disetujui conk): latar banner bawaan
 * hitam pekat diam + warna merah, emas, biru cyan
 * samar-samar bergerak pelan di atasnya (tidak full
 * warna). Mengisi SELURUH kartu banner, termasuk
 * belakang panah lipat. Animasi hanya saat kartu
 * terlihat + animasi sistem hidup; selain itu warna
 * samar tampil diam. Fase dibaca di fase gambar
 * Canvas, isi banner tidak recompose per frame.
 */
@Composable
fun DefaultBannerBackground(modifier: Modifier = Modifier) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) = rememberVisibleModifier()
    val animate = animationsOn && visible
    val phaseState: State<Float> = if (animate) {
        val transition =
            rememberInfiniteTransition(label = "bannerWarnaSamar")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(11000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bannerWarnaSamarPhase"
        )
    } else {
        remember { mutableFloatStateOf(0.35f) }
    }
    Box(
        modifier = modifier
            .then(visibleModifier)
            .background(Color.Black)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val t = phaseState.value
            // Tiga gumpalan warna samar bergeser pelan
            // berlawanan arah di atas hitam pekat.
            fun blob(
                cx: Float, cy: Float, radius: Float,
                color: Color
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = Offset(cx, cy),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
            }
            val w = size.width
            val h = size.height
            val r = maxOf(w, h) * 0.55f
            blob(
                w * (0.12f + 0.30f * t),
                h * (0.15f + 0.25f * t), r,
                Color(0xFFDC1937).copy(alpha = 0.34f)
            )
            blob(
                w * (0.88f - 0.30f * t),
                h * (0.10f + 0.30f * t), r,
                Color(0xFF00BEEB).copy(alpha = 0.30f)
            )
            blob(
                w * (0.30f + 0.40f * t),
                h * (1.02f - 0.28f * t), r,
                Color(0xFFFFB419).copy(alpha = 0.27f)
            )
        }
    }
}

/**
 * v0.2.86 varian C disetujui conk: banner bawaan =
 * logo diam full, tiga ring berputar di tempat
 * ritme 3 Hidup (12/18 berlawanan/24 detik),
 * ring tengah aksen merah-cyan. TANPA warna
 * tambahan mata, TANPA bintang/kilau berjalan.
 * Panggung 282dp pas tengah kolom 312dp, jarak
 * atas-bawah kurang lebih 15dp. Tanpa pensil/teks
 * putih di banner; ketuk banner edit promo.
 */
@Composable
fun DefaultBannerLogoArt(modifier: Modifier = Modifier) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) = rememberVisibleModifier()
    val animate = animationsOn && visible
    BoxWithConstraints(
        modifier = modifier.then(visibleModifier).fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "Logo Luwaklieuk" },
        contentAlignment = Alignment.Center
    ) {
        val stageSize = if (maxWidth < 282.dp) maxWidth else 282.dp
        val logoSize = stageSize * 0.82f
        Box(
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = stageSize + 124.dp),
            contentAlignment = Alignment.Center
        ) {
            RingLogoArt(
                stageSize = stageSize,
                logoSize = logoSize,
                ringRadii = listOf(
                    stageSize * 0.424f, stageSize * 0.444f,
                    stageSize * 0.464f
                ),
                variant = RingLogoVariant.C,
                animate = animate
            )
            ProfessorBannerFormulas(animate = animate)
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
        // v0.2.82 (permintaan conk): hasil teks promo
        // HTML pengguna di tengah-tengah kolom banner,
        // horizontal dan vertikal. Tinggi minimum
        // memberi ruang tengah; promo panjang tetap
        // membesarkan kartu mengikuti isi.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * v0.3.46 (mock gelombang Bodhi kanan disetujui
 * conk 2026-12-31): 23 rumus tegak dominan acak-
 * acakan + 5 miring (2 di ruang kosong kanan,
 * tampil sebentar gelombang bergantian menimpa
 * tegak). Gelombang 21,5 detik: muncul satu-satu
 * makin banyak 0-8 dtk, penuh 8-10,5 dtk, hilang
 * satu-satu 10,5-18,5 dtk, kosong total jeda
 * tepat 3 dtk, ulang rumus/urutan acak berbeda
 * dari 48 rumus unik, tidak ada teks sama tampil
 * bersamaan. Posisi mock disesuaikan geometri
 * banner APK (lebih sempit dari panel mock):
 * sisi didorong ke tepi, font diperkecil, supaya
 * teks di luar logo/ring. Logo diam, ring
 * berputar (di pemanggil). Animasi mati/di luar
 * layar: tegak tampil diam, miring disembunyikan.
 */
private data class WaveSlot(
    val fx: Float, val fy: Float, val size: Float,
    val maxLen: Int, val rotation: Float,
    val startIndex: Int
)

private val PROFESSOR_FORMULA_POOL = listOf(
    "E = mc\u00B2", "\u03C0 \u2248 3,14159",
    "a\u00B2 + b\u00B2 = c\u00B2", "F = m\u00B7a",
    "\u03BB = c/f", "\u0394 = b\u00B2\u22124ac",
    "\u221A2 \u2248 1,414", "PV = nRT",
    "log\u2082 8 = 3", "e^(i\u03C0) + 1 = 0",
    "\u03A3 n = n(n+1)/2", "sin\u00B2\u03B8 + cos\u00B2\u03B8 = 1",
    "v = s/t", "P = F/A", "Q = m\u00B7c\u00B7\u0394T",
    "x = \u2212b/2a", "\u222B f(x) dx", "d/dx x\u00B2 = 2x",
    "lim x\u2192\u221E 1/x = 0", "\u03C6 \u2248 1,618",
    "W = F\u00B7s", "\u03C1 = m/V", "\u03A9 = V/I",
    "V = I\u00B7R", "p = m\u00B7v", "a = \u0394v/\u0394t",
    "T = 2\u03C0\u221A(L/g)", "E = h\u00B7f", "c = \u03BB\u00B7f",
    "A = \u03C0r\u00B2", "K = \u00BDmv\u00B2", "U = m\u00B7g\u00B7h",
    "\u03C4 = r\u00B7F", "n = c/v", "\u03B8 = s/r",
    "\u03C9 = 2\u03C0f", "\u03B1 = \u0394\u03C9/\u0394t",
    "\u03BC = F/N", "\u03C3 = F/A", "\u03B5 = \u0394L/L",
    "\u03B7 = W/Q", "\u03C7 = x\u0304 \u00B1 s", "P(A) = n/N",
    "C(n,r) = n!/r!(n\u2212r)!", "y = mx + c", "f(x) = x\u00B2",
    "g(x) = \u221Ax", "h(x) = 1/x"
)

// 23 tegak + 5 miring (pusat fraksi, font sp,
// batas panjang, rotasi, indeks awal mock).
private val BANNER_WAVE_SLOTS = listOf(
    WaveSlot(0.515f, 0.061f, 8.6f, 9, 0f, 36),
    WaveSlot(0.070f, 0.465f, 10.2f, 7, 0f, 38),
    WaveSlot(0.110f, 0.876f, 12.3f, 7, 0f, 33),
    WaveSlot(0.896f, 0.753f, 8.2f, 20, 0f, 43),
    WaveSlot(0.737f, 0.062f, 9.4f, 12, 0f, 2),
    WaveSlot(0.717f, 0.857f, 9.3f, 7, 0f, 22),
    WaveSlot(0.908f, 0.235f, 7.7f, 17, 0f, 11),
    WaveSlot(0.102f, 0.775f, 9.9f, 7, 0f, 40),
    WaveSlot(0.088f, 0.149f, 11.6f, 8, 0f, 30),
    WaveSlot(0.533f, 0.817f, 12.6f, 7, 0f, 20),
    WaveSlot(0.549f, 0.915f, 10.4f, 14, 0f, 9),
    WaveSlot(0.361f, 0.118f, 8.6f, 15, 0f, 18),
    WaveSlot(0.090f, 0.394f, 10.2f, 8, 0f, 39),
    WaveSlot(0.120f, 0.947f, 10.5f, 10, 0f, 14),
    WaveSlot(0.070f, 0.304f, 9.6f, 9, 0f, 25),
    WaveSlot(0.131f, 0.058f, 9.9f, 10, 0f, 6),
    WaveSlot(0.781f, 0.170f, 8.6f, 10, 0f, 5),
    WaveSlot(0.070f, 0.536f, 10.2f, 7, 0f, 13),
    WaveSlot(0.893f, 0.943f, 11.8f, 7, 0f, 35),
    WaveSlot(0.930f, 0.056f, 9.9f, 9, 0f, 46),
    WaveSlot(0.905f, 0.316f, 10.2f, 7, 0f, 21),
    WaveSlot(0.930f, 0.878f, 11.7f, 7, 0f, 24),
    WaveSlot(0.898f, 0.600f, 10.2f, 9, 0f, 31),
    // miring: 3 menimpa tegak + 2 ruang kosong kanan
    WaveSlot(0.096f, 0.266f, 10.5f, 11, -10f, 1),
    WaveSlot(0.158f, 0.741f, 8.4f, 7, 14f, 4),
    WaveSlot(0.930f, 0.797f, 9.4f, 7, 8f, 27),
    WaveSlot(0.930f, 0.429f, 10.2f, 10, -12f, 41),
    WaveSlot(0.930f, 0.151f, 10.2f, 7, 10f, 34)
)

@Composable
private fun ProfessorBannerFormulas(animate: Boolean) {
    val uprightCount = 23
    // Fase gelombang dibaca di graphicsLayer;
    // nomor gelombang menentukan rumus/urutan acak.
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(
            label = "bannerGelombang"
        )
        transition.animateFloat(
            initialValue = 0f, targetValue = 2150f,
            animationSpec = infiniteRepeatable(
                animation = tween(2150000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ), label = "bannerGelombangPhase"
        )
    } else {
        remember { mutableFloatStateOf(10f) }
    }
    val waveState = remember {
        derivedStateOf { (phaseState.value / 21.5f).toInt() }
    }
    // Rumus + urutan muncul/hilang per gelombang:
    // acak deterministik, tanpa teks sama bersamaan,
    // batas panjang tiap posisi dijaga.
    val plan = remember(waveState.value) {
        val wave = waveState.value
        if (!animate || wave == 0) {
            Triple(
                BANNER_WAVE_SLOTS.map { it.startIndex },
                (0 until uprightCount).toList(),
                (0 until uprightCount).toList()
            )
        } else {
            val rnd = Random(987654321L + wave * 7919L)
            val used = mutableSetOf<Int>()
            val indices = BANNER_WAVE_SLOTS.map { slot ->
                var pick = slot.startIndex
                repeat(500) {
                    val candidate = rnd.nextInt(
                        PROFESSOR_FORMULA_POOL.size
                    )
                    if (candidate !in used &&
                        PROFESSOR_FORMULA_POOL[candidate].length <=
                        slot.maxLen
                    ) {
                        pick = candidate
                        return@repeat
                    }
                }
                // Cadangan deterministik bila acak gagal.
                if (pick in used ||
                    PROFESSOR_FORMULA_POOL[pick].length > slot.maxLen
                ) {
                    pick = PROFESSOR_FORMULA_POOL.indices.first {
                        it !in used &&
                            PROFESSOR_FORMULA_POOL[it].length <=
                            slot.maxLen
                    }
                }
                used += pick
                pick
            }
            Triple(
                indices,
                (0 until uprightCount).shuffled(rnd),
                (0 until uprightCount).shuffled(rnd)
            )
        }
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 406.dp)
    ) {
        BANNER_WAVE_SLOTS.forEachIndexed { i, slot ->
            val tilted = slot.rotation != 0f
            Box(
                modifier = Modifier.matchParentSize()
                    .padding(horizontal = 4.dp)
                    .zIndex(if (tilted) 1f else 0f),
                contentAlignment =
                    androidx.compose.ui.BiasAlignment(
                        slot.fx * 2f - 1f, slot.fy * 2f - 1f
                    )
            ) {
                androidx.compose.material3.Text(
                    text = PROFESSOR_FORMULA_POOL[plan.first[i]],
                    color = Color.White,
                    fontSize = slot.size.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = slot.rotation
                        if (!animate) {
                            alpha = if (tilted) 0f else 0.85f
                            return@graphicsLayer
                        }
                        val wave = waveState.value
                        val t = phaseState.value - wave * 21.5f
                        val appear: Float
                        val disappear: Float
                        if (tilted) {
                            if (wave % 2 != 0) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            val k = i - uprightCount
                            appear = 6.2f + k * 0.7f
                            disappear = 10.8f + k * 0.7f
                        } else {
                            appear = plan.second.indexOf(i) *
                                (8f / uprightCount)
                            disappear = 10.5f +
                                plan.third.indexOf(i) *
                                (8f / uprightCount)
                        }
                        val a = minOf(
                            ((t - appear) / 0.8f).coerceIn(0f, 1f),
                            ((disappear - t) / 0.8f)
                                .coerceIn(0f, 1f)
                        )
                        alpha = a
                        val scale = 0.82f + 0.22f * a
                        scaleX = scale; scaleY = scale
                    }
                )
            }
        }
    }
}

/**
 * v0.3.46 (mock hacker penjelasan v4 disetujui
 * conk): semua kartu Beranda disembunyikan — teks
 * hijau hacker mengetik penjelasan Luwaklieuk
 * netral (10 mode tanpa status) dari kiri atas,
 * baris penuh ke kanan turun ke bawah, ritme
 * ketik beberapa baris lalu diam beberapa detik
 * (kelompok 4/6/5/7/8, diam 2,8/3,4/2,6/3,6
 * detik), kecepatan sama 20-56 ms/huruf, kursor
 * blok berkedip, baris lama meredup, sesudah
 * penuh jeda 2,6 detik lalu mengetik ulang.
 * Menggantikan overlay rumus profesor v0.3.45 di
 * area yang sama. Animasi hanya saat terlihat +
 * animasi sistem hidup; diam = teks penuh tampil.
 */
private val HACKER_LINES = listOf(
    "\$ luwaklieuk --tentang",
    "> Luwaklieuk: VPN tunneling Android",
    "> 10 mode dalam 1 aplikasi:",
    "> SSH Direct",
    "> SSH Websocket",
    "> SSH SSL/TLS SNI",
    "> SSH Payload",
    "> V2Ray VLESS / VMess",
    "> OpenVPN",
    "> WireGuard",
    "> Hysteria2",
    "> SlowDNS",
    "> Shadowsocks",
    "> pilih mode sesuai akun/server",
    "> atur server, port, dan akun",
    "> tekan CONNECT untuk mulai",
    "fitur: impor tempel / QR / file",
    "fitur: ekspor .lwk terkunci sandi",
    "fitur: kill switch anti bocor",
    "fitur: log mini ringkas jelas",
    "fitur: pengingat shalat 15+10 mnt",
    "fitur: suara cewek / cowok",
    "fitur: tema + banner profesor",
    "fitur: kartu Beranda bisa diatur",
    "> Android 7 ke atas, ARM 32/64-bit",
    "> status koneksi tampil di layar",
    "> trafik dan ping tampil ringkas",
    "2026 \u00A9 aconk&bhod team",
    "> siap: pilih mode, tekan CONNECT",
    "\$ _"
)

@Composable
fun HackerHomeEmptyText(
    modifier: Modifier = Modifier
) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) =
        rememberVisibleModifier()
    val animate = animationsOn && visible
    var doneCount by remember { mutableIntStateOf(0) }
    var charCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val pauses = mapOf(
            4 to 2800L, 10 to 3400L,
            15 to 2600L, 22 to 3600L
        )
        val rnd = Random(System.nanoTime())
        delay(450)
        while (true) {
            for (li in HACKER_LINES.indices) {
                val line = HACKER_LINES[li]
                for (ci in 1..line.length) {
                    charCount = ci
                    delay(20L + rnd.nextInt(37))
                }
                doneCount = li + 1
                charCount = 0
                val pause = pauses[li + 1]
                if (pause != null) delay(pause) else delay(70)
            }
            delay(2600)
            doneCount = 0
            charCount = 0
            delay(500)
        }
    }
    val cursorState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(
            label = "hackerCursor"
        )
        transition.animateFloat(
            initialValue = 1f, targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ), label = "hackerCursorAlpha"
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    val green = Color(0xFF2BFF6A)
    val shownDone = if (animate) doneCount else HACKER_LINES.size
    val text = buildAnnotatedString {
        for (i in 0 until shownDone) {
            val dim = i < shownDone - 6
            withStyle(
                SpanStyle(
                    color = if (dim) {
                        green.copy(alpha = 0.55f)
                    } else {
                        green
                    }
                )
            ) { append(HACKER_LINES[i]) }
            append("\n")
        }
        if (animate && doneCount < HACKER_LINES.size) {
            withStyle(SpanStyle(color = green)) {
                append(
                    HACKER_LINES[doneCount]
                        .take(charCount)
                )
            }
        }
        withStyle(
            SpanStyle(
                color = green.copy(
                    alpha = cursorState.value
                )
            )
        ) { append("\u2588") }
    }
    Box(modifier.then(visibleModifier)) {
        Canvas(Modifier.matchParentSize()) {
            var y = 0f
            val step = 5.dp.toPx()
            while (y < size.height) {
                drawLine(
                    color = green.copy(alpha = 0.045f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 2.dp.toPx()
                )
                y += step
            }
        }
        androidx.compose.material3.Text(
            text = text,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            style = TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = green.copy(alpha = 0.75f),
                    offset = Offset(0f, 0f),
                    blurRadius = 7f
                )
            ),
            modifier = Modifier.padding(horizontal = 6.dp)
                .clearAndSetSemantics {
                    contentDescription =
                        "Penjelasan Luwaklieuk"
                }
        )
    }
}
