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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
            ProfessorBannerFormulas(
                animate = animate,
                cardWidth = maxWidth + 22.dp,
                cardHeight = stageSize + 142.dp
            )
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
 * v0.3.49 (mock banner mepet kolom v2 disetujui
 * conk 2026-12-31): geometri kartu penuh di HP
 * conk 387x424dp (layar 411dp - padding Beranda
 * 24dp; tinggi isi 406dp + padding kartu 18dp).
 * Overlay rumus diperluas ke kartu penuh melewati
 * padding kartu 11dp/9dp (layout 0 ukuran, tidak
 * mengubah tinggi kartu) supaya rumus mepet/
 * nyentuh garis kolom, tidak masuk ring logo.
 * 24 slot utama renggang anti-kedip siklus
 * 57,4-74,9 dtk + hanya 2 rumus jarang di tiap
 * kolom kosong kanan/kiri tengah (slot 24-27,
 * siklus 108,9-124,4 dtk, tampil 42% siklus).
 * 48 rumus unik tanpa teks sama bersamaan.
 * Logo diam, ring berputar. Animasi mati/di luar
 * layar: semua tampil diam.
 */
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

// 24 utama + 4 jarang kanan/kiri (array sejajar:
// hemat dex lawan konstruktor per slot = diet).
private val SLOT_FX = floatArrayOf(0.8456f, 0.4173f, 0.9146f, 0.0862f, 0.0890f, 0.5068f, 0.6647f, 0.1512f, 0.4123f, 0.2811f, 0.7340f, 0.9163f, 0.9230f, 0.8898f, 0.0837f, 0.5640f, 0.8623f, 0.1253f, 0.8942f, 0.8882f, 0.1065f, 0.8969f, 0.1092f, 0.1184f, 0.0744f, 0.0728f, 0.9272f, 0.9203f)
private val SLOT_FY = floatArrayOf(0.9689f, 0.9719f, 0.8193f, 0.8865f, 0.0888f, 0.0281f, 0.9606f, 0.9727f, 0.9194f, 0.0448f, 0.0296f, 0.2633f, 0.4153f, 0.9233f, 0.7866f, 0.0756f, 0.0765f, 0.9255f, 0.7473f, 0.0451f, 0.2460f, 0.1345f, 0.0323f, 0.1531f, 0.3847f, 0.6329f, 0.3622f, 0.6345f)
private val SLOT_SIZE = floatArrayOf(10.9f, 9.7f, 9.7f, 9.7f, 9.7f, 8.5f, 10.8f, 8.8f, 10.2f, 11.2f, 9.4f, 9.7f, 9.7f, 10.8f, 9.7f, 7.8f, 8.4f, 11.2f, 9.7f, 10.2f, 9.7f, 8.7f, 8.4f, 9.7f, 8.4f, 9.1f, 8.5f, 8.4f)
private val SLOT_ROT = floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, -8.0f, 0.0f, 8.0f, 0.0f, 0.0f, 8.0f, 0.0f, 0.0f, 0.0f, 11.0f, 0.0f, 0.0f, 0.0f, 0.0f, 8.0f, 11.0f, 0.0f, 0.0f, 0.0f, 0.0f, -7.0f, 0.0f, 0.0f, 7.0f)
private val SLOT_DUR = floatArrayOf(67.6f, 62.0f, 67.8f, 60.8f, 74.9f, 68.3f, 73.1f, 67.5f, 68.9f, 74.3f, 67.7f, 64.4f, 57.4f, 62.7f, 63.2f, 62.2f, 58.4f, 61.8f, 73.6f, 59.8f, 62.3f, 73.4f, 70.6f, 60.6f, 124.4f, 108.9f, 118.7f, 112.7f)
private val SLOT_PHASE = floatArrayOf(0.375f, 0.292f, 0.167f, 0.625f, 0.917f, 0.458f, 0.583f, 0.500f, 0.208f, 0.542f, 0.792f, 0.833f, 0.750f, 0.042f, 0.333f, 0.708f, 0.958f, 0.000f, 0.417f, 0.875f, 0.250f, 0.667f, 0.125f, 0.083f, 0.020f, 0.520f, 0.270f, 0.770f)
private val SLOT_MAXLEN = intArrayOf(10, 11, 10, 10, 10, 13, 10, 12, 15, 10, 13, 10, 10, 10, 10, 23, 17, 11, 12, 10, 12, 13, 14, 15, 10, 10, 10, 10)
private val SLOT_START = intArrayOf(37, 39, 24, 20, 3, 14, 29, 36, 26, 40, 41, 38, 4, 35, 13, 43, 9, 30, 15, 0, 31, 44, 1, 2, 22, 34, 27, 21)

