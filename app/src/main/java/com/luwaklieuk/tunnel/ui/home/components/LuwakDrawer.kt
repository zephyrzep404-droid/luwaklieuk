package com.luwaklieuk.tunnel.ui.home.components

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import androidx.compose.ui.platform.LocalContext
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.ui.i18n.AppLanguage
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Navigation drawer Luwaklieuk redesign 0.1.4 (mockup user).
 * 0.1.84 (permintaan conk, mock disetujui): 12 chip mode
 * pindah dari depan Home ke section MODE di drawer ini —
 * baris "Mode Tunneling" diketuk membuka chip yang PERSIS
 * sama (ModeChipsGrid), ketuk chip membuka editor mode itu
 * sama seperti dulu di Home. Ruang Home yang kosong jadi
 * kolom teks promo konfig aktif.
 * Isi drawer:
 * - Header: logo + LUWAKLIEUK + VPN Tunneling +
 *   "2026 © aconk&bhod team" + versi BuildConfig.
 * - MENU (0.1.72, mock disetujui conk): satu menu
 *   Konfig saja — Tempel Link/Akun, Impor, Ekspor,
 *   Buat Manual dan Daftar Server + Ping Semua semua
 *   di halaman Konfig yang sama.
 * - PENGATURAN: Auto Ping (ping berkala/keep-alive),
 *   Per-app VPN, DNS Cloudflare 1.1.1.1 (toggle), Panel
 *   Log Mini (toggle).
 * - UTILITAS: Ping Semua Server (sekali jalan, tandai
 *   tercepat di Daftar Server — dulu "Auto Ping Server",
 *   diganti nama 0.1.40 supaya tidak dobel arti dengan
 *   Auto Ping pengaturan), Ping Host, Cek IP Publik,
 *   Tes DNS, Hotspot Lokal, Bersihkan Cache.
 * Tema/panel PERSIS v0.1.39 (koreksi user 0.1.41):
 * hanya urutan menu + ikon yang diperbaiki.
 * - TENTANG: Panduan Token & Proxy, Kritik & Saran (form
 *   email ke pengembang, info teknis hanya atas centang
 *   persetujuan, 0.1.33), Lisensi & Tentang (atribusi
 *   OpenVPN3 MPL-2.0 dan komponen pihak ketiga lain,
 *   0.1.20).
 * Audit 0.1.10: item duplikat/menyesatkan dihapus (Luwak
 * Cloud = halaman Config biasa, Pencari IP = Cek IP,
 * Share Net = hotspot lokal tanpa internet). Setiap baris
 * sekarang satu fungsi unik dengan label jujur.
 */
