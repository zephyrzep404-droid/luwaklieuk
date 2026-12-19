package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Garis emas tipis di ujung kiri atas + kanan bawah kartu
 * (0.1.63, mock user): dua garis saja, tidak putus-putus,
 * mengikuti lekukan sudut kartu, dan ujung akhir garisnya
 * MEMUDAR (gradien radial dari sudut: emas penuh di sudut,
 * transparan di ujung garis). Dipakai semua kartu Home,
 * tiap baris teks drawer garis tiga, dan sejak 0.1.65
 * kartu halaman Ekspor/Lisensi/Kritik & Saran/Daftar
 * Server/editor manual/Utilitas.
 *
 * Digambar sesudah isi (drawWithContent) supaya garis selalu
 * terlihat di atas latar/border kartu; murni dekorasi, tidak
 * mengubah ukuran, urutan, atau sentuhan.
 */
fun Modifier.goldCornerLines(
    cornerRadius: Dp = LuwakTokens.CardRadius
): Modifier = drawWithContent {
    drawContent()
    val strokeWidth = 1.6.dp.toPx()
    val inset = strokeWidth / 2f
    val radius = cornerRadius.toPx().coerceAtMost(
        minOf(size.width, size.height) / 2f
    )
    // Panjang garis dari sudut (0.2.2, tanda garis
    // panjang conk): lengan horizontal memanjang
    // +-84% lebar kartu, lengan vertikal tetap
    // 78dp; ujung memudar gradien, bukan bingkai
    // keliling, dibatasi ukuran kartu.
    val lengthX = (size.width * 0.84f)
        .coerceAtLeast(radius + 8.dp.toPx())
    val lengthY = minOf(78.dp.toPx(), size.height * 0.95f)
        .coerceAtLeast(radius + 8.dp.toPx())
    val length = lengthX
    val gold = LuwakTokens.Gold
    val fadeStops = arrayOf(
        0f to gold,
        0.72f to gold.copy(alpha = 0.85f),
        1f to Color.Transparent
    )

    // Ujung kiri atas: dari ujung atas memudar ke sudut,
    // lalu turun sisi kiri memudar di ujung bawah garis.
    val arcRadius = radius - inset
    val topLeft = Path().apply {
        moveTo(lengthX, inset)
        lineTo(radius, inset)
        arcTo(
            rect = Rect(
                left = inset,
                top = inset,
                right = inset + 2f * arcRadius,
                bottom = inset + 2f * arcRadius
            ),
            startAngleDegrees = -90f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false
        )
        lineTo(inset, lengthY)
    }
    drawPath(
        path = topLeft,
        brush = Brush.radialGradient(
            colorStops = fadeStops,
            center = Offset.Zero,
            radius = length
        ),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    // Ujung kanan bawah: kebalikannya, emas penuh di sudut
    // kanan bawah, memudar ke ujung garis di bawah dan kanan.
    val bottomRight = Path().apply {
        moveTo(size.width - lengthX, size.height - inset)
        lineTo(size.width - radius, size.height - inset)
        arcTo(
            rect = Rect(
                left = size.width - inset - 2f * arcRadius,
                top = size.height - inset - 2f * arcRadius,
                right = size.width - inset,
                bottom = size.height - inset
            ),
            startAngleDegrees = 90f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false
        )
        lineTo(size.width - inset, size.height - lengthY)
    }
    drawPath(
        path = bottomRight,
        brush = Brush.radialGradient(
            colorStops = fadeStops,
            center = Offset(size.width, size.height),
            radius = length
        ),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
