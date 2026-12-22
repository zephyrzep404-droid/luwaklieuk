package com.luwaklieuk.tunnel.ui.home.components

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
import com.luwaklieuk.tunnel.ui.theme.AppThemeChoice
import com.luwaklieuk.tunnel.ui.theme.LuwakThemeState

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import androidx.compose.ui.platform.LocalContext
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.ui.i18n.AppLanguage
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n
import com.luwaklieuk.tunnel.core.update.UpdateChecker
import com.luwaklieuk.tunnel.ui.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Navigation drawer Luwaklieuk redesign 0.1.4 (mockup user).
 * 0.1.86 (B1->C1, mock disetujui conk): Mode Tunneling
 * pindah dari drawer ini ke tombol kanan atas Home;
 * drawer MENU langsung lanjut PENGATURAN, tidak dobel.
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
 * 0.1.92 (mock ringkas disetujui conk): satu kartu per
 * bagian — garis emas memudar hanya di kartu, bukan tiap
 * baris; baris lebih pendek, keterangan abu-abu singkat,
 * nilai Auto Ping/Bahasa di kanan. Menu/urutan/ikon sama.
 * Audit 0.1.10: item duplikat/menyesatkan dihapus (Luwak
 * Cloud = halaman Config biasa, Pencari IP = Cek IP,
 * Share Net = hotspot lokal tanpa internet). Setiap baris
 * sekarang satu fungsi unik dengan label jujur.
 */
enum class LuwakPanelMode { DRAWER, SETTINGS }

