package com.luwaklieuk.tunnel.ui.home.components

import android.graphics.Paint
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
import kotlin.math.cos
import kotlin.math.sin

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
 * Teks melingkar digambar HURUF SATU PER SATU (bukan
 * drawTextOnPath): sudut tiap huruf dihitung sendiri, canvas
 * diputar, lalu huruf digambar terpusat di titik lingkaran.
 * Cara lama (drawTextOnPath + Align.CENTER + letterSpacing)
 * rusak di HP user pada tes 2026-12-12: huruf menumpuk dan
 * tumpang tindih di sisi kanan. Cara per-huruf ini
 * deterministik di semua versi Android.
 * - Busur atas "LUWAK": huruf tengah (W) tepat di atas,
 *   langkah sudut 26° — terbaca kiri-ke-kanan, puncak huruf
 *   menghadap keluar.
 * - Busur bawah "LIEUK": huruf tengah (E) tepat di bawah,
 *   langkah sudut 26° — terbaca kiri-ke-kanan, puncak huruf
 *   menghadap ke tengah (tegak, tidak terbalik).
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
                }
                // Baseline digeser supaya huruf terpusat vertikal
                // tepat di garis lingkaran.
                val metrics = paint.fontMetrics
                val baselineShift = -(metrics.ascent + metrics.descent) / 2f
                val native = canvas.nativeCanvas

                // Gambar satu kata melengkung, huruf per huruf.
                // topArc=true: kata di busur atas, puncak huruf
                // menghadap keluar. topArc=false: kata di busur
                // bawah, puncak huruf menghadap ke tengah supaya
                // tetap tegak dan terbaca kiri-ke-kanan.
                fun drawArcWord(word: String, topArc: Boolean) {
                    val stepDeg = 26f
                    val mid = (word.length - 1) / 2f
                    word.forEachIndexed { index, letter ->
                        // Sudut dari titik tengah busur (atas/bawah),
                        // positif = searah jarum jam (ke kanan).
                        val angleDeg = (index - mid) * stepDeg
                        val angleRad = angleDeg * PI.toFloat() / 180f
                        val x = center.x + radius * sin(angleRad)
                        val y = if (topArc) {
                            center.y - radius * cos(angleRad)
                        } else {
                            center.y + radius * cos(angleRad)
                        }
                        native.save()
                        native.translate(x, y)
                        native.rotate(if (topArc) angleDeg else -angleDeg)
                        native.drawText(letter.toString(), 0f, baselineShift, paint)
                        native.restore()
                    }
                }
                drawArcWord("LUWAK", topArc = true)
                drawArcWord("LIEUK", topArc = false)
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
