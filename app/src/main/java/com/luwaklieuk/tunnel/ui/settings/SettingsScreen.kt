package com.luwaklieuk.tunnel.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.core.tools.SplitMode
import com.luwaklieuk.tunnel.core.update.UpdateChecker
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.i18n.AppLanguage
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.AppThemeChoice
import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
import com.luwaklieuk.tunnel.ui.theme.LuwakThemeState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Halaman Pengaturan berkelompok (0.2.32, mock audit
 * v0.2.31 item 4): KONEKSI / TAMPILAN / LOG & NOTIFIKASI /
 * TENTANG. Dulu halaman ini menumpang panel drawer
 * (LuwakDrawerContent mode SETTINGS) satu kartu campur
 * tanpa Tentang; sekarang layar sendiri di ui/settings.
 * Navigasi sub-halaman memakai callback MainActivity yang
 * sama dengan drawer (tidak ada logika layar yang
 * diduplikasi). Telegram + Cek Update memakai jalur yang
 * sama persis dengan drawer TENTANG (Intent t.me +
 * UpdateChecker) karena keduanya tidak punya callback di
 * MainActivity.
 *
 * Bahasa & Tema: dialog radio semua pilihan (item 32/33),
 * bukan lagi ketuk-berputar tanpa pilihan terlihat.
 * Nilai Auto Ping yang tampil = nilai tersimpan +
 * efektifnya bila beda (item 3).
 */