@Composable
fun LuwakDrawerContent(
    panelMode: LuwakPanelMode = LuwakPanelMode.DRAWER,
    // 0.2.31 (B2 mock conk): 12 mode di drawer garis
    // tiga, logo MODE melayang Home dihapus.
    selectedMode: TunnelMode? = null,
    isConnected: Boolean = false,
    // Audit v0.2.32: mode terkunci juga selama
    // menghubungkan/memutus, bukan hanya CONNECTED.
    // Pemanggil meneruskan modeLocked = status bukan
    // DISCONNECTED; default mengikuti isConnected lama.
    modeLocked: Boolean = isConnected,
    onModeSelected: (TunnelMode) -> Unit = {},
    customDnsEnabled: Boolean,
    onToggleCustomDns: () -> Unit,
    logOverlayEnabled: Boolean,
    onToggleLogOverlay: () -> Unit,
    homeCardsHidden: Set<String> = emptySet(),
    onToggleHomeCard: (String) -> Unit = {},
    autoPingModeLabel: String,
    onAutoPingSettingsClick: () -> Unit,
    onSecurityClick: () -> Unit,
    onLogSettingsClick: () -> Unit,
    onConfigClick: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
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
    // Cek Update resmi 0.2.17 manual drawer + 0.2.18
    // lewat jaringan fisik NOT_VPN; tombol
    // persis "Download" membuka link resmi terbaru.
    val updateContext = LocalContext.current
    val updateScope = rememberCoroutineScope()
    var updateChecking by remember { mutableStateOf(false) }
    var updateResult by remember {
        mutableStateOf<UpdateChecker.Result?>(null)
    }
    var updateNewer by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(if (panelMode == LuwakPanelMode.SETTINGS) 1f else 0.78f)
            .background(LuwakTokens.Card)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        // Header drawer 0.2.1 (mock koreksi v0.2.0):
        // logo diperbesar pindah ke KANAN, teks kiri
        // bertingkat rapi + garis pemisah gradien +
        // versi sebagai pil kecil berbingkai emas.
        if (panelMode == LuwakPanelMode.DRAWER) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 4.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tr("LUWAKLIEUK"),
                    fontSize = 21.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = LuwakTokens.Gold,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    tr("VPN TUNNELING"),
                    fontSize = 10.sp,
                    letterSpacing = 5.sp,
                    color = LuwakTokens.Cyan,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    LuwakTokens.Gold,
                                    LuwakTokens.Cyan
                                        .copy(alpha = 0.35f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    tr("2026 © aconk&bhod team"),
                    fontSize = 11.5.sp,
                    color = LuwakTokens.White,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    tr(
                        "v${BuildConfig.VERSION_NAME} " +
                            "(${BuildConfig.VERSION_CODE})"
                    ),
                    fontSize = 10.sp,
                    color = LuwakTokens.Muted,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .border(
                            1.dp,
                            LuwakTokens.Gold.copy(alpha = 0.4f),
                            RoundedCornerShape(99.dp)
                        )
                        .padding(
                            horizontal = 9.dp, vertical = 2.dp
                        )
                )
            }
            Spacer(Modifier.width(12.dp))
            Image(
                painter = painterResource(R.drawable.luwak_logo),
                contentDescription = "Logo Luwaklieuk",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(
                        2.5.dp,
                        LuwakTokens.Gold,
                        CircleShape
                    )
            )
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(5.dp))

        }
        if (panelMode == LuwakPanelMode.SETTINGS) {
        DrawerSectionTitle("PENGATURAN")
        DrawerSectionCard {
        // Auto Ping 0.1.31: halaman Pengaturan sendiri
        // (mode Nonaktif/Keep-alive/Reset/Agresif, metode
        // STUN/DNS/TCP/HTTP, target + waktu). Label baris
        // menunjukkan mode tersimpan saat ini.
        DrawerRow(
            LuwakIcons.Speed,
            "Auto Ping",
            onAutoPingSettingsClick,
            value = autoPingModeLabel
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
            LuwakIcons.Terminal,
            "Pengaturan Log",
            onLogSettingsClick
        )
        // Bahasa UI 0.1.51: ketuk untuk ganti Sistem ->
        // Indonesia -> English, persisten, langsung berlaku.
        val drawerContext = LocalContext.current
        DrawerRow(
            LuwakIcons.Language,
            "Bahasa",
            {
                val next = when (LuwakI18n.language) {
                    AppLanguage.SYSTEM -> AppLanguage.INDONESIA
                    AppLanguage.INDONESIA -> AppLanguage.ENGLISH
                    AppLanguage.ENGLISH -> AppLanguage.SYSTEM
                }
                LuwakI18n.language = next
                AppSettingsStore.saveAppLanguage(drawerContext, next.name)
            },
            value = when (LuwakI18n.language) {
                AppLanguage.SYSTEM -> "Sistem (ikut HP)"
                AppLanguage.INDONESIA -> "Indonesia"
                // Label jujur 0.1.67: kamus English baru
                // menu utama, sisanya Indonesia.
                AppLanguage.ENGLISH -> "English (parsial)"
            }
        )
        // Tema 0.2.14: ketuk ganti Sistem -> Gelap ->
        // Terang Krem -> Terang Cyan, persisten, langsung
        // berlaku ke Home/panel/drawer (token warna).
        DrawerRow(
            // Ikon dibedakan (audit v0.2.32): Tema = mata
            // (tampilan), Tune khusus Pengaturan Log.
            LuwakIcons.Palette,
            "Tema",
            {
                val next = when (LuwakThemeState.choice) {
                    AppThemeChoice.SYSTEM -> AppThemeChoice.DARK
                    AppThemeChoice.DARK -> AppThemeChoice.LIGHT_CREAM
                    AppThemeChoice.LIGHT_CREAM -> AppThemeChoice.LIGHT_CYAN
                    AppThemeChoice.LIGHT_CYAN -> AppThemeChoice.SYSTEM
                }
                LuwakThemeState.choice = next
                val night = (drawerContext.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
                LuwakTokens.applyTheme(LuwakThemeState.resolve(night))
                AppSettingsStore.saveAppTheme(drawerContext, next.name)
            },
            value = when (LuwakThemeState.choice) {
                AppThemeChoice.SYSTEM -> "Sistem (ikut HP)"
                AppThemeChoice.DARK -> "Gelap"
                AppThemeChoice.LIGHT_CREAM -> "Terang Krem"
                AppThemeChoice.LIGHT_CYAN -> "Terang Cyan"
            },
            // Keterangan jujur 0.2.15: tema terang pilihan
            // tambahan; di HP mode gelap agresif permukaan
            // terang bisa dibalik tampil gelap (terbukti di
            // HP conk). Gelap bawaan utama, konsisten.
            subtitle = "Gelap bawaan utama. Tema terang bisa tampil gelap di HP mode gelap agresif.",
            // 0.2.17: 2 baris masih kepotong nilai kanan
            // di HP conk, izinkan 3 baris terbaca penuh.
            subtitleMaxLines = 3
        )
        DrawerRow(LuwakIcons.Apps, "Per-app VPN", onPerAppVpnClick)
        DrawerToggleRow(
            icon = LuwakIcons.Dns,
            label = "DNS Cloudflare 1.1.1.1",
            checked = customDnsEnabled,
            onToggle = onToggleCustomDns
        )
        // Suara notifikasi 0.2.21 default ON.
        var soundOn by remember {
            mutableStateOf(
                AppSettingsStore
                    .readNotificationSoundEnabled(drawerContext)
            )
        }
        DrawerToggleRow(
            // Pulse = gelombang suara; Feedback khusus
            // Kritik & Saran.
            icon = LuwakIcons.Notifications,
            label = "Suara notifikasi",
            checked = soundOn,
            onToggle = {
                soundOn = !soundOn
                AppSettingsStore.saveNotificationSoundEnabled(
                    drawerContext, soundOn
                )
            }
        )
        // Kartu Home 0.2.16: tampil/sembunyi sinkron geser
        // samping di Home, urutan terakhir dipertahankan.
        DrawerToggleRow(
            icon = LuwakIcons.Home,
            label = "Kartu Jalur Terpilih",
            checked = "JALUR" !in homeCardsHidden,
            onToggle = { onToggleHomeCard("JALUR") }
        )
        DrawerToggleRow(
            icon = LuwakIcons.ShowChart,
            label = "Kartu Trafik",
            checked = "TRAFIK" !in homeCardsHidden,
            onToggle = { onToggleHomeCard("TRAFIK") }
        )
        DrawerToggleRow(
            icon = LuwakIcons.Image,
            label = "Kartu Banner Promosi",
            checked = "BANNER" !in homeCardsHidden,
            onToggle = { onToggleHomeCard("BANNER") }
        )
        DrawerToggleRow(
            icon = LuwakIcons.Terminal,
            label = "Panel Log Mini",
            checked = logOverlayEnabled,
            onToggle = onToggleLogOverlay,
            divider = false
        )
        }

        } else {
        DrawerSectionTitle("MODE TUNNELING")
        Text(tr("SSH"), color = LuwakTokens.Muted, fontSize = 10.sp, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
        DrawerModeGrid(
            listOf(TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET, TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD),
            selectedMode, modeLocked, onModeSelected
        )
        Text(tr("LAINNYA"), color = LuwakTokens.Muted, fontSize = 10.sp, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 4.dp))
        DrawerModeGrid(
            listOf(TunnelMode.V2RAY, TunnelMode.UDP_CUSTOM, TunnelMode.SLOW_DNS, TunnelMode.OPEN_VPN, TunnelMode.PSIPHON, TunnelMode.SHADOWSOCKS, TunnelMode.WIREGUARD, TunnelMode.HYSTERIA2),
            selectedMode, modeLocked, onModeSelected
        )
        Text(
            // Helper jujur (audit v0.2.32): mode sama
            // dengan konfig aktif = edit konfig aktif,
            // mode beda = buat konfig baru; UDP Custom &
            // Psiphon belum bisa connect (badge BELUM).
            tr(
                if (modeLocked) {
                    "Mode terkunci selama " +
                        "menghubungkan/terhubung. " +
                        "UDP Custom & Psiphon belum " +
                        "bisa connect."
                } else {
                    "Ketuk mode sama = edit konfig " +
                        "aktif. Mode beda = buat " +
                        "konfig baru mode itu. " +
                        "UDP Custom & Psiphon belum " +
                        "bisa connect."
                }
            ),
            color = LuwakTokens.Muted, fontSize = 11.sp,
            modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 10.dp)
        )
        DrawerSectionTitle("TENTANG")
        DrawerSectionCard {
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
        // Telegram resmi (0.2.27): tautan dari pemilik,
        // dibuka di aplikasi Telegram/browser.
        DrawerRow(
            // Public = kanal publik; Share bukan lagi
            // ikon Telegram.
            LuwakIcons.Send,
            "Telegram",
            {
                runCatching {
                    updateContext.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(
                                "https://t.me/LuwaklieukBeta"
                            )
                        )
                    )
                }
            },
            subtitle = "@LuwaklieukBeta • kabar & tes publik",
            trailing = "›"
        )
        DrawerRow(
            LuwakIcons.Download,
            "Cek Update",
            {
                if (!updateChecking) {
                    updateChecking = true
                    updateScope.launch {
                        val result = withContext(
                            Dispatchers.IO
                        ) { UpdateChecker.fetch(updateContext) }
                        updateChecking = false
                        updateNewer =
                            result is UpdateChecker.Result.Ok &&
                                UpdateChecker.isNewer(
                                    result.latest,
                                    BuildConfig.VERSION_CODE
                                )
                        updateResult = result
                    }
                }
            },
            subtitle = if (updateChecking) {
                "Mengecek versi terbaru…"
            } else {
                "Versi terpasang v${BuildConfig.VERSION_NAME}"
            },
            value = if (updateNewer) "BARU" else null,
            trailing = if (updateNewer) null else "›"
        )
        DrawerRow(LuwakIcons.Info, "Lisensi & Tentang", onLicensesClick, divider = false)
        }
        }
    }
    updateResult?.let { result ->
        AlertDialog(
            onDismissRequest = { updateResult = null },
            title = { Text(tr("Cek Update")) },
            text = {
                Text(
                    when (result) {
                        is UpdateChecker.Result.Failed ->
                            "Gagal mengecek update: " +
                                result.reason +
                                ". Coba lagi saat ada koneksi."
                        is UpdateChecker.Result.Ok ->
                            if (UpdateChecker.isNewer(
                                    result.latest,
                                    BuildConfig.VERSION_CODE
                                )
                            ) {
                                "Versi baru v" +
                                    result.latest.versionName +
                                    " tersedia (terpasang v" +
                                    BuildConfig.VERSION_NAME +
                                    ")." +
                                    if (result.latest.notes
                                            .isNotBlank()
                                    ) {
                                        "\n\n" +
                                            result.latest.notes
                                    } else {
                                        ""
                                    }
                            } else {
                                "Sudah versi terbaru " +
                                    "v${BuildConfig.VERSION_NAME}."
                            }
                    }
                )
            },
            confirmButton = {
                if (result is UpdateChecker.Result.Ok &&
                    UpdateChecker.isNewer(
                        result.latest,
                        BuildConfig.VERSION_CODE
                    )
                ) {
                    TextButton(onClick = {
                        runCatching {
                            updateContext.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(
                                        result.latest.downloadUrl
                                    )
                                )
                            )
                        }
                        updateResult = null
                    }) { Text(tr("Download")) }
                } else {
                    TextButton(onClick = {
                        updateResult = null
                    }) { Text(tr("Tutup")) }
                }
            },
            dismissButton = {
                if (result is UpdateChecker.Result.Ok &&
                    UpdateChecker.isNewer(
                        result.latest,
                        BuildConfig.VERSION_CODE
                    )
                ) {
                    TextButton(onClick = {
                        updateResult = null
                    }) { Text(tr("Nanti")) }
                }
            }
        )
    }
}

