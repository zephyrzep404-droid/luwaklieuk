package com.luwaklieuk.tunnel.ui.home.components

import com.luwaklieuk.tunnel.ui.i18n.tr

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Header Home redesign 0.1.4 (mockup disetujui user):
 * hamburger kiri; logo luwak + "LUWAKLIEUK" + teks kecil
 * "VPN Tunneling" di bawahnya; kanan Share + titik tiga.
 * Menu titik tiga menampung Bagikan aman, Salin
 * ringkasan, Hapus log (0.1.58; halaman Notifikasi yatim
 * dihapus total 0.1.67). Share = lembar share Android
 * (MainActivity; navigasi bawah dihapus di 0.1.5).
 * Pill status TIDAK lagi di header (0.1.40): pindah ke
 * StatusConnectRow di bawah header, sejajar sama besar
 * dengan tombol CONNECT.
 *
 * 0.1.65: ikon Share + titik tiga DISEMBUNYIKAN sementara
 * atas permintaan user — logika share/menu utuh di bawah
 * [SHOW_HEADER_ACTIONS], tinggal ubah jadi true untuk
 * menampilkan lagi.
 */
private const val SHOW_HEADER_ACTIONS = false
@Composable
fun HomeHeader(
    state: HomeUiState,
    onMenuClick: () -> Unit,
    onShareClick: () -> Unit,
    onCopySummaryClick: () -> Unit,
    onClearLogsClick: () -> Unit,
    // 0.1.86 (B1->C1, mock disetujui conk): Mode
    // Tunneling pindah dari drawer ke tombol kanan
    // atas Home ini; ketuk membuka panel 12 chip yang
    // sama di bawah header (HomeScreen).
    modeExpanded: Boolean = false,
    onModeButtonClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderIconButton(LuwakIcons.Menu, "Menu", onMenuClick)
            // Logo luwak asli dari user: drawable
            // luwak_logo (0.1.67; dulu Base64 dex yang
            // isinya PNG identik — satu salinan saja).
            Image(
                painter = painterResource(R.drawable.luwak_logo),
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
                // Judul emas (0.1.79, aturan judul emas di
                // semua halaman); aksen merah-cyan tetap di
                // border logo + subjudul cyan di bawah.
                Text(
                    "LUWAKLIEUK",
                    style = TextStyle(
                        color = LuwakTokens.Gold,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    "V P N   T U N N E L I N G",
                    fontSize = 10.sp,
                    color = LuwakTokens.Cyan,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Column(
                modifier = Modifier
                    .width(102.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LuwakTokens.ConnectGradient)
                    .border(
                        1.dp, LuwakTokens.Gold,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(onClick = onModeButtonClick)
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    tr("MODE TUNNELING") +
                        if (modeExpanded) " \u25b4" else " \u25be",
                    color = LuwakTokens.Gold,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    state.selectedMode.label,
                    color = LuwakTokens.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (SHOW_HEADER_ACTIONS) {
                HeaderIconButton(LuwakIcons.Share, "Share", onShareClick)
                Box {
                    HeaderIconButton(
                        LuwakIcons.MoreVert,
                        "Menu lainnya",
                        onClick = { menuExpanded = true },
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        // Titik tiga 0.1.58 (mock disetujui):
                        // isi Bagikan aman, Salin ringkasan,
                        // Hapus log. Tools tetap di drawer.
                        DropdownMenuItem(
                            text = { Text(tr("Bagikan konfig (tanpa password)")) },
                            leadingIcon = {
                                Icon(LuwakIcons.Share, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onShareClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Salin ringkasan")) },
                            leadingIcon = {
                                Icon(LuwakIcons.ContentPaste, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onCopySummaryClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Hapus log aktivitas")) },
                            leadingIcon = {
                                Icon(LuwakIcons.Delete, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onClearLogsClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Ikon header 36dp — IconButton bawaan Material3 memaksa 48dp
 * dan membuat baris header meluber di layar 360dp.
 * Badge jumlah belum dibaca dihapus 0.1.67 bersama halaman
 * Notifikasi yatim. */
@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = LuwakTokens.White, modifier = Modifier.size(22.dp))
    }
}
