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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.luwaklieuk.tunnel.R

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
 * v0.3.44 (mock banner dominan tegak disetujui conk
 * 2026-12-31): rumus biasa tidak miring DOMINAN —
 * 26 posisi tegak acak-acakan mendekati garis luar
 * logo dan garis banner/sudut, di luar logo (tidak
 * masuk/menghalangi logo+ring, perbaikan screenshot
 * v0.3.43). Yang miring hanya 4 posisi, jarang
 * muncul (siklus 52-68 detik, terlihat sebentar)
 * dan saat muncul menimpa rumus tegak di dekatnya.
 * Bergantian dari 48 rumus unik semuanya berbeda,
 * tidak ada teks yang sama tampil bersamaan
 * (pemilih indeks menghindari yang sedang tampil).
 * Rumus tegak muncul membesar lalu hilang memudar
 * lambat siklus 22-32 detik. Logo diam, ring
 * berputar (di pemanggil).
 */
private data class FormulaSlot(
    val fx: Float, val fy: Float, val size: Float,
    val maxLen: Int, val rotation: Float,
    val duration: Float, val offset: Float,
    val startIndex: Int
)

// 48 rumus unik (mock): semua teks berbeda, dipakai
// banner promosi dan Beranda kartu disembunyikan.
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
@Composable
private fun ProfessorBannerFormulas(animate: Boolean) {
    ProfessorFormulasOverlay(
        slots = BANNER_FORMULA_SLOTS,
        pool = PROFESSOR_FORMULA_POOL,
        animate = animate,
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 406.dp)
    )
}

/**
 * v0.3.45 (mock conk): Beranda semua kartu
 * disembunyikan — area kosong diisi rumus profesor
 * acak, 20 posisi tegak dominan + 3 miring jarang
 * menimpa tegak, bergantian dari 45 rumus unik.
 * Animasi hanya saat terlihat + animasi sistem hidup.
 */
@Composable
fun ProfessorHomeEmptyFormulas(
    modifier: Modifier = Modifier
) {
    val animationsOn = animationsEnabled()
    val (visibleModifier, visible) =
        rememberVisibleModifier()
    ProfessorFormulasOverlay(
        slots = HOME_EMPTY_FORMULA_SLOTS,
        pool = PROFESSOR_FORMULA_POOL.take(45),
        animate = animationsOn && visible,
        modifier = modifier.then(visibleModifier)
    )
}

// 26 posisi tegak + 4 miring banner (pusat teks fraksi
    // lebar/tinggi banner, font sp, batas panjang,
    // rotasi, durasi+offset detik, indeks awal).
    // Posisi mock disesuaikan geometri banner APK
    // (panggung 282dp, ring luar diameter 262dp di
    // tengah kotak 406dp): sisi tengah digeser ke
    // tepi supaya teks tidak masuk logo/ring.
