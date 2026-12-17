package com.luwaklieuk.tunnel.ui.settings

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.history.ConnectionHistoryEntry
import com.luwaklieuk.tunnel.core.history.ConnectionHistoryStore
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.settings.ConnectionSettings
import com.luwaklieuk.tunnel.core.ssh.SshHostKeyStore
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Halaman Keamanan & Koneksi (0.1.47, mock disetujui
 * user): kill switch, sambung ulang otomatis, keep-alive,
 * status enkripsi konfig, dan riwayat koneksi.
 * Toggle langsung tersimpan dan dibaca service tiap
 * kejadian — berlaku tanpa restart aplikasi.
 */
@Composable
fun SecurityConnectionScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var settings by remember {
        mutableStateOf(AppSettingsStore.readConnectionSettings(context))
    }
    var history by remember {
        mutableStateOf(ConnectionHistoryStore.load(context))
    }
    var hostKeys by remember {
        mutableStateOf(SshHostKeyStore.loadAll(context))
    }
    var pendingHostKeyReset by remember {
        mutableStateOf<SshHostKeyStore.Entry?>(null)
    }

    fun update(next: ConnectionSettings) {
        settings = next
        AppSettingsStore.saveConnectionSettings(context, next)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 12.dp, end = 12.dp,
                top = 8.dp, bottom = 12.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SecurityCard(title = "KEAMANAN & KONEKSI") {
            ToggleRow(
                label = "Kill switch",
                detail = "Tunnel putus: internet diblokir, " +
                    "tidak bocor tanpa VPN.",
                checked = settings.killSwitch,
                onCheckedChange = {
                    update(settings.copy(killSwitch = it))
                }
            )
            ToggleRow(
                label = "Sambung ulang otomatis",
                detail = "Putus/ping gagal: sambung ulang " +
                    "sendiri, maks 5 kali.",
                checked = settings.autoReconnect,
                onCheckedChange = {
                    update(settings.copy(autoReconnect = it))
                }
            )
            ToggleRow(
                label = "Keep-alive",
                detail = "Ping berkala supaya koneksi tidak " +
                    "tidur; atur di Auto Ping.",
                checked = settings.keepAlive,
                onCheckedChange = {
                    update(settings.copy(keepAlive = it))
                }
            )
            Text(
                tr(
                    if (ServerListStore.storageEncrypted) {
                        "Konfig terenkripsi: ON (Android Keystore)."
                    } else {
                        "Konfig terenkripsi: belum aktif di " +
                            "perangkat ini, tersimpan lokal."
                    }
                ),
                color = if (ServerListStore.storageEncrypted) {
                    LuwakTokens.Green
                } else {
                    LuwakTokens.Muted
                },
                fontSize = 11.sp
            )
        }

        SecurityCard(title = "HOST KEY SSH") {
            var showHostKeyDetail by remember {
                mutableStateOf(false)
            }
            Text(
                "Fingerprint server disimpan saat CONNECT " +
                    "pertama; beda = dibatalkan sebelum " +
                    "password dikirim (anti-MITM).",
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
            Text(
                tr(
                    if (showHostKeyDetail) {
                        "Tutup detail ▴"
                    } else {
                        "Baca detail ▾"
                    }
                ),
                color = LuwakTokens.Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    showHostKeyDetail = !showHostKeyDetail
                }
            )
            if (showHostKeyDetail) {
                Text(
                    "Reset hanya kalau server sah berganti/" +
                        "reinstall; sesudah reset, CONNECT " +
                        "berikutnya menyimpan fingerprint baru " +
                        "apa adanya.",
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
            }
            if (hostKeys.isEmpty()) {
                Text(
                    tr(
                        "Belum ada fingerprint; muncul sesudah " +
                            "CONNECT SSH pertama."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
            } else {
                hostKeys.forEach { entry ->
                    HostKeyRow(
                        entry = entry,
                        onReset = { pendingHostKeyReset = entry }
                    )
                }
            }
        }

        SecurityCard(title = "RIWAYAT KONEKSI") {
            if (history.isEmpty()) {
                Text(
                    tr(
                        "Belum ada riwayat; muncul sesudah " +
                            "sesi CONNECT berakhir."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
            } else {
                history.forEach { entry ->
                    HistoryRow(entry)
                }
                OutlinedButton(
                    onClick = {
                        ConnectionHistoryStore.clear(context)
                        history = emptyList()
                    },
                    shape = RoundedCornerShape(
                        LuwakTokens.ButtonRadius
                    ),
                    border = BorderStroke(1.dp, LuwakTokens.Cyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(tr("Hapus Riwayat"), color = LuwakTokens.Cyan)
                }
            }
        }

        Text(
            tr(
                "Widget: tekan lama layar utama > Widget > " +
                    "Luwaklieuk."
            ),
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                .background(LuwakTokens.InnerCard)
                .goldCornerLines(LuwakTokens.ChipRadius)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }

    pendingHostKeyReset?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingHostKeyReset = null },
            title = { Text(tr("Reset fingerprint host key?")) },
            text = {
                Text(
                    "Fingerprint tersimpan untuk " +
                        "${entry.displayTarget} " +
                        "(${entry.fingerprint}) akan dihapus. " +
                        "CONNECT berikutnya menerima host key " +
                        "apa pun yang disajikan server/jaringan " +
                        "dan menyimpannya sebagai yang baru. " +
                        "Lakukan hanya kalau server memang sah " +
                        "berganti/reinstall — kalau host key " +
                        "berubah tanpa kamu ketahui sebabnya, " +
                        "bisa jadi penyadapan (MITM)."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    SshHostKeyStore.reset(context, entry.identity)
                    hostKeys = SshHostKeyStore.loadAll(context)
                    pendingHostKeyReset = null
                }) {
                    Text("Reset", color = LuwakTokens.Danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingHostKeyReset = null }
                ) { Text(tr("Batal")) }
            }
        )
    }
}

@Composable
private fun HostKeyRow(
    entry: SshHostKeyStore.Entry,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .background(LuwakTokens.InnerCard)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            entry.displayTarget,
            color = LuwakTokens.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "${entry.fingerprint} (${entry.keyType})",
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        Text(
            tr("Pertama tersimpan:") + " " + if (entry.firstSeenMillis > 0L) {
                SimpleDateFormat(
                    "dd MMM yyyy HH:mm", Locale("in", "ID")
                ).format(Date(entry.firstSeenMillis))
            } else {
                tr("tidak tercatat")
            },
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        OutlinedButton(
            onClick = onReset,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            border = BorderStroke(1.dp, LuwakTokens.Pink),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(tr("Reset Fingerprint"), color = LuwakTokens.Danger)
        }
    }
}

@Composable
private fun SecurityCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.CardRadius))
            .background(LuwakTokens.Card)
            // 0.1.68: radius disamakan kartu lain (20dp),
            // border netral lama diganti garis emas sudut.
            .goldCornerLines()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun ToggleRow(
    label: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tr(label),
                color = LuwakTokens.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(tr(detail), color = LuwakTokens.Muted, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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
private fun HistoryRow(entry: ConnectionHistoryEntry) {
    val dateFormat = remember {
        SimpleDateFormat("dd MMM HH:mm", Locale("in", "ID"))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .background(LuwakTokens.InnerCard)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            "${entry.configName.ifBlank { "Konfig" }} • " +
                entry.modeLabel,
            color = LuwakTokens.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "${dateFormat.format(Date(entry.startedAtMillis))} • " +
                "durasi ${formatDuration(entry.durationMillis)} • " +
                "↓${formatBytes(entry.downloadBytes)} " +
                "↑${formatBytes(entry.uploadBytes)}",
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        if (entry.endReason.isNotBlank()) {
            Text(
                entry.endReason,
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
        }
    }
}

private fun formatDuration(millis: Long): String {
    val totalSec = millis / 1000
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        "${hours}j ${minutes}m"
    } else if (minutes > 0) {
        "${minutes}m ${seconds}d"
    } else {
        "${seconds}d"
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 ->
        String.format(Locale.US, "%.2f GB", bytes / 1e9)
    bytes >= 1_000_000 ->
        String.format(Locale.US, "%.1f MB", bytes / 1e6)
    bytes >= 1_000 ->
        String.format(Locale.US, "%.1f KB", bytes / 1e3)
    else -> "$bytes B"
}