@Composable
private fun DrawerSectionTitle(title: String) {
    Text(
        title,
        color = LuwakTokens.Gold,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
    )
    Spacer(Modifier.height(2.dp))
}

/**
 * Satu kartu per bagian drawer (0.1.92, mock ringkas
 * disetujui conk): garis emas ujung memudar hanya di
 * kartu ini (kiri-atas + kanan-bawah), baris di dalam
 * dipisah garis sangat tipis — tidak lagi tiap baris
 * bergaris emas yang bikin ramai/bertabrakan.
 */
@Composable
private fun DrawerSectionCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .background(LuwakTokens.InnerCard)
            .goldCornerLines(LuwakTokens.ButtonRadius)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        content()
    }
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
    // Nilai pengaturan di kanan (0.1.92): mis. Auto Ping
    // "Keep-alive ›", Bahasa "Indonesia ›".
    value: String? = null,
    subtitleMaxLines: Int = 2,
    divider: Boolean = true,
    iconTint: Color = LuwakTokens.Cyan
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
                .clickable(onClick = onClick)
                .padding(horizontal = 2.dp, vertical = 5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp)
            ) {
                Text(
                    tr(label),
                    color = LuwakTokens.White,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        tr(subtitle),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp,
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (value != null) {
                Text(
                    tr(value),
                    color = LuwakTokens.Cyan,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    // 0.2.17: nilai kanan dibatasi supaya
                    // label/keterangan selalu kebagian ruang.
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .widthIn(max = 112.dp)
                )
                Text(
                    "›",
                    color = LuwakTokens.Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                )
            } else if (trailing != null) {
                Text(
                    trailing,
                    color = if (trailing == "▶") {
                        LuwakTokens.Pink
                    } else {
                        LuwakTokens.Muted
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 8.dp, end = 2.dp)
                )
            }
        }
        if (divider) {
            HorizontalDivider(
                color = LuwakTokens.CardBorder.copy(alpha = 0.18f),
                modifier = Modifier.padding(start = 27.dp)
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
    modifier: Modifier = Modifier,
    divider: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth()) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .clickable(onClick = onToggle)
            .padding(horizontal = 2.dp, vertical = 2.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LuwakTokens.Cyan, modifier = Modifier.size(18.dp))
        Text(
            tr(label),
            color = LuwakTokens.White,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp)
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
    if (divider) {
        HorizontalDivider(
            color = LuwakTokens.CardBorder.copy(alpha = 0.18f),
            modifier = Modifier.padding(start = 27.dp)
        )
    }
    }
}