private val BANNER_FORMULA_SLOTS = listOf(
        // tegak mendekati garis luar logo
        FormulaSlot(0.24f, 0.14f, 11.5f, 10, 0f, 24f, 3f, 5),
        FormulaSlot(0.42f, 0.07f, 14f, 15, 0f, 29f, 17f, 18),
        FormulaSlot(0.66f, 0.08f, 11.5f, 11, 0f, 22f, 8f, 1),
        FormulaSlot(0.79f, 0.11f, 14f, 10, 0f, 31f, 21f, 8),
        FormulaSlot(0.88f, 0.28f, 12.5f, 7, 0f, 26f, 12f, 3),
        FormulaSlot(0.94f, 0.42f, 9.5f, 6, 0f, 32f, 26f, 13),
        FormulaSlot(0.94f, 0.60f, 9.5f, 6, 0f, 23f, 5f, 23),
        FormulaSlot(0.74f, 0.89f, 13f, 12, 0f, 28f, 19f, 26),
        FormulaSlot(0.56f, 0.92f, 11.5f, 12, 0f, 30f, 14f, 17),
        FormulaSlot(0.34f, 0.92f, 14f, 14, 0f, 25f, 9f, 10),
        FormulaSlot(0.13f, 0.78f, 12.5f, 7, 0f, 27f, 23f, 20),
        FormulaSlot(0.06f, 0.50f, 9.5f, 6, 0f, 22.5f, 1f, 12),
        FormulaSlot(0.09f, 0.33f, 11f, 7, 0f, 29.5f, 15f, 16),
        // tegak mendekati garis banner dan sudut
        FormulaSlot(0.10f, 0.05f, 11f, 7, 0f, 26.5f, 7f, 0),
        FormulaSlot(0.27f, 0.04f, 11f, 12, 0f, 23.5f, 18f, 2),
        FormulaSlot(0.51f, 0.035f, 10.5f, 10, 0f, 30.5f, 11f, 6),
        FormulaSlot(0.90f, 0.05f, 11f, 8, 0f, 24.5f, 20f, 7),
        FormulaSlot(0.93f, 0.20f, 11f, 7, 0f, 28.5f, 4f, 21),
        FormulaSlot(0.945f, 0.53f, 9.5f, 6, 0f, 22f, 24f, 24),
        FormulaSlot(0.92f, 0.82f, 11f, 7, 0f, 31.5f, 13f, 27),
        FormulaSlot(0.81f, 0.95f, 11.5f, 10, 0f, 25.5f, 27f, 14),
        FormulaSlot(0.64f, 0.965f, 10.5f, 9, 0f, 27.5f, 6f, 19),
        FormulaSlot(0.20f, 0.965f, 10.5f, 10, 0f, 32f, 22f, 47),
        FormulaSlot(0.10f, 0.92f, 11f, 7, 0f, 23f, 16f, 29),
        FormulaSlot(0.07f, 0.68f, 11f, 7, 0f, 29f, 10f, 32),
        FormulaSlot(0.07f, 0.18f, 11f, 7, 0f, 26f, 25f, 35),
        // miring: sedikit, jarang, menimpa tegak
        FormulaSlot(0.30f, 0.10f, 11.5f, 10, -9f, 58f, 20f, 4),
        FormulaSlot(0.89f, 0.16f, 11f, 7, 8f, 64f, 40f, 22),
        FormulaSlot(0.70f, 0.95f, 11f, 9, -7f, 52f, 30f, 30),
        FormulaSlot(0.065f, 0.58f, 10f, 6, 10f, 68f, 50f, 38)
    )

// 20 posisi tegak acak + 3 miring jarang Beranda
// kosong (mock): tersebar di seluruh area kosong,
// miring menimpa tegak di dekatnya.
private val HOME_EMPTY_FORMULA_SLOTS = listOf(
        FormulaSlot(0.18f, 0.06f, 12f, 10, 0f, 24f, 2f, 0),
        FormulaSlot(0.55f, 0.04f, 13f, 15, 0f, 29f, 13f, 11),
        FormulaSlot(0.86f, 0.09f, 11.5f, 11, 0f, 22f, 7f, 1),
        FormulaSlot(0.08f, 0.20f, 11f, 8, 0f, 27f, 18f, 7),
        FormulaSlot(0.38f, 0.16f, 12.5f, 12, 0f, 31f, 5f, 2),
        FormulaSlot(0.72f, 0.22f, 11f, 10, 0f, 25f, 21f, 5),
        FormulaSlot(0.93f, 0.34f, 10.5f, 8, 0f, 30f, 10f, 8),
        FormulaSlot(0.16f, 0.38f, 13f, 12, 0f, 23f, 16f, 6),
        FormulaSlot(0.47f, 0.33f, 11.5f, 14, 0f, 28f, 3f, 9),
        FormulaSlot(0.80f, 0.47f, 12f, 10, 0f, 26f, 24f, 3),
        FormulaSlot(0.07f, 0.55f, 11f, 9, 0f, 32f, 8f, 16),
        FormulaSlot(0.33f, 0.52f, 12.5f, 12, 0f, 24.5f, 19f, 10),
        FormulaSlot(0.62f, 0.60f, 11f, 11, 0f, 29.5f, 6f, 17),
        FormulaSlot(0.90f, 0.68f, 12f, 9, 0f, 23.5f, 14f, 13),
        FormulaSlot(0.20f, 0.72f, 11.5f, 12, 0f, 27.5f, 22f, 20),
        FormulaSlot(0.52f, 0.78f, 13f, 14, 0f, 30.5f, 11f, 12),
        FormulaSlot(0.84f, 0.86f, 11f, 10, 0f, 25.5f, 4f, 14),
        FormulaSlot(0.12f, 0.90f, 12f, 11, 0f, 28.5f, 17f, 21),
        FormulaSlot(0.42f, 0.94f, 11.5f, 12, 0f, 22.5f, 9f, 18),
        FormulaSlot(0.70f, 0.96f, 10.5f, 10, 0f, 31.5f, 26f, 15),
        // miring: sedikit, jarang, menimpa tegak
        FormulaSlot(0.44f, 0.20f, 11.5f, 12, -8f, 58f, 25f, 4),
        FormulaSlot(0.76f, 0.52f, 11f, 9, 9f, 64f, 45f, 23),
        FormulaSlot(0.26f, 0.80f, 11f, 10, -6f, 52f, 35f, 19)
    )

