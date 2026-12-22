package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.config.JalurTerpilih
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Baris "JALUR TERPILIH" satu baris (0.1.109, mock
 * disetujui conk): label emas kecil, mode putih +
 * pemisah cyan + lapisan aktif, lencana TCP/UDP gradien
 * merah-cyan garis emas di kanan. Teks kepanjangan
 * dipotong titik-titik, lencana tidak ikut terpotong.
 * Murni tampilan; isinya dari jalurTerpilih() yang hanya
 * menyebut lapisan yang benar-benar akan jalan.
 */
@Composable
fun JalurTerpilihRow(
    jalur: JalurTerpilih,
    modifier: Modifier = Modifier
) {
    val layers = if (jalur.layersText.isBlank()) {
        ""
    } else {
        tr(jalur.layersText)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.Card,
                RoundedCornerShape(12.dp)
            )
            .goldCornerLines()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics {
                contentDescription = tr("JALUR TERPILIH") +
                    ": " + jalur.modeText +
                    (if (layers.isBlank()) "" else " › $layers") +
                    ", " + jalur.protocolBadge
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            tr("JALUR\nTERPILIH"),
            color = LuwakTokens.Gold,
            fontSize = 10.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            buildAnnotatedString {
                append(jalur.modeText)
                if (layers.isNotBlank()) {
                    withStyle(
                        SpanStyle(
                            color = LuwakTokens.Cyan,
                            fontWeight = FontWeight.Black
                        )
                    ) { append(" › ") }
                    withStyle(
                        SpanStyle(
                            color = if (jalur.engineReady) {
                                LuwakTokens.White
                            } else {
                                LuwakTokens.Danger
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    ) { append(layers) }
                }
            },
            color = LuwakTokens.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            // 0.2.17 teks kepotong: layers aktif terbaca
            // penuh membungkus, sama seperti Home.
            softWrap = true,
            modifier = Modifier.weight(1f)
        )
        Text(
            jalur.protocolBadge,
            color = LuwakTokens.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        if (jalur.protocolBadge == "UDP") {
                            listOf(
                                LuwakTokens.Cyan.copy(alpha = 0.55f),
                                LuwakTokens.Pink.copy(alpha = 0.75f)
                            )
                        } else {
                            listOf(
                                LuwakTokens.Pink.copy(alpha = 0.75f),
                                LuwakTokens.Cyan.copy(alpha = 0.55f)
                            )
                        }
                    ),
                    RoundedCornerShape(99.dp)
                )
                .border(
                    1.dp,
                    LuwakTokens.GoldSolid,
                    RoundedCornerShape(99.dp)
                )
                .padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}
