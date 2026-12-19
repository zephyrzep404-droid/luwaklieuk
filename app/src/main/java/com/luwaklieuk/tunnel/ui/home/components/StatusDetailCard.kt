package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.InternetProof
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Kartu status Home lengkap (0.1.49, mock disetujui user):
 * status + mode, IP tunnel, ping terakhir, durasi sesi,
 * trafik sesi, sisa masa berlaku konfig aktif. Semua nilai
 * nyata dari TunnelLogBus/statistik; yang belum ada tampil
 * "—", cek IP gagal tampil jujur "gagal dicek".
 */
@Composable
fun StatusDetailCard(
    state: HomeUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onEditClick: () -> Unit,
    onRefreshIp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.isConnected) {
        while (state.isConnected) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val modeLabel = state.config?.mode?.label ?: state.selectedMode.label
    val statusLine = when (state.connectionState) {
        ConnectionState.CONNECTED -> when (state.internetProof) {
            InternetProof.VERIFIED ->
                "🟢 CONNECTED · $modeLabel · internet OK"
            InternetProof.CHECKING ->
                "🟡 CONNECTED · $modeLabel · tes internet…"
            InternetProof.UNPROVEN ->
                "🟡 CONNECTED · $modeLabel · internet belum terbukti"
        }
        ConnectionState.CONNECTING -> "🟡 CONNECTING · $modeLabel"
        ConnectionState.DISCONNECTING -> "🟡 DISCONNECTING · $modeLabel"
        ConnectionState.DISCONNECTED -> "🔴 DISCONNECTED · $modeLabel"
    }
    // IP + provider (0.1.72 provider tampil lagi, revisi
    // C1): sebelum connect jaringan asli, sesudah connect
    // tunnel, gagal tampil jujur + alasannya. 0.1.76
    // (audit 1): HANYA di kartu ini (dihapus dari kartu
    // Trafik) dan selalu tampil walau kartu dilipat,
    // supaya tombol Refresh IP tidak yatim tanpa IP-nya.
    fun providerSuffix(provider: String?): String =
        provider?.takeIf { it.isNotBlank() }
            ?.let { " · $it" } ?: ""
    val ipLine = when {
        state.isConnected && state.tunnelIp == null -> "IP: mengecek…"
        state.isConnected && state.tunnelIp?.isEmpty() == true ->
            "IP: gagal dicek" + (state.tunnelIpError?.let { " ($it)" } ?: "")
        state.isConnected -> "IP: ${state.tunnelIp}" +
            providerSuffix(state.tunnelProvider)
        state.localIp == null -> "IP: mengecek…"
        state.localIp.isEmpty() ->
            "IP: gagal dicek" + (state.localIpError?.let { " ($it)" } ?: "")
        else -> "IP: ${state.localIp}" +
            providerSuffix(state.localProvider) +
            if (state.localIpStale) {
                val jam = state.localIpCheckedAtMs?.let {
                    SimpleDateFormat("HH:mm", Locale.US)
                        .apply {
                            timeZone =
                                TimeZone.getTimeZone("Asia/Jakarta")
                        }.format(Date(it))
                }
                " (terakhir ${jam ?: "—"}, mengecek…)"
            } else {
                ""
            }
    }
    val pingLine = when {
        !state.isConnected -> "Ping: —"
        state.lastPingMs == null -> "Ping: —"
        state.lastPingMs < 0L -> "Ping: gagal"
        else -> "Ping: ${state.lastPingMs} ms"
    }
    val durationLine = if (state.isConnected &&
        state.sessionStartedAtMs != null
    ) {
        val seconds = ((nowMs - state.sessionStartedAtMs) / 1000L)
            .coerceAtLeast(0L)
        "Durasi: %02d:%02d:%02d".format(
            seconds / 3600, (seconds % 3600) / 60, seconds % 60
        )
    } else {
        "Durasi: —"
    }
    val stats = state.stats
    val trafficLine = if (stats != null) {
        "Trafik sesi: ↓ ${formatStatusBytes(stats.totalDownloadBytes)}" +
            " · ↑ ${formatStatusBytes(stats.totalUploadBytes)}"
    } else {
        "Trafik sesi: —"
    }
    val expiresAt = state.config?.expiresAtEpochMs ?: 0L
    // 0.1.95 (permintaan conk): posisi Kedaluwarsa dan
    // IP ditukar — Kedaluwarsa di atas (posisi IP lama),
    // IP di bawah dekat Refresh IP (posisi Kedaluwarsa
    // lama). Keduanya SELALU tampil walau kartu dilipat,
    // supaya peringatan kedaluwarsa langsung kelihatan
    // dan Refresh IP tidak yatim tanpa IP-nya.
    val expiryText: String? = if (expiresAt > 0L) {
        val remainingMs = expiresAt - nowMs
        if (remainingMs <= 0L) {
            tr("⚠ Sudah kedaluwarsa")
        } else {
            val days = remainingMs / 86_400_000L
            val hours = (remainingMs % 86_400_000L) / 3_600_000L
            val english = LuwakI18n.isEnglish
            val format = SimpleDateFormat(
                "dd MMM yyyy HH:mm",
                if (english) Locale.ENGLISH else Locale("in", "ID")
            )
            format.timeZone = TimeZone.getTimeZone("Asia/Jakarta")
            val whenText = format.format(Date(expiresAt))
            if (english) {
                "⚠ Expires $whenText WIB · ${days}d ${hours}h left"
            } else {
                "⚠ Kedaluwarsa $whenText WIB · sisa " +
                    "${days} hari ${hours} jam"
            }
        }
    } else {
        null
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.InnerCard,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .goldCornerLines(LuwakTokens.ChipRadius)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded() },
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = statusLine,
                color = LuwakTokens.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style
                    .TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (expanded) "\u2303" else "\u2304",
                color = LuwakTokens.Cyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(3.dp))
        expiryText?.let { text ->
            Text(
                text = text,
                color = LuwakTokens.Danger,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style
                    .TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (expanded) {
        // 0.1.76 (audit 2): dulu satu baris panjang
        // kepotong tepi kanan; sekarang dua baris, masing-
        // masing ellipsis rapi bila tetap tidak muat.
        Text(
            text = "$pingLine · $durationLine",
            color = LuwakTokens.White,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style
                .TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = trafficLine,
            color = LuwakTokens.White,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style
                .TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        }
        Text(
            text = ipLine,
            color = LuwakTokens.White,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style
                .TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        // Ikon pensil 0.1.61 (permintaan user): membuka
        // editor manual jalur chip mode yang sama. Label
        // jujur (0.1.68): ada konfig aktif = edit konfig
        // aktif; belum ada = buat konfig baru mode
        // terpilih, bukan "edit" sesuatu yang belum ada.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 0.1.86 (D1, mock disetujui conk): nama
            // konfig aktif pindah ke kiri bawah kartu
            // ini, sejajar Refresh IP + pensil; nama
            // panjang ellipsis satu baris.
            Text(
                text = state.config?.fileName ?: "",
                color = LuwakTokens.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style
                    .TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = if (state.ipRefreshing) {
                    tr("↻ Mengecek…")
                } else {
                    tr("↻ Refresh IP")
                },
                color = LuwakTokens.Cyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clickable {
                        if (!state.ipRefreshing) onRefreshIp()
                    }
                    .padding(end = 8.dp)
            )
            Icon(
                imageVector = LuwakIcons.Edit,
                contentDescription = if (state.config != null) {
                    tr("Edit konfig aktif")
                } else {
                    "Buat konfig baru ${state.selectedMode.label}"
                },
                tint = LuwakTokens.Cyan,
                modifier = Modifier
                    .size(20.dp)
                    .clickable { onEditClick() }
                    .padding(2.dp)
            )
        }
    }
}

private fun formatStatusBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
