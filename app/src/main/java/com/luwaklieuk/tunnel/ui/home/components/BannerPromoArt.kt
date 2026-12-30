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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
 * v0.3.43 (mock banner acak lambat banyak rumus
 * disetujui conk 2026-12-30): 12 posisi rumus
 * acak-acakan di mana saja di dalam banner (tidak
 * rapih beruntun, tidak masuk logo tengah, tidak
 * keluar banner; posisi sisi tengah hanya rumus
 * pendek), bergantian dari 48 rumus unik semuanya
 * berbeda, tidak ada teks yang sama tampil
 * bersamaan. Tiap rumus muncul membesar perlahan,
 * bertahan, lalu hilang memudar lambat siklus
 * 22-32 detik, sesudah hilang diganti rumus lain.
 * Logo diam, ring berputar (di pemanggil).
 */
@Composable
private fun ProfessorBannerFormulas(animate: Boolean) {
    // 48 rumus unik (mock): semua teks berbeda.
    val pool = listOf(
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
    // 12 posisi acak (pusat teks, fraksi lebar/tinggi
    // banner, ukuran font sp) sama seperti mock.
    val slots = listOf(
        Triple(0.18f, 0.09f, 12f), Triple(0.55f, 0.06f, 11f),
        Triple(0.83f, 0.13f, 12.5f), Triple(0.15f, 0.27f, 11f),
        Triple(0.86f, 0.24f, 11.5f), Triple(0.15f, 0.46f, 11f),
        Triple(0.86f, 0.50f, 11f), Triple(0.15f, 0.66f, 11.5f),
        Triple(0.86f, 0.63f, 11f), Triple(0.22f, 0.85f, 12f),
        Triple(0.50f, 0.93f, 11f), Triple(0.80f, 0.80f, 12.5f)
    )
    // Indeks awal tiap posisi: semua beda sisa bagi 12,
    // jadi pergantian +12 tiap siklus tidak pernah
    // menampilkan teks yang sama bersamaan. Posisi
    // sisi tengah (3,4,5,6,7,8) mulai dari rumus pendek.
    val startIndex = listOf(0, 10, 2, 3, 4, 13, 23, 5, 7, 20, 9, 6)
    // Durasi siklus lambat 22-32 detik + jeda acak
    // tetap per posisi (tidak serempak, mock).
    val durations = listOf(
        24f, 29f, 22f, 31f, 26f, 32f,
        23f, 28f, 30f, 25f, 27f, 22.5f
    )
    val offsets = listOf(
        3f, 17f, 8f, 21f, 12f, 26f,
        5f, 19f, 14f, 9f, 23f, 1f
    )
    val phaseState: State<Float> = if (animate) {
        val transition = rememberInfiniteTransition(
            label = "bannerProfesorAcak"
        )
        transition.animateFloat(
            initialValue = 0f, targetValue = 960f,
            animationSpec = infiniteRepeatable(
                animation = tween(960000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ), label = "bannerProfesorAcakPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 406.dp)) {
        slots.forEachIndexed { i, (fx, fy, size) ->
            // Siklus dibaca lewat derivedStateOf: teks
            // hanya recompose saat siklus berganti,
            // fase per frame dibaca di graphicsLayer.
            val cycleState = remember(i) {
                derivedStateOf {
                    ((phaseState.value + offsets[i]) /
                        durations[i]).toInt()
                }
            }
            val text = pool[
                (startIndex[i] + cycleState.value * 12) % pool.size
            ]
            Box(
                modifier = Modifier.matchParentSize()
                    .padding(horizontal = 4.dp),
                contentAlignment = androidx.compose.ui.BiasAlignment(
                    fx * 2f - 1f, fy * 2f - 1f
                )
            ) {
                androidx.compose.material3.Text(
                    text = text, color = Color.White,
                    fontSize = size.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        if (!animate) {
                            alpha = 0.85f
                            return@graphicsLayer
                        }
                        val elapsed = phaseState.value + offsets[i]
                        val t = (elapsed / durations[i]) -
                            (elapsed / durations[i]).toInt()
                        // Muncul membesar perlahan 0-24%
                        // siklus, bertahan, hilang memudar
                        // 68-100% (mock lambat).
                        alpha = when {
                            t < 0.24f -> t / 0.24f
                            t < 0.68f -> 1f - (t - 0.24f) * 0.23f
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
                            else -> 0.98f - (t - 0.68f) * 0.63f
                        }
                        scaleX = scale; scaleY = scale
                    }
                )
            }
        }
    }
}
