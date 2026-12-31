package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Splash screen Luwaklieuk v0.2.86 varian B: logo diam full, tiga ring emas berputar ritme 3 Hidup
 * emas tua antik persis (mata merah-biru, teks putih
 * melengkung "2026 © aconk&bhod team" di tengah,
 * background transparan bergradasi tanpa bayangan
 * kotak. Loading lingkaran FULL EMAS TUA ANTIK
 * berada DI DALAM teks putih melengkung, di celah
 * antara tepi emblem dan teks, mulai tepat dari
 * BAWAH logo, berjalan searah jarum jam 360 derajat,
 * bertemu lagi di bawah logo, lalu pemanggil
 * (MainActivity) otomatis masuk menu VPN.
 * Tanpa loading bar lurus, tanpa teks team terpisah
 * (sudah menyatu di logo). Background hitam pekat samar
 * merah-emas-biru cyan menyeimbangi logo.
 *
 * Logo memakai drawable luwak_logo yang sama dengan
 * header/drawer/launcher. Durasi tampil pemanggil
 * ~1.650ms; ring selesai ~1.400ms linear supaya
 * pertemuan di bawah terlihat sebelum masuk menu,
 * tidak ditahan lama seperti mock 3 detik.
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    // Progress linear 0f -> 1f: ujung loading berjalan
    // dengan kecepatan tetap dari bawah, mengitari logo,
    // dan bertemu lagi di bawah tepat di akhir.
    var p by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val durationMillis = 2000f
        var startMillis = -1L
        while (p < 1f) {
            withFrameMillis { frameMillis ->
                if (startMillis < 0L) startMillis = frameMillis
                p = ((frameMillis - startMillis) / durationMillis)
                    .coerceIn(0f, 1f)
            }
        }
    }
    val textAlpha = (p / 0.55f).coerceIn(0f, 1f)
    // v0.3.38: judul kecil dulu masuk membesar (0-55%),
    // lalu jeda diam sampai splash selesai.
    val titleScale = 0.55f + 0.45f * (p / 0.55f).coerceIn(0f, 1f)

    // Loading full emas tua antik nomor 4 saja,
    // menyesuaikan gambar PP, tanpa warna lain.
    val goldBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFF7A5518),
                Color(0xFFD8A94E),
                Color(0xFFE8CF9A),
                Color(0xFFA87C2E),
                Color(0xFFD8A94E),
                Color(0xFF7A5518)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF14060A)),
        contentAlignment = Alignment.Center
    ) {
        ProfessorBackdrop(showLogo = false)
        // Samar merah kiri atas, biru cyan kanan atas,
        // emas bawah — menyeimbangi warna logo.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-120).dp, y = (-120).dp)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFFBE1423).copy(alpha = 0.38f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 120.dp, y = (-120).dp)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFF0096BE).copy(alpha = 0.36f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 140.dp)
                .size(420.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFFBE872D).copy(alpha = 0.34f),
                            Color.Transparent
                        )
                    )
                )
        )

        // v0.3.38: 14 rumus putih tegak unik di tepi atas/bawah,
        // sebagian bertumpuk, tidak kena logo/judul.
        val splashFormulas = listOf(
            "E = mc\u00B2", "\u03C0 \u2248 3,14159", "\u222B f(x) dx",
            "F = m\u00B7a", "a\u00B2 + b\u00B2 = c\u00B2", "\u221A2 \u2248 1,414",
            "\u03BB = c/f", "PV = nRT", "sin\u00B2\u03B8 + cos\u00B2\u03B8 = 1",
            "e^(i\u03C0) + 1 = 0", "\u0394 = b\u00B2\u22124ac", "log\u2082 8 = 3",
            "\u03A3 n = n(n+1)/2", "\u221E"
        )
        splashFormulas.forEachIndexed { i, formula ->
            val topRow = i < 7
            Text(
                text = formula, color = Color.White.copy(alpha = 0.75f),
                fontSize = 13.sp, maxLines = 1, softWrap = false,
                modifier = Modifier
                    .align(if (topRow) Alignment.TopStart else Alignment.BottomStart)
                    .offset(
                        x = (12 + (i % 7) * 48).dp,
                        y = if (topRow) (18 + (i % 3) * 26).dp
                            else (-(18 + (i % 3) * 26)).dp
                    )
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // v0.2.84 mock splash A: panggung 372 diskala
            // 340dp. Koin A 238dp di tengah, ring emas
            // r133,5dp (jarak koin-ring +-14dp/sisi,
            // miring terdalam tidak nabrak), teks putih
            // melengkung DI LUAR ring sedikit pada
            // lingkaran r151,7dp, tanpa bayangan kotak.
            Box(
                modifier = Modifier.size(340.dp),
                contentAlignment = Alignment.Center
            ) {
                RingLogoArt(
                    stageSize = 340.dp,
                    logoSize = 219.dp,
                    ringRadii = listOf(117.dp, 126.dp, 135.dp),
                    variant = RingLogoVariant.B,
                    animate = coinAnimationsEnabled()
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 4.1.dp.toPx()
                    val radius = 140.8.dp.toPx()
                    val c = center
                    val topLeft = Offset(c.x - radius, c.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)
                    // Teks putih melengkung di luar ring:
                    // busur bawah kiri->kanan, huruf tegak
                    // mengikuti lengkung, tengah di bawah.
                    val textRadius = 160.8.dp.toPx()
                    val textPath = android.graphics.Path().apply {
                        addArc(
                            android.graphics.RectF(
                                c.x - textRadius, c.y - textRadius,
                                c.x + textRadius, c.y + textRadius
                            ), 180f, -180f
                        )
                    }
                    val paint = android.graphics.Paint().apply {
                        color = Color.White.toArgb()
                        textSize = 12.3.dp.toPx()
                        isAntiAlias = true
                        letterSpacing = 0.22f
                        typeface = android.graphics.Typeface.create(
                            android.graphics.Typeface.DEFAULT,
                            android.graphics.Typeface.NORMAL
                        )
                    }
                    val label = "2026 \u00A9 aconk&bhod team"
                    val measure = android.graphics.PathMeasure(textPath, false)
                    val hOffset = (measure.length -
                        paint.measureText(label)) / 2f
                    drawContext.canvas.nativeCanvas.drawTextOnPath(
                        label, textPath, hOffset, 0f, paint
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "LUWAKLIEUK",
                color = Color(0xFFD8A94E),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = textAlpha; scaleX = titleScale; scaleY = titleScale }
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "V P N   T U N N E L I N G",
                color = LuwakTokens.Cyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = textAlpha; scaleX = titleScale; scaleY = titleScale }
            )
        }
    }
}