@Composable
fun SettingsScreen(
    customDnsEnabled: Boolean,
    onToggleCustomDns: () -> Unit,
    logOverlayEnabled: Boolean,
    onToggleLogOverlay: () -> Unit,
    homeCardsHidden: Set<String>,
    onToggleHomeCard: (String) -> Unit,
    onAutoPingSettingsClick: () -> Unit,
    onSecurityClick: () -> Unit,
    onLogSettingsClick: () -> Unit,
    onPerAppVpnClick: () -> Unit,
    onGuideClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    onLicensesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var cardsExpanded by remember { mutableStateOf(false) }
    var soundOn by remember {
        mutableStateOf(
            AppSettingsStore.readNotificationSoundEnabled(context)
        )
    }
    var updateChecking by remember { mutableStateOf(false) }
    var updateResult by remember {
        mutableStateOf<UpdateChecker.Result?>(null)
    }
    var updateNewer by remember { mutableStateOf(false) }

    // Dibaca langsung tiap komposisi (bukan remember)
    // supaya nilai segar sesudah pulang dari sub-halaman
    // (Auto Ping / Per-app VPN) tanpa perlu refresh manual.
    val storedAutoPing = AppSettingsStore
        .readAutoPingSettings(context)
    val effectiveAutoPing = effectiveAutoPingMode(
        context, storedAutoPing.mode
    )
    val perAppMode = PerAppVpnStore.readMode(context)
    val perAppCount = PerAppVpnStore
        .readSelectedPackages(context).size
    val cardsShown = listOf("JALUR", "TRAFIK", "BANNER", "LOG")
        .count { it !in homeCardsHidden }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 12.dp, end = 12.dp,
                top = 8.dp, bottom = 16.dp
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsGroup(title = "KONEKSI") {
            SettingsNavRow(
                icon = LuwakIcons.Speed,
                label = "Auto Ping",
                subtitle = if (
                    effectiveAutoPing != storedAutoPing.mode
                ) {
                    "Efektif: ${effectiveAutoPing.label} — " +
                        "saklar utama Panel Log Mini " +
                        "(Beranda) yang menentukan."
                } else {
                    "Saklar utama di Panel Log Mini " +
                        "(Beranda) yang menentukan."
                },
                value = storedAutoPing.mode.label,
                onClick = onAutoPingSettingsClick
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Security,
                label = "Keamanan & Koneksi",
                subtitle = "Kill switch, sambung ulang " +
                    "otomatis, riwayat koneksi.",
                value = null,
                onClick = onSecurityClick
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Apps,
                label = "Per-app VPN",
                subtitle = "Pilih aplikasi yang lewat VPN. " +
                    "Berlaku CONNECT berikutnya.",
                value = when (perAppMode) {
                    SplitMode.ALL -> "Semua aplikasi"
                    SplitMode.ONLY_SELECTED ->
                        "Hanya terpilih ($perAppCount)"
                    SplitMode.EXCLUDE_SELECTED ->
                        "Kecualikan terpilih ($perAppCount)"
                },
                onClick = onPerAppVpnClick
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = LuwakIcons.Dns,
                label = "DNS Cloudflare 1.1.1.1",
                // Subtitle persis mock audit (item 34).
                subtitle = "ON: VPN pakai 1.1.1.1, bukan " +
                    "DNS konfig. Berlaku CONNECT berikutnya.",
                checked = customDnsEnabled,
                onToggle = onToggleCustomDns
            )
        }

        SettingsGroup(title = "TAMPILAN") {
            SettingsNavRow(
                icon = LuwakIcons.Palette,
                label = "Tema",
                subtitle = "Gelap bawaan utama. Tema " +
                    "terang bisa tampil gelap di HP mode " +
                    "gelap agresif.",
                value = when (LuwakThemeState.choice) {
                    AppThemeChoice.SYSTEM -> "Sistem (ikut HP)"
                    AppThemeChoice.DARK -> "Gelap"
                    AppThemeChoice.LIGHT_CREAM -> "Terang Krem"
                    AppThemeChoice.LIGHT_CYAN -> "Terang Cyan"
                },
                onClick = { showThemeDialog = true }
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Language,
                label = "Bahasa",
                subtitle = null,
                value = when (LuwakI18n.language) {
                    AppLanguage.SYSTEM -> "Sistem (ikut HP)"
                    AppLanguage.INDONESIA -> "Indonesia"
                    // Label jujur: kamus English baru menu
                    // utama, sisanya Indonesia.
                    AppLanguage.ENGLISH -> "English (parsial)"
                },
                onClick = { showLanguageDialog = true }
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.List,
                label = "Kartu Beranda",
                subtitle = "Tampil/sembunyi kartu di " +
                    "Beranda. Ketuk untuk mengatur.",
                value = "$cardsShown tampil",
                trailing = if (cardsExpanded) "▴" else "›",
                onClick = { cardsExpanded = !cardsExpanded }
            )
            if (cardsExpanded) {
                SettingsDivider()
                SettingsToggleRow(
                    icon = LuwakIcons.List,
                    label = "Kartu Jalur Terpilih",
                    subtitle = null,
                    checked = "JALUR" !in homeCardsHidden,
                    onToggle = { onToggleHomeCard("JALUR") }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = LuwakIcons.ShowChart,
                    label = "Kartu Trafik",
                    subtitle = null,
                    checked = "TRAFIK" !in homeCardsHidden,
                    onToggle = { onToggleHomeCard("TRAFIK") }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = LuwakIcons.Image,
                    label = "Kartu Banner Promosi",
                    subtitle = null,
                    checked = "BANNER" !in homeCardsHidden,
                    onToggle = { onToggleHomeCard("BANNER") }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = LuwakIcons.Terminal,
                    label = "Panel Log Mini",
                    subtitle = "Saklar utama Auto Ping ada " +
                        "di panel ini (Beranda).",
                    checked = logOverlayEnabled,
                    onToggle = onToggleLogOverlay
                )
            }
        }

        SettingsGroup(title = "LOG & NOTIFIKASI") {
            SettingsNavRow(
                icon = LuwakIcons.Terminal,
                label = "Pengaturan Log",
                subtitle = "Hapus log otomatis menurut " +
                    "batas baris + umur.",
                value = null,
                onClick = onLogSettingsClick
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = LuwakIcons.Notifications,
                label = "Suara notifikasi",
                // Subtitle persis mock audit (item 34).
                subtitle = "Bunyi saat CONNECTED dan putus.",
                checked = soundOn,
                onToggle = {
                    soundOn = !soundOn
                    AppSettingsStore
                        .saveNotificationSoundEnabled(
                            context, soundOn
                        )
                }
            )
        }

        SettingsGroup(title = "TENTANG") {
            SettingsNavRow(
                icon = LuwakIcons.Description,
                label = "Panduan Token & Proxy",
                subtitle = null,
                value = null,
                onClick = onGuideClick
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Feedback,
                label = "Kritik & Saran",
                subtitle = null,
                value = null,
                onClick = onFeedbackClick
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Send,
                label = "Telegram",
                subtitle = "@LuwaklieukBeta • kabar & " +
                    "tes publik",
                value = null,
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(
                                    "https://t.me/LuwaklieukBeta"
                                )
                            )
                        )
                    }
                }
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Download,
                label = "Cek Update",
                subtitle = if (updateChecking) {
                    "Mengecek versi terbaru…"
                } else {
                    "Versi terpasang " +
                        "v${BuildConfig.VERSION_NAME}"
                },
                value = if (updateNewer) "BARU" else null,
                trailing = if (updateNewer) "" else "›",
                onClick = {
                    if (!updateChecking) {
                        updateChecking = true
                        scope.launch {
                            val result = withContext(
                                Dispatchers.IO
                            ) { UpdateChecker.fetch(context) }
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
                }
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Info,
                label = "Lisensi & Tentang",
                subtitle = null,
                value = null,
                onClick = onLicensesClick
            )
        }

        Text(
            tr(
                "Luwaklieuk v${BuildConfig.VERSION_NAME} " +
                    "(${BuildConfig.VERSION_CODE})"
            ),
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(tr("Bahasa")) },
            text = {
                Column {
                    listOf(
                        AppLanguage.SYSTEM to
                            "Sistem (ikut HP)",
                        AppLanguage.INDONESIA to "Indonesia",
                        AppLanguage.ENGLISH to
                            "English (parsial)"
                    ).forEach { (choice, label) ->
                        SettingsRadioRow(
                            label = label,
                            selected =
                                LuwakI18n.language == choice,
                            onClick = {
                                LuwakI18n.language = choice
                                AppSettingsStore.saveAppLanguage(
                                    context, choice.name
                                )
                                showLanguageDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false }
                ) { Text(tr("Tutup")) }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(tr("Tema")) },
            text = {
                Column {
                    listOf(
                        AppThemeChoice.SYSTEM to
                            "Sistem (ikut HP)",
                        AppThemeChoice.DARK to "Gelap",
                        AppThemeChoice.LIGHT_CREAM to
                            "Terang Krem",
                        AppThemeChoice.LIGHT_CYAN to
                            "Terang Cyan"
                    ).forEach { (choice, label) ->
                        SettingsRadioRow(
                            label = label,
                            selected =
                                LuwakThemeState.choice == choice,
                            onClick = {
                                LuwakThemeState.choice = choice
                                val night = (
                                    context.resources
                                        .configuration.uiMode and
                                        android.content.res
                                            .Configuration
                                            .UI_MODE_NIGHT_MASK
                                    ) == android.content.res
                                    .Configuration
                                    .UI_MODE_NIGHT_YES
                                LuwakTokens.applyTheme(
                                    LuwakThemeState.resolve(night)
                                )
                                AppSettingsStore.saveAppTheme(
                                    context, choice.name
                                )
                                showThemeDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showThemeDialog = false }
                ) { Text(tr("Tutup")) }
            }
        )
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
                            context.startActivity(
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
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.CardRadius))
                .background(
                    LuwakTokens.CardGradientCyanToPink,
                    RoundedCornerShape(LuwakTokens.CardRadius)
                )
                .goldCornerLines()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = LuwakTokens.Muted.copy(alpha = 0.18f)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    label: String,
    subtitle: String?,
    value: String?,
    trailing: String = "›",
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Icon(
            icon,
            contentDescription = tr(label),
            tint = LuwakTokens.Cyan,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.size(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr(label),
                color = LuwakTokens.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null) {
                Text(
                    tr(subtitle),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
            }
        }
        if (value != null) {
            Text(
                tr(value),
                color = LuwakTokens.Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        if (trailing.isNotEmpty()) {
            Text(
                trailing,
                color = LuwakTokens.Muted,
                fontSize = 16.sp,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    label: String,
    subtitle: String?,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp)
    ) {
        Icon(
            icon,
            contentDescription = tr(label),
            tint = LuwakTokens.Cyan,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.size(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr(label),
                color = LuwakTokens.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null) {
                Text(
                    tr(subtitle),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
            }
        }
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

@Composable
private fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = LuwakTokens.Cyan,
                unselectedColor = LuwakTokens.Muted
            )
        )
        Text(
            tr(label),
            color = LuwakTokens.White,
            fontSize = 14.sp
        )
    }
}
