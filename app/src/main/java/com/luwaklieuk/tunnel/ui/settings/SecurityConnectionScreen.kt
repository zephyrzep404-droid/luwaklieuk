package com.luwaklieuk.tunnel.ui.settings

import com.luwaklieuk.tunnel.ui.i18n.tr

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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.config.InsecureApprovalStore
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
    var approvedCount by remember {
        mutableStateOf(
            InsecureApprovalStore.approvedCount(context)
        )
    }
    var pendingApprovalReset by remember {
        mutableStateOf(false)
    }
    var pendingHistoryClear by remember {
        mutableStateOf(false)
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
                detail = "Tunnel putus tak terduga: internet " +
                    "diblokir, bukan bocor tanpa VPN.",
                checked = settings.killSwitch,
                onCheckedChange = {
                    update(settings.copy(killSwitch = it))
                }
            )
            ToggleRow(
                label = "Sambung ulang otomatis",
                // 0.2.32 item 16: efek sampingnya ditulis
                // jujur, tidak disembunyikan.
                detail = "Tunnel putus / ping gagal beruntun: " +
                    "sambung ulang sendiri (maks 5 kali). " +
                    "ON juga memaksa Auto Ping Agresif " +
                    "(menimpa Nonaktif/Keep-alive di " +
                    "Pengaturan Auto Ping) selama saklar " +
                    "utama Panel Log Mini ON.",
                checked = settings.autoReconnect,
                onCheckedChange = {
                    update(settings.copy(autoReconnect = it))
                }
            )
            // Tolak QUIC cepat 0.2.71 (mock Chrome reset):
            // Otomatis/Selalu/Mati, berlaku CONNECT
            // berikutnya karena service membaca pengaturan
            // saat connectInBackground mulai.
            QuicRejectChoiceRow(
                selected = settings.quicRejectMode,
                onSelect = {
                    update(settings.copy(quicRejectMode = it))
                }
            )
            // Tolak TCP IPv6 cepat 0.2.72 (mock IPv6 RST):
            // default ON hanya SSH/SlowDNS, berlaku
            // CONNECT berikutnya.
            ToggleRow(
                label = "Tolak TCP IPv6 cepat",
                detail = "Server SSH memakai IPv4. " +
                    "Alamat IPv6 dari DNS aman ditolak " +
                    "seketika supaya Chrome langsung " +
                    "memakai IPv4, bukan reset. IPv6 " +
                    "tetap tidak bocor ke jaringan asli. " +
                    "Hanya SSH/SlowDNS. Berlaku CONNECT " +
                    "berikutnya.",
                checked = settings.ipv6TcpRejectEnabled,
                onCheckedChange = {
                    update(
                        settings.copy(
                            ipv6TcpRejectEnabled = it
                        )
                    )
                }
            )
            // 0.2.32 item 3: toggle Keep-alive lama di sini
            // mati total (tidak ada konsumen di service) —
            // dihapus, diganti teks jujur. Nilai tersimpan
            // lama tidak disentuh/dihapus.
            Text(
                tr(
                    "Keep-alive diatur di Pengaturan Auto " +
                        "Ping (mode/metode/interval), dan " +
                        "saklar utama di Panel Log Mini " +
                        "(Beranda) yang menentukan ping " +
                        "jalan atau tidak. Tidak ada toggle " +
                        "Keep-alive terpisah di sini."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
            Text(
                tr(
                    if (ServerListStore.storageEncrypted) {
                        "Konfig terenkripsi: ON — daftar server " +
                                "tersimpan terenkripsi (Android " +
                                "Keystore), kata sandi/UUID tidak polos."
                    } else {
                        "Konfig terenkripsi: OFF — Keystore " +
                            "gagal di perangkat ini. Data " +
                            "polos lama (bila ada) tetap " +
                            "seperti sebelumnya dan bisa " +
                            "dibaca aplikasi lain yang punya " +
                            "akses root/file, tapi perubahan " +
                            "baru TIDAK lagi ditulis tanpa " +
                            "enkripsi: simpan ditolak sampai " +
                            "enkripsi bisa lagi. Cadangkan " +
                            "konfig dan laporkan ke " +
                            "pengembang."
                    }
                ),
                color = if (ServerListStore.storageEncrypted) {
                    LuwakTokens.Green
                } else {
                    LuwakTokens.Danger
                },
                fontSize = 11.sp
            )
        }

        SecurityCard(title = "PERINGATAN KEAMANAN KONFIG") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        tr(
                            "Konfig yang sudah disetujui " +
                                "tanpa ditanya lagi"
                        ),
                        color = LuwakTokens.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        tr(
                            "Dialog peringatan keamanan " +
                                "(sertifikat / tanpa " +
                                "enkripsi) tidak ditampilkan " +
                                "untuk konfig " +
                                "tersebut. Reset untuk " +
                                "menampilkan peringatan lagi " +
                                "pada CONNECT berikutnya."
                        ) + if (approvedCount > 0) {
                            " (" + approvedCount +
                                " konfig disetujui)"
                        } else {
                            " (belum ada yang disetujui)"
                        },
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp
                    )
                }
                TextButton(
                    onClick = { pendingApprovalReset = true },
                    enabled = approvedCount > 0
                ) {
                    Text(
                        tr("Reset"),
                        color = if (approvedCount > 0) {
                            LuwakTokens.Cyan
                        } else {
                            LuwakTokens.Muted
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        SecurityCard(title = "HOST KEY SSH") {
            var showHostKeyDetail by remember {
                mutableStateOf(false)
            }
            Text(
                tr("Fingerprint server disimpan saat CONNECT " +
                    "pertama dan wajib sama berikutnya — " +
                    "beda = koneksi dibatalkan sebelum " +
                    "kata sandi dikirim (anti-MITM)."),
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
            Text(
                tr(
                    if (showHostKeyDetail) {
                        "Tutup rincian ▴"
                    } else {
                        "Baca rincian ▾"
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
                    tr("Reset hanya kalau server sah berganti/" +
                        "reinstall; sesudah reset, CONNECT " +
                        "berikutnya menyimpan fingerprint baru " +
                        "apa adanya."),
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
                // 0.1.97 selaras mock: Hapus Riwayat teks
                // emas di tengah, keterangan widget di
                // dalam kartu riwayat.
                TextButton(
                    onClick = { pendingHistoryClear = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        tr("Hapus Riwayat"),
                        color = LuwakTokens.Gold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 0.2.32 item 36: teks Widget kartu sendiri,
        // tidak lagi menumpang kartu Riwayat.
        SecurityCard(title = "WIDGET") {
            Text(
                tr(
                    "Tekan lama layar utama > Widget > " +
                        "Luwaklieuk — tombol CONNECT/DISCONNECT " +
                        "cepat + status."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
        }
    }

    if (pendingHistoryClear) {
        AlertDialog(
            onDismissRequest = { pendingHistoryClear = false },
            title = { Text(tr("Hapus riwayat koneksi?")) },
            text = {
                Text(
                    tr(
                        "Semua riwayat koneksi yang tampil " +
                            "di halaman ini akan dihapus dan " +
                            "tidak bisa dikembalikan. Konfig " +
                            "dan koneksi yang sedang jalan " +
                            "tidak diubah."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ConnectionHistoryStore.clear(context)
                    history = emptyList()
                    pendingHistoryClear = false
                }) {
                    Text(
                        tr("Hapus"),
                        color = LuwakTokens.Danger
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingHistoryClear = false }
                ) { Text(tr("Batal")) }
            }
        )
    }

    if (pendingApprovalReset) {
        AlertDialog(
            onDismissRequest = { pendingApprovalReset = false },
            title = {
                Text(tr("Reset persetujuan peringatan keamanan?"))
            },
            text = {
                Text(
                    tr(
                        "Semua konfig yang sudah disetujui " +
                            "tanpa ditanya lagi akan ditanya " +
                            "lagi pada CONNECT berikutnya. " +
                            "Konfig dan koneksi yang sedang " +
                            "jalan tidak diubah."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    InsecureApprovalStore.resetAll(context)
                    approvedCount = 0
                    pendingApprovalReset = false
                }) {
                    Text(tr("Reset"), color = LuwakTokens.Danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingApprovalReset = false }
                ) { Text(tr("Batal")) }
            }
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
                    Text(tr("Reset"), color = LuwakTokens.Danger)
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
    // 0.1.97 selaras mock: dua baris polos (target;
    // fingerprint (tipe) \u00b7 tersimpan tanggal) +
    // Reset Fingerprint teks emas di tengah.
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            entry.displayTarget,
            color = LuwakTokens.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "${entry.fingerprint} (${entry.keyType}) " +
                "\u00b7 " + tr("tersimpan") + " " +
                if (entry.firstSeenMillis > 0L) {
                    SimpleDateFormat(
                        "dd MMM yyyy HH:mm", Locale("in", "ID")
                    ).format(Date(entry.firstSeenMillis))
                } else {
                    tr("tidak tercatat")
                },
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        TextButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                tr("Reset Fingerprint"),
                color = LuwakTokens.Gold,
                fontWeight = FontWeight.Bold
            )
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
            .background(
                LuwakTokens.CardGradientCyanToPink,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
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
private fun QuicRejectChoiceRow(
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            tr("Tolak QUIC cepat bila UDP tidak tersedia"),
            color = LuwakTokens.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            tr(
                "Otomatis: hanya SSH/SlowDNS tanpa UDPGW, " +
                    "sesudah UDPGW terbukti gagal di sesi " +
                    "itu. Chrome langsung memakai TCP. " +
                    "App UDP 443 lain juga gagal cepat dan " +
                    "memakai TCP bila bisa. Bila server " +
                    "punya UDPGW, QUIC diteruskan normal " +
                    "dan tidak ditolak. Berlaku CONNECT " +
                    "berikutnya."
            ),
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "AUTO" to "Otomatis",
                "ALWAYS" to "Selalu",
                "OFF" to "Mati"
            ).forEach { (value, label) ->
                val active = selected == value
                Text(
                    tr(label),
                    color = if (active) {
                        LuwakTokens.Cyan
                    } else {
                        LuwakTokens.Muted
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (active) {
                                LuwakTokens.InnerCard
                            } else {
                                LuwakTokens.Card
                            }
                        )
                        .clickable { onSelect(value) }
                        .padding(
                            horizontal = 10.dp, vertical = 6.dp
                        )
                )
            }
        }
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
    // 0.1.97 selaras mock: satu baris teks (nama emas,
    // sisanya abu-abu); mode + alasan putus tetap ikut
    // supaya tidak ada info jujur yang hilang.
    val rest = " \u00b7 " + entry.modeLabel + " \u00b7 " +
        dateFormat.format(Date(entry.startedAtMillis)) +
        " \u00b7 durasi " + formatDuration(entry.durationMillis) +
        " \u00b7 \u2193" + formatBytes(entry.downloadBytes) +
        " \u2191" + formatBytes(entry.uploadBytes) +
        if (entry.endReason.isNotBlank()) {
            " \u00b7 " + entry.endReason
        } else {
            ""
        }
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            withStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = LuwakTokens.Gold,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(entry.configName.ifBlank { "Konfig" })
            }
            withStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = LuwakTokens.Muted
                )
            ) {
                append(rest)
            }
        },
        fontSize = 11.sp,
        modifier = Modifier.fillMaxWidth()
    )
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
