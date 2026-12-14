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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.logo.LuwakLogoData
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Header Home redesign 0.1.4 (mockup disetujui user):
 * hamburger kiri; logo luwak + "LUWAKLIEUK" + teks kecil
 * "VPN Tunneling" di bawahnya; kanan Share + titik tiga.
 * Menu titik tiga menampung fungsi lama yang tidak hilang:
 * Notifikasi (daftar Bell + jumlah belum dibaca) dan Tools
 * (dulu ikon Tune). Semua tombol bekerja — Share = lembar
 * share Android, Notifikasi = layar daftar notifikasi,
 * Tools = buka layar Tools (semua di MainActivity;
 * navigasi bawah sudah dihapus di 0.1.5).
 * Baris kedua: pill status (CONNECTED/CONNECTING/
 * DISCONNECTING/DISCONNECTED) rata kanan.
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
    var menuExpanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderIconButton(Icons.Filled.Menu, "Menu", onMenuClick)
            // Logo luwak asli dari user: emblem kepala luwak
            // geometris cyan/pink, dari LuwakLogoData (Base64)
            // supaya sama di build lokal maupun GitHub.
            val logoBitmap = remember { LuwakLogoData.imageBitmap() }
            Image(
                bitmap = logoBitmap,
                contentDescription = "Logo Luwaklieuk",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .border(2.dp, LuwakTokens.AccentGradient, CircleShape)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            ) {
                // Judul gradien cyan -> pink seperti mock neon
                // (sama dengan teks splash).
                Text(
                    "LUWAKLIEUK",
                    style = TextStyle(
                        brush = Brush.horizontalGradient(
                            listOf(LuwakTokens.Cyan, LuwakTokens.Pink)
                        ),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    "V P N   T U N N E L I N G",
                    fontSize = 12.sp,
                    color = LuwakTokens.Cyan,
                    maxLines = 1,
                    softWrap = false
                )
            }
            HeaderIconButton(Icons.Filled.Share, "Share", onShareClick)
            Box {
                HeaderIconButton(
                    Icons.Filled.MoreVert,
                    "Menu lainnya",
                    onClick = { menuExpanded = true },
                    badgeCount = state.unreadNotifications
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (state.unreadNotifications > 0) {
                                    "Notifikasi (${state.unreadNotifications} belum dibaca)"
                                } else {
                                    "Notifikasi"
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Notifications, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onNotificationsClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Tools") },
                        leadingIcon = {
                            Icon(Icons.Filled.Tune, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onTuneClick()
                        }
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            // Pill status terisi seperti mock (DISCONNECTED
            // pink + teks putih): CONNECTED cyan + teks
            // gelap, proses pink + teks putih.
            val pillBackground: Color = when (state.connectionState) {
                ConnectionState.CONNECTED -> LuwakTokens.Cyan
                ConnectionState.CONNECTING,
                ConnectionState.DISCONNECTING,
                ConnectionState.DISCONNECTED -> LuwakTokens.Pink
            }
            Text(
                text = state.statusText,
                color = if (state.connectionState == ConnectionState.CONNECTED) {
                    LuwakTokens.OnCyan
                } else {
                    LuwakTokens.OnPink
                },
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillBackground)
                    .border(
                        1.dp,
                        LuwakTokens.AccentGradient,
                        RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

/** Ikon header 36dp — IconButton bawaan Material3 memaksa 48dp
 * dan membuat baris header meluber di layar 360dp.
 * badgeCount > 0: lingkaran pink kecil dengan angka di pojok
 * kanan atas ikon (notifikasi belum dibaca). */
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