/** Grid 2 kolom chip mode drawer (0.2.31, mock conk). */
@Composable
private fun DrawerModeGrid(
    modes: List<TunnelMode>,
    selectedMode: TunnelMode?,
    modeLocked: Boolean,
    onModeSelected: (TunnelMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        modes.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                pair.forEach { mode ->
                    val selected = mode == selectedMode
                    val unavailable = !mode.engineReady
                    Row(
                        modifier = Modifier.weight(1f)
                            // Area ketuk chip 40dp (audit
                            // v0.2.32); font/logo/padding
                            // mengikuti mock chip drawer.
                            .heightIn(min = 40.dp)
                            .alpha(
                                when {
                                    unavailable -> 0.45f
                                    modeLocked -> 0.55f
                                    else -> 1f
                                }
                            )
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) LuwakTokens.Gold.copy(alpha = 0.16f)
                                else LuwakTokens.InnerCard
                            )
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) LuwakTokens.GoldSolid else LuwakTokens.CardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = !modeLocked) {
                                onModeSelected(mode)
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.luwak_logo),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(16.dp)
                                .clip(CircleShape)
                                .border(1.dp, LuwakTokens.Gold, CircleShape)
                        )
                        Text(
                            // Nama penuh satu baris (mock
                            // chip): font 10sp + logo 16dp +
                            // padding 6dp; ellipsis hanya
                            // pengaman HP sangat sempit.
                            tr(mode.drawerLabel()),
                            color = LuwakTokens.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 5.dp)
                        )
                        // Badge DIPILIH (dulu AKTIF yang
                        // menyesatkan: menandai mode
                        // terpilih, bukan konfig aktif) dan
                        // BELUM untuk mode tanpa engine.
                        if (selected || unavailable) {
                            Column(
                                horizontalAlignment =
                                    Alignment.End,
                                verticalArrangement =
                                    Arrangement.spacedBy(2.dp)
                            ) {
                                if (selected) {
                                    DrawerModeBadge("DIPILIH")
                                }
                                if (unavailable) {
                                    DrawerModeBadge("BELUM")
                                }
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DrawerModeBadge(label: String) {
    Text(
        tr(label),
        color = LuwakTokens.Gold,
        fontSize = 7.5.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .border(
                1.dp, LuwakTokens.GoldSolid,
                RoundedCornerShape(99.dp)
            )
            .padding(horizontal = 3.dp, vertical = 1.dp)
    )
}

private fun TunnelMode.drawerLabel(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH Direct"
    TunnelMode.SSH_WEBSOCKET -> "SSH Websocket"
    TunnelMode.SSH_SSL_TLS -> "SSH SSL/TLS"
    TunnelMode.SSH_PAYLOAD -> "SSH Payload"
    TunnelMode.V2RAY -> "V2Ray"
    TunnelMode.UDP_CUSTOM -> "UDP Custom"
    TunnelMode.SLOW_DNS -> "SlowDNS"
    TunnelMode.OPEN_VPN -> "OpenVPN"
    TunnelMode.PSIPHON -> "Psiphon"
    TunnelMode.SHADOWSOCKS -> "Shadowsocks"
    TunnelMode.WIREGUARD -> "WireGuard"
    TunnelMode.HYSTERIA2 -> "Hysteria2"
}
