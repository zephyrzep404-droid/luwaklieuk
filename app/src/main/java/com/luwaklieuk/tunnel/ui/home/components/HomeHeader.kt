package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Header Home: hamburger kiri (drawer garis tiga berisi
 * mode + TENTANG sejak 0.2.31), logo luwak, judul
 * LUWAKLIEUK emas + subjudul VPN TUNNELING cyan.
 *
 * Ikon Share + titik tiga kanan disembunyikan atas
 * permintaan conk sejak 0.1.65; kode matinya (flag
 * SHOW_HEADER_ACTIONS + menu + callback share/salin
 * ringkasan) dihapus 0.2.37 (sisa audit 42) supaya
 * header kanan tidak lagi menyisakan jalur mati.
 * v0.3.31 (mock conk): status kecil di pojok kanan
 * atas header (slot trailing), tombol CONNECT lama
 * pindah ke bawah Beranda di atas menu bawah.
 */
@Composable
fun HomeHeader(
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeaderIconButton(LuwakIcons.Menu, "Menu", onMenuClick)
        // Logo luwak asli dari user: drawable luwak_logo.
        Image(
            painter = androidx.compose.ui.res.painterResource(
                R.drawable.luwak_logo
            ),
            contentDescription = "Logo Luwaklieuk",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .border(2.dp, LuwakTokens.AccentGradient, CircleShape)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
        ) {
            // Judul emas di semua halaman; aksen merah-cyan
            // di border logo + subjudul cyan.
            Text(
                "LUWAKLIEUK",
                style = TextStyle(
                    color = LuwakTokens.Gold,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                ),
                maxLines = 1,
                softWrap = false
            )
            Text(
                "V P N   T U N N E L I N G",
                fontSize = 9.sp,
                color = LuwakTokens.Cyan,
                maxLines = 1,
                softWrap = false
            )
        }
        trailing()
    }
}

/** Ikon header: area ketuk 48dp (point 14 Batch 3; audit v0.2.32 dulu
 * 36dp terlalu kecil); ikon visual tetap 22dp. */
@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = LuwakTokens.White,
            modifier = Modifier.size(22.dp)
        )
    }
}