@Composable
private fun ProfessorBannerFormulas(
    animate: Boolean,
    cardWidth: Dp,
    cardHeight: Dp
) {
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(
            label = "bannerAntiKedip"
        )
        transition.animateFloat(
            initialValue = 0f, targetValue = 100000f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    100000000, easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ), label = "bannerAntiKedipPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    // Indeks rumus tiap slot; diganti saat slot masuk
    // jeda tak terlihat 4% (c >= 0,96), tanpa duplikat.
    val indices = remember {
        mutableStateListOf<Int>().apply {
            addAll(SLOT_START.toList())
        }
    }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val rnd = Random(987654321L)
        val swapped = BooleanArray(SLOT_FX.size)
        while (true) {
            val t = phaseState.value
            for (i in SLOT_FX.indices) {
                val c = ((t / SLOT_DUR[i]) +
                    SLOT_PHASE[i]) % 1f
                val swapAt = if (i >= 24) 0.42f else 0.96f
                if (c >= swapAt && !swapped[i]) {
                    swapped[i] = true
                    val used = indices.toSet()
                    var pick = indices[i]
                    repeat(500) {
                        val candidate = rnd.nextInt(
                            PROFESSOR_FORMULA_POOL.size
                        )
                        if (candidate !in used &&
                            PROFESSOR_FORMULA_POOL[candidate]
                                .length <= SLOT_MAXLEN[i]
                        ) {
                            pick = candidate
                            return@repeat
                        }
                    }
                    indices[i] = pick
                }
                if (c < (if (i >= 24) 0.05f else 0.5f)) {
                    swapped[i] = false
                }
            }
            delay(500)
        }
    }
    Box(
        Modifier.layout { measurable, _ ->
            val w = cardWidth.roundToPx()
            val h = cardHeight.roundToPx()
            val placeable = measurable.measure(
                Constraints.fixed(w, h)
            )
            layout(0, 0) {
                placeable.place(-w / 2, -h / 2)
            }
        }
    ) {
        for (i in SLOT_FX.indices) {
            val tilted = SLOT_ROT[i] != 0f
            // Titik tengah teks persis fraksi kartu mock
            // (BiasAlignment menggeser dari titik mock,
            // itu sebab rumus lama tidak mepet garis).
            Box(
                modifier = Modifier.matchParentSize()
                    .zIndex(if (tilted) 1f else 0f)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            Constraints(
                                maxWidth = constraints.maxWidth,
                                maxHeight = constraints.maxHeight
                            )
                        )
                        layout(
                            constraints.maxWidth,
                            constraints.maxHeight
                        ) {
                            placeable.place(
                                (SLOT_FX[i] *
                                    constraints.maxWidth -
                                    placeable.width / 2f)
                                    .toInt(),
                                (SLOT_FY[i] *
                                    constraints.maxHeight -
                                    placeable.height / 2f)
                                    .toInt()
                            )
                        }
                    }
            ) {
                androidx.compose.material3.Text(
                    text = PROFESSOR_FORMULA_POOL[indices[i]],
                    color = Color.White,
                    fontSize = SLOT_SIZE[i].sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = SLOT_ROT[i]
                        if (!animate) {
                            alpha = 0.85f
                            return@graphicsLayer
                        }
                        val raw = phaseState.value /
                            SLOT_DUR[i] + SLOT_PHASE[i]
                        val c = raw % 1f
                        // Mode bergantian tiap siklus:
                        // 0 kecil membesar, 1 besar mengecil.
                        val mode =
                            (raw.toInt() + i) % 2
                        fun smooth(k: Float): Float {
                            val t = k.coerceIn(0f, 1f)
                            return t * t * (3f - 2f * t)
                        }
                        val a: Float
                        val scale: Float
                        if (i >= 24) {
                            when {
                                c < 0.10f -> {
                                    val e = smooth(c / 0.10f)
                                    a = e
                                    scale = 0.72f + 0.30f * e
                                }
                                c < 0.32f -> {
                                    a = 1f; scale = 1.02f
                                }
                                c < 0.42f -> {
                                    val e = smooth(
                                        (c - 0.32f) / 0.10f
                                    )
                                    a = 1f - e
                                    scale = 1.02f - 0.26f * e
                                }
                                else -> {
                                    a = 0f; scale = 0.72f
                                }
                            }
                            alpha = a
                            scaleX = scale; scaleY = scale
                            return@graphicsLayer
                        }
                        when {
                            c < 0.18f -> {
                                val e = smooth(c / 0.18f)
                                a = e
                                scale = if (mode == 0) {
                                    0.62f + 0.48f * e
                                } else {
                                    1.24f - 0.16f * e
                                }
                            }
                            c < 0.78f -> {
                                val k = (c - 0.18f) / 0.60f
                                a = 1f
                                scale = if (mode == 0) {
                                    1.10f - 0.04f * k
                                } else {
                                    1.08f - 0.06f * k
                                }
                            }
                            c < 0.96f -> {
                                val e = smooth(
                                    (c - 0.78f) / 0.18f
                                )
                                a = 1f - e
                                scale = if (mode == 0) {
                                    1.06f - 0.28f * e
                                } else {
                                    1.02f - 0.30f * e
                                }
                            }
                            else -> {
                                a = 0f
                                scale = 0.72f
                            }
                        }
                        alpha = a
                        scaleX = scale; scaleY = scale
                    }
                )
            }
        }
    }
}

/**
 * v0.3.47 (mock hacker penjelasan v4 + revisi
 * shalat terlihat disetujui conk): semua kartu Beranda disembunyikan — teks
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
    "fitur: pengingat shalat 5 waktu",
    "  Subuh Dzuhur Ashar Magrib Isya",
    "  bunyi 15 + 10 menit sebelum",
    "  suara cewek / cowok bergantian",
    "fitur: impor tempel / QR / file",
    "fitur: ekspor .lwk terkunci sandi",
    "fitur: kill switch anti bocor",
    "fitur: log mini ringkas jelas",
    "fitur: tema + banner profesor",
    "fitur: kartu Beranda bisa diatur",
    "> pilih mode sesuai akun/server",
    "> atur server, port, dan akun",
    "> tekan CONNECT untuk mulai",
    "> Android 7 ke atas, ARM 32/64-bit",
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
            val shalat = i in 13..16
            withStyle(
                SpanStyle(
                    color = when {
                        shalat -> Color(0xFFA8FFC0)
                        dim -> green.copy(alpha = 0.55f)
                        else -> green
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
