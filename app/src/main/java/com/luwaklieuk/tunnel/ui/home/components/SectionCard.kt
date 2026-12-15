package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu standar Home. Semua kartu (Config, Mode, Log) memakai ini,
 * supaya bentuk, border, dan padding selalu sama.
 * [backgroundBrush]: kalau diisi, latar kartu memakai gradien itu
 * (cyan <-> pink membaur di dalam kartu) — kalau null, pakai warna
 * solid [background].
 */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    background: Color = LuwakTokens.Card,
    border: Color = LuwakTokens.CardBorder,
    backgroundBrush: Brush? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (backgroundBrush != null) {
                    Modifier.background(backgroundBrush, RoundedCornerShape(LuwakTokens.CardRadius))
                } else {
                    Modifier.background(background, RoundedCornerShape(LuwakTokens.CardRadius))
                }
            )
            .border(1.dp, border, RoundedCornerShape(LuwakTokens.CardRadius))
            .goldCornerLines()
            .padding(LuwakTokens.CardPadding)
    ) {
        Text(
            text = title,
            color = LuwakTokens.Cyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}
