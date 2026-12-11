package com.luwaklieuk.tunnel.ui.home.components

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.logo.LuwakLogoData
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlin.math.PI

/**
 * Splash screen Luwaklieuk — tampil saat aplikasi pertama
 * dibuka, sebelum Home (seperti splash HTTP Custom):
 * layar hitam, logo luwak asli di tengah, tulisan
 * "LUWAKLIEUK" huruf kapital geometris putih melingkari
 * logo ("LUWAK" melengkung di atas, "LIEUK" melengkung
 * di bawah, seperti mockup yang disetujui user).
 * Logo diambil dari LuwakLogoData (Base64 yang sama dengan
 * header), tanpa file PNG baru.
 *
 * Teks melingkar digambar dengan nativeCanvas.drawTextOnPath
 * di atas busur lingkaran:
 * - Busur atas: dari kiri (180°) searah jarum jam lewat atas
 *   ke kanan — huruf tegak, terbaca kiri-ke-kanan.
 * - Busur bawah: dari kiri (180°) berlawanan jarum jam lewat
 *   bawah ke kanan — supaya huruf tetap tegak dan terbaca
 *   kiri-ke-kanan (bukan terbalik).
 * Teks dipusatkan di tengah busur (Align.CENTER + hOffset
 * setengah panjang busur).
 *
 * Revisi warna 2026-12-12: merah + cyan dibaur ke splash juga —
 * glow radial lembut cyan dari kiri dan pink/merah dari kanan di
 * belakang logo, plus cincin gradien samar (cyan <-> pink)
 * melingkari logo di antara logo dan teks. Logo + teks melingkar
 * tetap jelas: glow/cincin di belakang, alpha rendah.
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val logoBitmap = remember { LuwakLogoData.imageBitmap() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Glow radial di belakang logo: cyan dari kiri, pink dari kanan.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(300.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.SplashGlowCyan, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(300.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.SplashGlowPink, Color.Transparent)
                    )
                )
        )
        Canvas(modifier = Modifier.size(340.dp)) {
            val radius = size.minDimension / 2f - 44.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            val rect = RectF(
                center.x - radius, center.y - radius,
                center.x + radius, center.y + radius
            )
            val topPath = Path().apply { addArc(rect, 180f, 180f) }
            val bottomPath = Path().apply { addArc(rect, 180f, -180f) }
            val arcLen = (PI * radius).toFloat()
            // drawIntoCanvas memakai lambda BERPARAMETER (Canvas) -> Unit,
            // BUKAN receiver lambda — jadi canvas harus disebut eksplisit
            // (bentuk receiver `nativeCanvas` saja tidak resolve).
            drawIntoCanvas { canvas ->
                val paint = Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 32.sp.toPx()
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                    isAntiAlias = true
                    letterSpacing = 0.25f
                }
                canvas.nativeCanvas.drawTextOnPath("LUWAK", topPath, arcLen / 2f, 0f, paint)
                canvas.nativeCanvas.drawTextOnPath("LIEUK", bottomPath, arcLen / 2f, 0f, paint)
            }
        }
        // Cincin gradien samar (cyan <-> pink) melingkari logo,
        // di antara logo (160dp) dan teks melingkar (252dp).
        Box(
            modifier = Modifier
                .size(196.dp)
                .border(2.dp, LuwakTokens.SplashRingGradient, CircleShape)
        )
        Image(
            bitmap = logoBitmap,
            contentDescription = "Logo Luwaklieuk",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(160.dp)
                .clip(CircleShape)
        )
    }
}
