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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.logo.LuwakLogoData
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Splash screen Luwaklieuk — tampil saat aplikasi pertama dibuka,
 * sebelum Home. Desain mengikuti mockup neon yang disetujui user
 * (2026-12-14): layar hitam pekat, emblem luwak di tengah di dalam
 * background merah menyala + biru cyan (sama seperti logo,
 * disetujui user 2026-12-15), teks "LUWAKLIEUK" DI BAWAH logo
 * (teks hanya di splash ini, logo launcher tanpa teks; bukan
 * melingkar seperti
 * desain lama), subjudul "V P N   T U N N E L I N G" berjarak,
 * dan "2026 © bhod team" di bawah.
 *
 * Logo memakai emblem existing dari LuwakLogoData (Base64 yang sama
 * dengan header/drawer) — tidak ada file biner baru. Cincin, glow,
 * dan titik-titik sirkuit kecil digambar dengan Canvas Compose.
 *
 * Durasi tampil ditentukan pemanggil (MainActivity, ~900ms);
 * animasi internal di sini (fade + scale emblem, cincin tergambar
 * memutar, teks menyusul fade) selesai dalam ~650ms supaya tidak
 * terpotong dan tidak menghalangi masuk Home.
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val logoBitmap = remember { LuwakLogoData.imageBitmap() }

    // Satu progress 0f -> 1f menggerakkan semua animasi splash.
    // Digambar per-frame dengan withFrameMillis (runtime Compose,
    // tanpa dependensi animation tambahan) + easing ease-out cubic,
    // selesai ~650ms — di dalam jatah tampil ~900ms dari pemanggil.
    var p by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val durationMillis = 650f
        var startMillis = -1L
        while (p < 1f) {
            withFrameMillis { frameMillis ->
                if (startMillis < 0L) startMillis = frameMillis
                val t = ((frameMillis - startMillis) / durationMillis)
                    .coerceIn(0f, 1f)
                val inv = 1f - t
                p = 1f - inv * inv * inv
            }
        }
    }
    // Teks muncul menyusul setelah cincin/logo mulai terbentuk.
    val textAlpha = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)

    // Sweep gradient mulai dari jam 3 searah jarum jam: pink di
    // kanan, cyan di kiri, kembali pink — sesuai mockup.
    // Merah menyala + biru cyan, sama seperti background logo.
    val splashRed = Color(0xFFFF2D2D)
    val ringBrush = remember {
        Brush.sweepGradient(
            listOf(splashRed, LuwakTokens.Cyan, splashRed)
        )
    }
    val textBrush = remember {
        Brush.horizontalGradient(listOf(LuwakTokens.Cyan, splashRed))
    }
    val splashBackground = remember {
        Brush.horizontalGradient(
            listOf(
                Color(0xFF4A0000),
                Color.Black,
                Color(0xFF003A4A)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(splashBackground),
        contentAlignment = Alignment.Center
    ) {
        // Glow radial lembut di belakang emblem: cyan dari kiri,
        // pink dari kanan (offset ke posisi emblem, di atas tengah).
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = (-100).dp, y = (-54).dp)
                .size(340.dp)
                .graphicsLayer { alpha = p }
                .background(
                    Brush.radialGradient(
                        listOf(splashRed.copy(alpha = 0.30f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = 100.dp, y = (-54).dp)
                .size(340.dp)
                .graphicsLayer { alpha = p }
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.SplashGlowCyan, Color.Transparent)
                    )
                )
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Emblem: logo existing di dalam cincin gradien Canvas.
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .graphicsLayer {
                        alpha = p
                        val scale = 0.92f + 0.08f * p
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val ringRadius = size.minDimension / 2f - 14.dp.toPx()
                    val ringTopLeft = Offset(
                        center.x - ringRadius,
                        center.y - ringRadius
                    )
                    val ringSize = Size(ringRadius * 2f, ringRadius * 2f)
                    val sweep = 360f * p

                    // Glow cincin: stroke lebar alpha rendah di bawah
                    // cincin utama.
                    drawArc(
                        brush = ringBrush,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringSize,
                        alpha = 0.18f,
                        style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Cincin utama gradien cyan <-> pink, tergambar
                    // memutar dari atas mengikuti progress.
                    drawArc(
                        brush = ringBrush,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Busur aksen tipis di dalam cincin (kesan sirkuit
                    // mockup), cyan dan pink berlawanan sisi.
                    val innerRadius = ringRadius - 12.dp.toPx()
                    val innerTopLeft = Offset(
                        center.x - innerRadius,
                        center.y - innerRadius
                    )
                    val innerSize = Size(innerRadius * 2f, innerRadius * 2f)
                    drawArc(
                        color = LuwakTokens.Cyan,
                        startAngle = 150f,
                        sweepAngle = 130f * p,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        alpha = 0.45f,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = splashRed,
                        startAngle = -30f,
                        sweepAngle = 130f * p,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        alpha = 0.45f,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Titik-titik kecil mengelilingi cincin, muncul
                    // berurutan mengikuti progress.
                    val dotCount = 24
                    for (i in 0 until dotCount) {
                        if (i.toFloat() / dotCount > p) break
                        val angleRad = (i * 360f / dotCount - 90f) *
                            PI.toFloat() / 180f
                        val dotRadius = ringRadius +
                            if (i % 2 == 0) 9.dp.toPx() else -9.dp.toPx()
                        drawCircle(
                            color = if (i % 2 == 0) {
                                LuwakTokens.Cyan
                            } else {
                                splashRed
                            },
                            radius = if (i % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx(),
                            center = Offset(
                                center.x + dotRadius * cos(angleRad),
                                center.y + dotRadius * sin(angleRad)
                            ),
                            alpha = 0.55f
                        )
                    }
                }
                Image(
                    bitmap = logoBitmap,
                    contentDescription = "Logo Luwaklieuk",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(216.dp)
                        .clip(CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "LUWAKLIEUK",
                style = TextStyle(
                    brush = textBrush,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = textAlpha }
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "V P N   T U N N E L I N G",
                style = TextStyle(
                    brush = textBrush,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { alpha = textAlpha * 0.9f }
            )
        }

        Text(
            text = "2026 © bhod team",
            color = LuwakTokens.Muted.copy(alpha = 0.75f),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .graphicsLayer { alpha = textAlpha }
        )
    }
}
