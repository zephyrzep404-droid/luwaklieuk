package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.logo.LuwakLogoData
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Header Home, sesuai gambar referensi:
 * logo luwak asli (drawable luwak_logo.png, dipotong dari logo
 * LUWAKLIEUK yang dikirim user — emblem kepala luwak geometris
 * cyan/pink), judul + subtitle dalam pill, status DISCONNECTED,
 * dan 3 ikon kanan: Share, Notifications, Tune. Ketiganya BEKERJA —
 * Share = lembar share Android (MainActivity), Notifications =
 * daftar notifikasi di dalam aplikasi + badge belum dibaca,
 * Tune = pindah ke tab Tools (MainActivity).
 *
 * Perbaikan dari tes APK di HP user:
 * - Ikon garis 3 (hamburger) di kiri membuka navigation drawer
 *   (semua mode pindah ke sana).
 * - Header jadi DUA baris: baris 1 logo + judul + 3 ikon, baris 2
 *   pill status rata kanan. Dulu satu baris: lebar konten melebihi
 *   layar HP (360dp) sehingga pill DISCONNECTED terpotong jadi
 *   "DISCONNECT ED" dan ikon-ikon terdesak keluar layar.
 * - Ikon-ikon 36dp (bukan IconButton 48dp) supaya baris 1 muat.
 * - Pill status maxLines=1 + softWrap=false: dijamin sebaris.
 */
@Composable
fun HomeHeader(
    state: HomeUiState,
    onMenuClick: () -> Unit,
    onShareClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onTuneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderIconButton(Icons.Filled.Menu, "Menu", onMenuClick)
            // Logo luwak asli dari user: emblem kepala luwak geometris.
            // Diambil dari LuwakLogoData (Base64) supaya logo yang sama
            // tampil di build lokal maupun di GitHub (lihat file itu).
            val logoBitmap = remember { LuwakLogoData.imageBitmap() }
            Image(
                bitmap = logoBitmap,
                contentDescription = "Logo Luwaklieuk",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Brush.linearGradient(listOf(LuwakTokens.Cyan, LuwakTokens.Pink)), RoundedCornerShape(10.dp))
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 8.dp)
            ) {
                Text(
                    "Luwaklieuk",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = LuwakTokens.White,
                    maxLines = 1
                )
                Text(
                    "Luwaklieuk Tunnel VPN",
                    fontSize = 11.sp,
                    color = LuwakTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(LuwakTokens.InnerCard, RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            HeaderIconButton(Icons.Filled.Share, "Share", onShareClick)
            HeaderIconButton(
                Icons.Filled.Notifications,
                "Notifications",
                onNotificationsClick,
                badgeCount = state.unreadNotifications
            )
            HeaderIconButton(Icons.Filled.Tune, "Settings", onTuneClick)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = state.statusText,
                color = if (state.isConnected) LuwakTokens.Cyan else LuwakTokens.Danger,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

/** Ikon header 36dp — IconButton bawaan Material3 memaksa 48dp
 * dan membuat baris header meluber di layar 360dp.
 * badgeCount > 0: lingkaran pink kecil dengan angka di pojok
 * kanan atas ikon (mis. notifikasi belum dibaca di Bell). */
@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = LuwakTokens.White, modifier = Modifier.size(22.dp))
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(LuwakTokens.Pink),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    color = LuwakTokens.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
