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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Splash screen Luwaklieuk v0.2.82 (mock gabungan final
 * disetujui conk): logo mata merah-biru dengan teks putih
 * melengkung "2026 © aconk&bhod team" di tengah, loading
 * lingkaran FULL EMAS mulai tepat dari BAWAH logo,
 * berjalan mengitari logo searah jarum jam 360 derajat,
 * bertemu lagi di bawah logo, lalu pemanggil
 * (MainActivity) otomatis masuk menu VPN. Ada jarak
 * kecil antara pinggir logo dan lingkaran loading.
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
        val durationMillis = 1400f
        var startMillis = -1L
        while (p < 1f) {
            withFrameMillis { frameMillis ->
                if (startMillis < 0L) startMillis = frameMillis
                p = ((frameMillis - startMillis) / durationMillis)
                    .coerceIn(0f, 1f)
            }
        }
    }
    val textAlpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)

    // Loading full emas saja: gradasi emas tua-terang-muda,
    // tanpa warna lain mengitari logo (permintaan conk).
    val goldBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFF8A5A00),
                Color(0xFFFFD65C),
                Color(0xFFFFF3B0),
                Color(0xFFB97B00),
                Color(0xFFFFD65C),
                Color(0xFF8A5A00)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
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
                            Color(0xFFCD9114).copy(alpha = 0.34f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Logo 268dp di dalam ring 300dp: jarak kecil
            // antara pinggir logo dan lingkaran loading.
            Box(
                modifier = Modifier.size(300.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 7.dp.toPx()
                    val radius = size.minDimension / 2f - stroke
                    val topLeft = Offset(
                        size.width / 2f - radius,
                        size.height / 2f - radius
                    )
                    val arcSize = Size(radius * 2f, radius * 2f)
                    // Jalur samar emas penuh sebagai rel.
                    drawArc(
                        color = Color(0xFFFFCD50)
                            .copy(alpha = 0.16f),
                        startAngle = 90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = stroke, cap = StrokeCap.Round
                        )
                    )
                    // Glow emas di bawah garis utama.
                    drawArc(
                        brush = goldBrush,
                        startAngle = 90f,
                        sweepAngle = 360f * p,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        alpha = 0.35f,
                        style = Stroke(
                            width = stroke * 2.2f,
                            cap = StrokeCap.Round
                        )
                    )
                    // Garis loading: mulai dari bawah
                    // (90 derajat), searah jarum jam,
                    // bertemu lagi di bawah di p=1.
                    drawArc(
                        brush = goldBrush,
                        startAngle = 90f,
                        sweepAngle = 360f * p,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = stroke, cap = StrokeCap.Round
                        )
                    )
                }
                Image(
                    painter = painterResource(R.drawable.luwak_logo),
                    contentDescription = "Logo Luwaklieuk",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(268.dp)
                        .clip(CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "LUWAKLIEUK",
                color = Color(0xFFFFD65C),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = textAlpha }
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "V P N   T U N N E L I N G",
                color = LuwakTokens.Cyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = textAlpha }
            )
        }
    }
}
