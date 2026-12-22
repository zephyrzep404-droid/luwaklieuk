package com.luwaklieuk.tunnel.ui.config

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Buat + baca gambar QR (0.2.23). QR dibuat hitam di
 * atas putih polos supaya mudah dipindai kamera HP lain
 * dan gambar PNG-nya terbaca balik; tema aplikasi tidak
 * dipakai di kotak QR-nya sendiri.
 */
object QrBitmap {

    /** Bitmap QR, atau null bila isi terlalu besar. */
    fun make(content: String, sizePx: Int = 1024): Bitmap? =
        runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to
                    ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(
                content, BarcodeFormat.QR_CODE,
                sizePx, sizePx, hints
            )
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    pixels[y * sizePx + x] =
                        if (matrix[x, y]) Color.BLACK
                        else Color.WHITE
                }
            }
            Bitmap.createBitmap(
                pixels, sizePx, sizePx,
                Bitmap.Config.ARGB_8888
            )
        }.getOrNull()

    /**
     * Baca QR dari gambar pilihan user (PNG/JPG). Gambar
     * besar diperkecil dulu supaya tidak membebani RAM;
     * dicoba normal lalu terbalik (QR putih di latar
     * gelap). Null = tidak ada QR terbaca, dilaporkan
     * jujur oleh pemanggil.
     */
    fun decode(source: Bitmap): String? {
        val scaled = scaleDown(source, 2048)
        val width = scaled.width
        val height = scaled.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to
                listOf(BarcodeFormat.QR_CODE)
        )
        val luminance = RGBLuminanceSource(width, height, pixels)
        for (candidate in listOf(luminance, luminance.invert())) {
            val text = runCatching {
                MultiFormatReader().decode(
                    BinaryBitmap(HybridBinarizer(candidate)),
                    hints
                ).text
            }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
