package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.theme.ResolvedTheme

/**
 * Latar tema profesor v0.3.37 (mock v5 disetujui conk):
 * dasar merah-emas, cyan samar aurora, logo Luwaklieuk
 * besar samar FULL pas tidak kepotong (78% lebar layar),
 * rumus fisika/matematika samar di tepi saja tidak ramai
 * dan tidak menghalangi menu. Tanpa cipratan/gelembung.
 * Dipakai di belakang Scaffold (semua menu + menu bawah),
 * drawer, dan splash.
 */
@Composable
fun ProfessorBackdrop(modifier: Modifier = Modifier, showLogo: Boolean = true) {
    val dark = LuwakTokens.resolved == ResolvedTheme.DARK
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val logoSize = maxWidth * 0.78f
        // Aurora cyan samar kanan bawah + merah kiri atas.
        Box(
            Modifier.align(Alignment.TopStart).size(380.dp)
                .background(Brush.radialGradient(listOf(LuwakTokens.NebulaPink, Color.Transparent)))
        )
        Box(
            Modifier.align(Alignment.BottomEnd).size(380.dp)
                .background(Brush.radialGradient(listOf(LuwakTokens.NebulaCyan, Color.Transparent)))
        )
        // Logo background full pas, tidak kepotong sisi.
        // v0.3.50: splash memakai showLogo=false supaya
        // tidak ada logo bayangan di belakang ring.
        if (showLogo) Image(
            painter = painterResource(R.drawable.luwak_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = if (dark) 0.10f else 0.06f,
            modifier = Modifier.align(Alignment.Center)
                .size(logoSize).clip(CircleShape)
        )
        // Rumus profesor samar di tepi latar saja.
        val gold = LuwakTokens.Gold.copy(alpha = if (dark) 0.16f else 0.20f)
        val cyan = LuwakTokens.Cyan.copy(alpha = if (dark) 0.13f else 0.18f)
        val formulas = listOf(
            Triple("E = mc²", 10, 70), Triple("π ≈ 3,14159", 250, 46),
            Triple("∫ f(x) dx", 14, 300), Triple("F = m · a", 272, 330),
            Triple("a² + b² = c²", 8, 540), Triple("√2 ≈ 1,414", 258, 580),
            Triple("λ = c / f", 16, 760), Triple("PV = nRT", 280, 800)
        )
        formulas.forEachIndexed { i, (text, x, y) ->
            Text(
                text = text,
                color = if (i % 2 == 0) gold else cyan,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                maxLines = 1, softWrap = false,
                modifier = if (x > 200) {
                    Modifier.align(Alignment.TopEnd)
                        .offset(x = (-10).dp, y = y.dp)
                } else {
                    Modifier.offset(x = x.dp, y = y.dp)
                }
            )
        }
    }
}

@Composable
fun NebulaBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    LuwakTokens.Background,
                    LuwakTokens.CardTintPink,
                    LuwakTokens.Background
                )
            )
        )
    ) {
        ProfessorBackdrop()
        content()
    }
}