@Composable
fun LuwakDrawerContent(
    customDnsEnabled: Boolean,
    onToggleCustomDns: () -> Unit,
    logOverlayEnabled: Boolean,
    onToggleLogOverlay: () -> Unit,
    autoPingModeLabel: String,
    onAutoPingSettingsClick: () -> Unit,
    onSecurityClick: () -> Unit,
    onLogSettingsClick: () -> Unit,
    onConfigClick: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    // 0.1.84: chip 12 mode di drawer (pindahan Home).
    selectedMode: TunnelMode,
    onModeSelected: (TunnelMode) -> Unit,
    onPerAppVpnClick: () -> Unit,
    onHotspotClick: () -> Unit,
    onCheckIpClick: () -> Unit,
    onAutoPingClick: () -> Unit,
    onPingClick: () -> Unit,
    onTestDnsClick: () -> Unit,
    onClearCacheClick: () -> Unit,
    onLicensesClick: () -> Unit,
    onGuideClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.78f)
            .background(LuwakTokens.Card)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        // Header drawer: logo + nama + subjudul + tim + versi.
        Row(verticalAlignment = Alignment.CenterVertically) {

            Image(
                painter = painterResource(R.drawable.luwak_logo),
                contentDescription = "Logo Luwaklieuk",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .border(1.dp, LuwakTokens.AccentGradient, RoundedCornerShape(LuwakTokens.ChipRadius))
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(tr("LUWAKLIEUK"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.Gold, maxLines = 1, softWrap = false)
                Text(tr("VPN Tunneling"), fontSize = 13.sp, color = LuwakTokens.Cyan, maxLines = 1, softWrap = false)
                Text(tr("2026 © aconk&bhod team"), fontSize = 12.sp, color = LuwakTokens.White)
                Text(tr("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"), fontSize = 12.sp, color = LuwakTokens.White)
            }
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("MENU")
        // 0.1.72 (mock disetujui conk): SATU menu Konfig.
        // Menu kembar Daftar Server / Tempel / Impor /
        // Ekspor / Buat Baru dihapus dari drawer — semua
        // aksi itu ada di atas halaman Konfig yang sama,
        // daftar server di bawahnya. Ping Semua di
        // UTILITAS tetap beda: langsung MENJALANKAN ping
        // (ikon grafik emas + penanda ▶) dan hasilnya
        // tampil di daftar halaman Konfig.
        DrawerRow(
            LuwakIcons.List,
            "Konfig",
            onConfigClick,
            subtitle = "Tempel • Daftar Server • Ping Semua",
            trailing = "›"
        )
        // 0.1.77 (permintaan conk): Impor/Ekspor juga
        // langsung di drawer biar cepat, ikon panah
        // bawah = Impor, panah atas = Ekspor (sama
        // seperti halaman Konfig, tidak tertukar).
        DrawerRow(
            LuwakIcons.Download,
            "Impor Konfig",
            onImportClick,
            subtitle = "Pilih file .lwk / JSON / .ovpn",
            trailing = "›"
        )
        DrawerRow(
            LuwakIcons.Upload,
            "Ekspor Konfig",
            onExportClick,
            subtitle = "Simpan konfig aktif jadi file .lwk",
            trailing = "›"
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        // 0.1.84: MODE expandable — baris diketuk, 12 chip
        // mode yang persis sama seperti dulu di Home keluar
        // di bawahnya (mock disetujui conk). rememberSaveable
        // supaya keadaan buka/tutup tidak reset tiap drawer
        // ditutup-dibuka. Ketuk chip = jalur yang sama
        // persis dengan chip Home lama (editor mode itu,
        // terkunci saat terhubung).
        DrawerSectionTitle("MODE")
        var modeExpanded by rememberSaveable {
            mutableStateOf(false)
        }
        DrawerRow(
            LuwakIcons.Apps,
            "Mode Tunneling",
            { modeExpanded = !modeExpanded },
            subtitle = "Terpilih: ${selectedMode.label}",
            trailing = if (modeExpanded) "▴" else "▾"
        )
        if (modeExpanded) {
            Spacer(Modifier.height(6.dp))
            ModeChipsGrid(
                selectedMode = selectedMode,
                onModeSelected = onModeSelected,
                showTitle = false
            )
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("PENGATURAN")
        // Auto Ping 0.1.31: halaman Pengaturan sendiri
        // (mode Nonaktif/Keep-alive/Reset/Agresif, metode
        // STUN/DNS/TCP/HTTP, target + waktu). Label baris
        // menunjukkan mode tersimpan saat ini.
        DrawerRow(
            LuwakIcons.Speed,
            "Auto Ping: ${tr(autoPingModeLabel)}",
            onAutoPingSettingsClick
        )
        // Keamanan & Koneksi 0.1.47: kill switch, sambung
        // ulang otomatis, keep-alive, enkripsi konfig,
        // riwayat koneksi (satu halaman). Baris terpisah
        // "Riwayat Koneksi" dihapus 0.1.65 (isinya sama,
        // membuka halaman ini juga); riwayat tetap ada di
        // dalam halaman Keamanan & Koneksi.
        DrawerRow(
            LuwakIcons.Security,
            "Keamanan & Koneksi",
            onSecurityClick
        )
        // Pengaturan Log 0.1.50: hapus log otomatis menurut
        // batas baris + umur jam yang diisi sendiri.
        DrawerRow(
            LuwakIcons.Tune,
            "Pengaturan Log",
            onLogSettingsClick
        )
        // Bahasa UI 0.1.51: ketuk untuk ganti Sistem ->
        // Indonesia -> English, persisten, langsung berlaku.
        val drawerContext = LocalContext.current
        DrawerRow(
            LuwakIcons.Language,
            when (LuwakI18n.language) {
                AppLanguage.SYSTEM -> "Bahasa: Sistem (ikut HP)"
                AppLanguage.INDONESIA -> "Bahasa: Indonesia"
                // Label jujur 0.1.67: kamus English baru
                // menu utama, sisanya Indonesia.
                AppLanguage.ENGLISH -> "Bahasa: English (parsial)"
            },
            {
                val next = when (LuwakI18n.language) {
                    AppLanguage.SYSTEM -> AppLanguage.INDONESIA
                    AppLanguage.INDONESIA -> AppLanguage.ENGLISH
                    AppLanguage.ENGLISH -> AppLanguage.SYSTEM
                }
                LuwakI18n.language = next
                AppSettingsStore.saveAppLanguage(drawerContext, next.name)
            }
        )
        DrawerRow(LuwakIcons.Apps, "Per-app VPN", onPerAppVpnClick)
        DrawerToggleRow(
            icon = LuwakIcons.Dns,
            label = "DNS Cloudflare 1.1.1.1",
            checked = customDnsEnabled,
            onToggle = onToggleCustomDns
        )
        DrawerToggleRow(
            icon = LuwakIcons.Description,
            label = "Panel Log Mini",
            checked = logOverlayEnabled,
            onToggle = onToggleLogOverlay
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("UTILITAS")
        // Ping Semua Server (0.1.40): aksi sekali jalan di
        // Daftar Server, BUKAN Auto Ping berkala di
        // PENGATURAN — namanya dibedakan supaya tidak dobel.
        DrawerRow(
            LuwakIcons.ShowChart,
            "Ping Semua Server",
            onAutoPingClick,
            subtitle = "Jalankan ping host • tandai tercepat",
            trailing = "▶"
            // Mock 1 (0.1.81): ikon drawer cyan semua,
            // judul section emas, nama menu putih, merah
            // hanya aksen penanda ▶ di DrawerRow.
        )
        // 0.1.72: tiap utilitas membuka halaman fokusnya
        // sendiri dengan hasil sendiri — subtitle drawer
        // menyebut hasil yang akan tampil, bukan generik.
        DrawerRow(
            LuwakIcons.Pulse, "Ping Host", onPingClick,
            subtitle = "Ping 1 host • hasil ms", trailing = "›"
        )
        DrawerRow(
            LuwakIcons.Public, "Cek IP Publik", onCheckIpClick,
            subtitle = "IP publik + provider saat ini",
            trailing = "›"
        )
        DrawerRow(
            LuwakIcons.Dns, "Tes DNS", onTestDnsClick,
            subtitle = "Query DNS nyata • OK/gagal + ms",
            trailing = "›"
        )
        DrawerRow(
            LuwakIcons.Wifi, "Hotspot Lokal", onHotspotClick,
            subtitle = "SSID + password jaringan lokal",
            trailing = "›"
        )
        DrawerRow(LuwakIcons.Delete, "Bersihkan Cache Aplikasi", onClearCacheClick)

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("TENTANG")
        DrawerRow(
            LuwakIcons.Description,
            "Panduan Token & Proxy",
            onGuideClick
        )
        DrawerRow(
            LuwakIcons.Feedback,
            "Kritik & Saran",
            onFeedbackClick
        )
        DrawerRow(LuwakIcons.Info, "Lisensi & Tentang", onLicensesClick)
    }
}

@Composable
private fun DrawerSectionTitle(title: String) {
    Text(
        title,
        color = LuwakTokens.Gold,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
    )
    Spacer(Modifier.height(4.dp))
}

/** Baris drawer biasa: ikon cyan + label, seluruh baris klik. */
@Composable
private fun DrawerRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Subtitle + penanda ujung opsional (0.1.68) untuk
    // membedakan baris yang mirip: › = membuka halaman,
    // ▶ = langsung menjalankan aksi.
    subtitle: String? = null,
    trailing: String? = null,
    iconTint: Color = LuwakTokens.Cyan
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .goldCornerLines(LuwakTokens.ButtonRadius)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
        ) {
            Text(
                tr(label),
                color = LuwakTokens.White,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    tr(subtitle),
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Text(
                trailing,
                color = if (trailing == "▶") {
                    LuwakTokens.Pink
                } else {
                    LuwakTokens.White
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 8.dp, end = 4.dp)
            )
        }
    }
}

/** Baris pengaturan dengan toggle Switch yang berfungsi. */
@Composable
private fun DrawerToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .goldCornerLines(LuwakTokens.ButtonRadius)
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LuwakTokens.Cyan, modifier = Modifier.size(24.dp))
        Text(
            tr(label),
            color = LuwakTokens.White,
            fontSize = 15.sp,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = LuwakTokens.White,
                checkedTrackColor = LuwakTokens.Cyan,
                uncheckedThumbColor = LuwakTokens.Muted,
                uncheckedTrackColor = LuwakTokens.InnerCard,
                uncheckedBorderColor = LuwakTokens.CardBorder
            )
        )
    }
}