@Composable
private fun ProfessorFormulasOverlay(
    slots: List<FormulaSlot>,
    pool: List<String>,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    // Indeks yang sedang tampil tiap posisi; awalnya
    // semua beda, pergantian menghindari yang tampil.
    val indices = remember {
        mutableStateListOf<Int>().apply {
            addAll(slots.map { it.startIndex })
        }
    }
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(
            label = "bannerProfesorTegak"
        )
        transition.animateFloat(
            initialValue = 0f, targetValue = 960f,
            animationSpec = infiniteRepeatable(
                animation = tween(960000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ), label = "bannerProfesorTegakPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    Box(modifier) {
        slots.forEachIndexed { i, slot ->
            val tilted = slot.rotation != 0f
            // Siklus dibaca lewat derivedStateOf: teks
            // hanya recompose saat siklus berganti,
            // fase per frame dibaca di graphicsLayer.
            val cycleState = remember(i) {
                derivedStateOf {
                    ((phaseState.value + slot.offset) /
                        slot.duration).toInt()
                }
            }
            val prevCycle = remember(i) {
                mutableIntStateOf(cycleState.value)
            }
            LaunchedEffect(cycleState.value) {
                if (!animate ||
                    cycleState.value == prevCycle.intValue
                ) {
                    return@LaunchedEffect
                }
                prevCycle.intValue = cycleState.value
                // Ganti rumus sesudah siklus selesai
                // (teks sudah memudar hilang): pilih
                // berikutnya yang muat dan tidak sedang
                // tampil di posisi lain.
                val current = indices[i]
                var next = current
                for (step in 1..pool.size) {
                    val candidate =
                        (current + step * 7) % pool.size
                    if (pool[candidate].length <= slot.maxLen &&
                        candidate !in indices
                    ) {
                        next = candidate
                        break
                    }
                }
                if (next != current) indices[i] = next
            }
            Box(
                modifier = Modifier.matchParentSize()
                    .padding(horizontal = 4.dp)
                    .zIndex(if (tilted) 1f else 0f),
                contentAlignment = androidx.compose.ui.BiasAlignment(
                    slot.fx * 2f - 1f, slot.fy * 2f - 1f
                )
            ) {
                androidx.compose.material3.Text(
                    text = pool[indices[i]],
                    color = Color.White,
                    fontSize = slot.size.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = slot.rotation
                        if (!animate) {
                            // Diam: tegak tampil, miring
                            // disembunyikan (jarang muncul).
                            alpha = if (tilted) 0f else 0.85f
                            return@graphicsLayer
                        }
                        val elapsed =
                            phaseState.value + slot.offset
                        val t = (elapsed / slot.duration) -
                            (elapsed / slot.duration).toInt()
                        if (tilted) {
                            // Jarang: hanya terlihat
                            // 55-80% siklus panjang.
                            alpha = when {
                                t < 0.55f -> 0f
                                t < 0.64f -> (t - 0.55f) / 0.09f
                                t < 0.72f -> 1f
                                t < 0.80f ->
                                    1f - (t - 0.72f) / 0.08f
                                else -> 0f
                            }
                            val scale = when {
                                t < 0.64f ->
                                    0.82f + (t - 0.55f) * 2.44f
                                t < 0.72f ->
                                    1.04f - (t - 0.64f) * 0.5f
                                else -> 0.86f
                            }
                            scaleX = scale; scaleY = scale
                        } else {
                            // Muncul membesar perlahan
                            // 0-24% siklus, bertahan,
                            // hilang memudar 68-100%.
                            alpha = when {
                                t < 0.24f -> t / 0.24f
                                t < 0.68f ->
                                    1f - (t - 0.24f) * 0.23f
                                t < 0.88f ->
                                    0.9f - (t - 0.68f) * 3.6f
                                else ->
                                    (0.18f - (t - 0.88f) * 1.5f)
                                        .coerceAtLeast(0f)
                            }
                            val scale = when {
                                t < 0.24f -> 0.78f + t * 1.25f
                                t < 0.42f ->
                                    1.08f - (t - 0.24f) * 0.44f
                                t < 0.68f ->
                                    1f - (t - 0.42f) * 0.08f
                                else ->
                                    0.98f - (t - 0.68f) * 0.63f
                            }
                            scaleX = scale; scaleY = scale
                        }
                    }
                )
            }
        }
    }
}
