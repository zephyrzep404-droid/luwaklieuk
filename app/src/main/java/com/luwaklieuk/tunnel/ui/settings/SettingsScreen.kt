package com.luwaklieuk.tunnel.ui.settings

import android.content.ComponentName
import android.service.quicksettings.TileService
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.service.LuwakTileService
import com.luwaklieuk.tunnel.widget.LuwakWidgetProvider
import com.luwaklieuk.tunnel.core.openExternalLink
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.sound.NotificationSound
import com.luwaklieuk.tunnel.core.sound.Prayer
import com.luwaklieuk.tunnel.core.sound.PrayerReminder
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
import com.luwaklieuk.tunnel.ui.update.ManualUpdateDialog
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
 * MainActivity. Batch 3 point 13: dialog hasil Cek
 * Update sekarang satu implementasi bersama drawer +
 * Home (ui/update/UpdateDialog.kt).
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
    var voiceChoice by remember {
        mutableStateOf(AppSettingsStore.readNotificationVoice(context))
    }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var previewExpanded by remember { mutableStateOf(false) }
    var playingPrayer by remember {
        mutableStateOf<Prayer?>(null) }
    var playingPhase by remember { mutableStateOf(15) }
    var prayerOn by remember {
        mutableStateOf(
            AppSettingsStore.readPrayerReminderEnabled(context)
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
                    "Efektif: ${effectiveAutoPing.label}"
                } else {
                    null
                },
                value = "${storedAutoPing.mode.label} · " +
                    "${storedAutoPing.intervalSec} dtk",
                onClick = onAutoPingSettingsClick
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Security,
                label = "Keamanan & Koneksi",
subtitle = null,
                value = null,
                onClick = onSecurityClick
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Apps,
                label = "Per-app VPN",
subtitle = "Berlaku CONNECT berikutnya.",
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
subtitle = "Berlaku CONNECT berikutnya.",
                checked = customDnsEnabled,
                onToggle = onToggleCustomDns
            )
        }

        SettingsGroup(title = "TAMPILAN") {
            SettingsNavRow(
                icon = LuwakIcons.Palette,
                label = "Tema",
subtitle = null,
                value = when (LuwakThemeState.choice) {
                    AppThemeChoice.SYSTEM -> "Sistem (ikut HP)"
                    AppThemeChoice.DARK -> "Merah Emas Profesor"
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
                    AppLanguage.SYSTEM -> "Sistem (English/Indonesia)"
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
subtitle = null,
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
subtitle = null,
                value = null,
                onClick = onLogSettingsClick
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = LuwakIcons.Notifications,
                label = "Suara notifikasi",
                // Subtitle persis mock audit (item 34).
                subtitle = null,
                checked = soundOn,
                onToggle = {
                    soundOn = !soundOn
                    AppSettingsStore
                        .saveNotificationSoundEnabled(
                            context, soundOn
                        )
                }
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Notifications,
                label = "Suara koneksi",
                subtitle = "Connected dan Disconnected.",
                value = if (voiceChoice == "MALE") "Cowok" else "Cewek",
                onClick = { showVoiceDialog = true }
            )
            SettingsDivider()
            SettingsToggleRow(
                icon = LuwakIcons.Notifications,
                label = "Pengingat shalat",
                subtitle = if (PrayerReminder.exactAllowed(context)) {
                    "15 & 10 menit sebelum, Jakarta, offline, " +
                        "zona waktu ikut HP."
                } else {
                    "15 & 10 menit sebelum, Jakarta, offline. " +
                        "Izin alarm tepat belum aktif, " +
                        "bunyi bisa bergeser."
                },
                checked = prayerOn,
                onToggle = {
                    prayerOn = !prayerOn
                    AppSettingsStore.savePrayerReminderEnabled(
                        context, prayerOn)
                    PrayerReminder.schedule(context)
                }
            )
            SettingsDivider()
            SettingsNavRow(
                icon = LuwakIcons.Notifications,
                label = "Dengar pengingat shalat",
                subtitle = "Tes suara lengkap tanpa tunggu adzan.",
                value = null,
                trailing = if (previewExpanded) "▴" else "▾",
                onClick = { previewExpanded = !previewExpanded }
            )
            if (previewExpanded) {
                Text(
                    "Teng-tong + suara cewek/cowok bergantian, 15 & 10 menit",
                    color = LuwakTokens.Cyan,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(
                        start = 30.dp, top = 4.dp, bottom = 4.dp)
                )
                Prayer.entries.forEach { prayer ->
                    val playing = playingPrayer == prayer
                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(start = 30.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                prayer.label,
                                color = if (playing)
                                    LuwakTokens.Green
                                else LuwakTokens.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (playing)
                                    "Memutar $playingPhase menit…"
                                else "Suara lengkap",
                                color = if (playing)
                                    LuwakTokens.Green
                                else LuwakTokens.Muted,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(
                            onClick = {
                                if (playing) {
                                    NotificationSound
                                        .stopPrayerPreview()
                                    playingPrayer = null
                                } else {
                                    playingPrayer = prayer
                                    NotificationSound
                                        .playPrayerPreview(
                                            context, prayer,
                                            onPhase = {
                                                playingPhase = it
                                            },
                                            onDone = {
                                                if (playingPrayer ==
                                                    prayer) {
                                                    playingPrayer =
                                                        null
                                                }
                                            })
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                if (playing) "■ Berhenti"
                                else "▶ Dengar",
                                color = if (playing)
                                    LuwakTokens.Green
                                else LuwakTokens.Cyan
                            )
                        }
                    }
                }
            }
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
                    // Batch 2 point 11 (audit 21): gagal
                    // membuka tidak lagi diam — helper
                    // menampilkan Toast.
                    openExternalLink(
                        context,
                        "https://t.me/LuwaklieukBeta"
                    )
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
            fontSize = LuwakTokens.CaptionSize,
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
                            "Sistem (English/Indonesia)",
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
                                // Batch 4 point 28: widget
                                // + tile ikut bahasa baru
                                // tanpa menunggu status
                                // koneksi berubah.
                                LuwakWidgetProvider
                                    .refreshAll(context)
                                runCatching {
                                    TileService
                                        .requestListeningState(
                                            context,
                                            ComponentName(
                                                context,
                                                LuwakTileService::class.java
                                            )
                                        )
                                }
                                showLanguageDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(tr("Tutup")) }
            }
        )
    }

    if (showVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceDialog = false },
            title = { Text(tr("Suara koneksi")) },
            text = {
                Column {
                    listOf(
                        "FEMALE" to "Cewek",
                        "MALE" to "Cowok"
                    ).forEach { (choice, label) ->
                        SettingsRadioRow(
                            label = label,
                            selected = voiceChoice == choice,
                            onClick = {
                                voiceChoice = choice
                                AppSettingsStore.saveNotificationVoice(
                                    context, choice)
                                showVoiceDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showVoiceDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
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
                        AppThemeChoice.DARK to "Merah Emas Profesor",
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
                    onClick = { showThemeDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(tr("Tutup")) }
            }
        )
    }

    // Batch 3 point 13: dialog update satu implementasi
    // bersama Home + drawer (ui/update).
    updateResult?.let { result ->
        ManualUpdateDialog(
            result = result,
            onDismiss = { updateResult = null }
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
            .heightIn(min = LuwakTokens.RowHeight)
            // Batch 3 point 14: semantics baris digabung
            // — TalkBack membaca label + keterangan +
            // nilai satu kali; dulu ikon ber-content-
            // Description sama dengan label sehingga
            // label terbaca dobel.
            .semantics(mergeDescendants = true) {}
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Icon(
            icon,
            // Dekorasi: label teks di sampingnya yang
            // dibaca TalkBack (point 14).
            contentDescription = null,
            tint = LuwakTokens.Cyan,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.size(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr(label),
                color = LuwakTokens.White,
                fontSize = LuwakTokens.RowSize,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null) {
                Text(
                    tr(subtitle),
                    color = LuwakTokens.Muted,
                    fontSize = LuwakTokens.CaptionSize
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
                // Batch 3 point 15: nilai kanan dibatasi
                // lebarnya supaya ellipsis benar-benar
                // bekerja dan label tidak terjepit habis.
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(max = 140.dp)
            )
        }
        if (trailing.isNotEmpty()) {
            Text(
                trailing,
                color = LuwakTokens.Muted,
                fontSize = 16.sp,
                modifier = Modifier.padding(start = 4.dp)
                    .clearAndSetSemantics {}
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
            .heightIn(min = LuwakTokens.RowHeight)
            // Batch 3 point 14: satu simpul toggleable
            // berperan Switch (keadaan ON/OFF diumumkan
            // TalkBack sekali); dulu baris clickable +
            // Switch toggleable sendiri = dua target
            // TalkBack untuk fungsi yang sama, plus
            // ikon berlabel sama dengan teks label.
            .toggleable(
                value = checked,
                role = Role.Switch
            ) { onToggle() }
            .padding(vertical = 6.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = LuwakTokens.Cyan,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.size(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr(label),
                color = LuwakTokens.White,
                fontSize = LuwakTokens.RowSize,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null) {
                Text(
                    tr(subtitle),
                    color = LuwakTokens.Muted,
                    fontSize = LuwakTokens.CaptionSize
                )
            }
        }
        Switch(
            checked = checked,
            // Dekorasi visual saja: ketukan + TalkBack
            // ditangani toggleable baris di atas
            // (point 14), bukan Switch ini sendiri.
            onCheckedChange = null,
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
            // Batch 3 point 14: satu simpul selectable
            // berperan RadioButton; RadioButton di
            // dalam murni visual (onClick null) supaya
            // tidak jadi target TalkBack kedua.
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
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
