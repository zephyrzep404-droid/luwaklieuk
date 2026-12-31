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
 * v0.3.47 (mock banner stay timbul disetujui conk
 * 2026-12-31): rumus STAY, tidak gelombang sekali
 * tampil dan tidak pernah kosong total. 24 tegak
 * dominan acak keluar-masuk (kiri 7) + 8 miring
 * mepet kolom banner atas/bawah/kiri/kanan/sudut.
 * Tiap rumus siklus sendiri 9,5-13,5 dtk, fase
 * digeser rata: timbul kecil samar membesar
 * (skala 0,55 ke 1,15), penuh stay (1,15 ke 1,05),
 * mengecil hilang memudar (1,05 ke 0,68), jeda
 * per slot sambil diganti rumus lain dari 48 unik
 * (tanpa teks sama bersamaan, batas panjang
 * dijaga), timbul lagi. Posisi mock disesuaikan
 * geometri banner APK yang lebih sempit: sisi
 * didorong ke tepi, font diperkecil, teks di luar
 * logo/ring. Logo diam, ring berputar (pemanggil).
 * Animasi mati/di luar layar: semua tampil diam.
 */
private data class StaySlot(
    val fx: Float, val fy: Float, val size: Float,
    val maxLen: Int, val rotation: Float,
    val startIndex: Int, val duration: Float,
    val phase: Float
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

// 24 tegak + 8 miring mepet kolom (pusat fraksi,
// font sp, batas panjang, rotasi, indeks awal,
// durasi siklus dtk, fase awal).
private val BANNER_STAY_SLOTS = listOf(
    StaySlot(0.089f, 0.264f, 9.0f, 7, 0f, 37, 13.35f, 0.0047f), // kiri
    StaySlot(0.292f, 0.925f, 8.9f, 14, 0f, 9, 12.78f, 0.0401f), // bawah
    StaySlot(0.237f, 0.853f, 9.8f, 8, 0f, 7, 9.8f, 0.0506f), // bawah
    StaySlot(0.819f, 0.128f, 11.8f, 9, 0f, 19, 13.34f, 0.0947f), // atas
    StaySlot(0.104f, 0.782f, 10.3f, 7, 0f, 20, 12.1f, 0.1185f), // kiri
    StaySlot(0.122f, 0.507f, 9.0f, 7, 0f, 35, 9.69f, 0.1649f), // kiri
    StaySlot(0.452f, 0.196f, 10.7f, 12, 0f, 2, 12.74f, 0.179f), // atas
    StaySlot(0.266f, 0.065f, 11.2f, 7, 0f, 40, 10.1f, 0.2105f), // atas
    StaySlot(0.083f, 0.191f, 9.0f, 7, 0f, 27, 13.01f, 0.2456f), // kiri
    StaySlot(0.902f, 0.322f, 9.8f, 9, 0f, 46, 10.56f, 0.2919f), // kanan
    StaySlot(0.581f, 0.925f, 10.8f, 10, 0f, 14, 11.34f, 0.3049f), // bawah
    StaySlot(0.542f, 0.803f, 10.6f, 7, 0f, 0, 11.06f, 0.3493f), // bawah
    StaySlot(0.779f, 0.820f, 10.1f, 10, 0f, 47, 10.68f, 0.3804f), // bawah
    StaySlot(0.894f, 0.212f, 11.3f, 7, 0f, 24, 9.78f, 0.4104f), // kanan
    StaySlot(0.102f, 0.400f, 10.5f, 7, 0f, 38, 9.75f, 0.4318f), // kiri
    StaySlot(0.887f, 0.660f, 11.8f, 7, 0f, 29, 12.22f, 0.4735f), // kanan
    StaySlot(0.113f, 0.621f, 9.0f, 8, 0f, 30, 10.15f, 0.5065f), // kiri
    StaySlot(0.857f, 0.920f, 9.2f, 10, 0f, 6, 11.2f, 0.5223f), // bawah
    StaySlot(0.894f, 0.469f, 10.0f, 10, 0f, 44, 11.61f, 0.5651f), // kanan
    StaySlot(0.892f, 0.544f, 10.4f, 9, 0f, 36, 12.05f, 0.5822f), // kanan
    StaySlot(0.511f, 0.065f, 8.5f, 14, 0f, 10, 13.16f, 0.6181f), // atas
    StaySlot(0.088f, 0.706f, 8.9f, 9, 0f, 16, 10.54f, 0.6579f), // kiri
    StaySlot(0.224f, 0.152f, 11.2f, 12, 0f, 26, 11.98f, 0.6892f), // atas
    StaySlot(0.811f, 0.063f, 11.2f, 12, 0f, 17, 11.93f, 0.7147f), // atas
    StaySlot(0.119f, 0.078f, 10.4f, 7, 11f, 3, 11.78f, 0.7396f), // atas
    StaySlot(0.099f, 0.923f, 8.5f, 7, -14f, 4, 11.21f, 0.7701f), // bawah
    StaySlot(0.086f, 0.519f, 10.4f, 7, -14f, 12, 12.94f, 0.8183f), // kiri
    StaySlot(0.912f, 0.750f, 10.1f, 7, 11f, 13, 12.01f, 0.8504f), // kanan
    StaySlot(0.565f, 0.082f, 9.8f, 7, -11f, 21, 12.85f, 0.8727f), // atas
    StaySlot(0.815f, 0.919f, 9.5f, 7, -11f, 22, 10.8f, 0.8971f), // bawah
    StaySlot(0.088f, 0.350f, 10.1f, 7, 14f, 23, 12.11f, 0.9485f), // kiri
    StaySlot(0.921f, 0.411f, 8.5f, 7, 11f, 28, 10.27f, 0.961f), // kanan
)

@Composable
private fun ProfessorBannerFormulas(animate: Boolean) {
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(
            label = "bannerStay"
        )
        transition.animateFloat(
            initialValue = 0f, targetValue = 100000f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    100000000, easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ), label = "bannerStayPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    // Indeks rumus tiap slot; diganti saat slot masuk
    // jeda tak terlihat (c >= 0,82), tanpa duplikat.
    val indices = remember {
        mutableStateListOf<Int>().apply {
            addAll(BANNER_STAY_SLOTS.map { it.startIndex })
        }
    }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val rnd = Random(987654321L)
        val swapped = BooleanArray(BANNER_STAY_SLOTS.size)
        while (true) {
            val t = phaseState.value
            BANNER_STAY_SLOTS.forEachIndexed { i, slot ->
                val c = ((t / slot.duration) + slot.phase) % 1f
                if (c >= 0.82f && !swapped[i]) {
                    swapped[i] = true
                    val used = indices.toSet()
                    var pick = indices[i]
                    repeat(500) {
                        val candidate = rnd.nextInt(
                            PROFESSOR_FORMULA_POOL.size
                        )
                        if (candidate !in used &&
                            PROFESSOR_FORMULA_POOL[candidate]
                                .length <= slot.maxLen
                        ) {
                            pick = candidate
                            return@repeat
                        }
                    }
                    indices[i] = pick
                }
                if (c < 0.5f) swapped[i] = false
            }
            delay(200)
        }
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 406.dp)
    ) {
        BANNER_STAY_SLOTS.forEachIndexed { i, slot ->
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
                    text = PROFESSOR_FORMULA_POOL[indices[i]],
                    color = Color.White,
                    fontSize = slot.size.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = slot.rotation
                        if (!animate) {
                            alpha = 0.85f
                            return@graphicsLayer
                        }
                        val c = ((phaseState.value /
                            slot.duration) + slot.phase) % 1f
                        val a: Float
                        val scale: Float
                        when {
                            c < 0.18f -> {
                                val k = c / 0.18f
                                val e = 1f - (1f - k) * (1f - k)
                                a = e
                                scale = 0.55f + 0.60f * e
                            }
                            c < 0.55f -> {
                                val k = (c - 0.18f) / 0.37f
                                a = 1f
                                scale = 1.15f - 0.10f * k
                            }
                            c < 0.82f -> {
                                val k = (c - 0.55f) / 0.27f
                                val e = k * k
                                a = 1f - e
                                scale = 1.05f - 0.37f * e
                            }
                            else -> {
                                a = 0f
                                scale = 0.55f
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
