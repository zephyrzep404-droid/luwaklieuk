package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.InternetProof
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.theme.ResolvedTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Home ringkas 0.1.111 (mock v3 revisi 2 disetujui conk):
 * status satu baris + tombol CONNECT/DISCONNECT lebar,
 * kartu Jalur Terpilih (konfig aktif menyatu sebagai baris
 * memanjang, bukan kartu sendiri), kartu Trafik (grafik +
 * download/upload teks kecil + ping/durasi/sesi). Semua
 * kartu bisa ditutup-buka dari judulnya. Nilai nyata saja;
 * yang belum ada tampil "—"/"mengecek…"/"gagal dicek".
 */

/**
 * v0.3.31 (mock conk): status kecil pojok kanan atas
 * header — titik + CONNECTED/DISCONNECTED dalam pill
 * garis hijau terang yang bergerak cepat mengelilingi
 * teks (satu putaran ~1,15 detik). Garis digambar di
 * dalam batas pill (inset setengah ketebalan), tidak
 * ada garis keluar/cacat. Warna titik sama persis
 * baris status lama; arti titik tetap TalkBack.
 */
@Composable
fun HomeStatusPill(state: HomeUiState, modifier: Modifier = Modifier) {
    val dotColor = when (state.connectionState) {
        ConnectionState.CONNECTED ->
            if (state.internetProof == InternetProof.VERIFIED) {
                LuwakTokens.Green
            } else {
                LuwakTokens.Gold
            }
        ConnectionState.CONNECTING,
        ConnectionState.DISCONNECTING -> LuwakTokens.Gold
        ConnectionState.DISCONNECTED -> LuwakTokens.Danger
    }
    val legendText = when (state.connectionState) {
        ConnectionState.CONNECTED ->
            if (state.internetProof == InternetProof.VERIFIED) {
                tr("titik hijau: internet terbukti")
            } else {
                tr("titik emas: internet belum terbukti")
            }
        ConnectionState.CONNECTING ->
            tr("titik emas: sedang menghubungkan")
        ConnectionState.DISCONNECTING ->
            tr("titik emas: sedang memutus koneksi")
        ConnectionState.DISCONNECTED ->
            tr("titik merah: belum terhubung")
    }
    val transition = rememberInfiniteTransition(label = "statusPill")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "statusPillPhase"
    )
    val bright = Color(0xFF00FF66)
    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription =
                    "${state.statusText}. $legendText"
            }
            .clip(RoundedCornerShape(50))
            .background(LuwakTokens.InnerCard),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 2.dp.toPx()
            val inset = stroke / 2f
            val radius = (size.height / 2f) - inset
            val path = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = inset,
                        top = inset,
                        right = size.width - inset,
                        bottom = size.height - inset,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                )
            }
            // Garis dasar hijau redup diam.
            drawPath(
                path, bright.copy(alpha = 0.35f),
                style = Stroke(width = stroke)
            )
            // Segmen hijau terang bergerak cepat
            // mengelilingi teks.
            val measure = PathMeasure()
            measure.setPath(path, false)
            val length = measure.length
            if (length > 0f) {
                val segment = Path()
                val start = phase * length
                val segLen = length * 0.35f
                if (start + segLen <= length) {
                    measure.getSegment(start, start + segLen, segment, true)
                } else {
                    measure.getSegment(start, length, segment, true)
                    val rest = Path()
                    measure.getSegment(
                        0f, start + segLen - length, rest, true
                    )
                    segment.addPath(rest)
                }
                drawPath(
                    segment, bright,
                    style = Stroke(
                        width = stroke,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(
                horizontal = 10.dp, vertical = 5.dp
            )
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.dp, LuwakTokens.White, CircleShape)
            )
            Text(
                text = state.statusText,
                color = LuwakTokens.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun JalurConfigCard(
    state: HomeUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onEditClick: () -> Unit,
    onRefreshIp: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember {
        mutableLongStateOf(System.currentTimeMillis())
    }
    var certDetailOpen by remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val expiresAt = state.config?.expiresAtEpochMs ?: 0L
    // Sisa masa aktif absolut harus ikut berjalan
    // juga saat DISCONNECTED (dulu nowMs hanya
    // berdetak saat CONNECTED, sisa tampil basi
    // selama Home terbuka). 30 detik cukup untuk
    // presisi jam yang ditampilkan.
    LaunchedEffect(expiresAt) {
        if (expiresAt > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }
    val jalur = state.config?.jalur
    fun providerSuffix(provider: String?): String =
        provider?.takeIf { it.isNotBlank() }
            ?.let { " · $it" } ?: ""
    fun staleSuffix(stale: Boolean, checkedAtMs: Long?): String {
        if (!stale) return ""
        val jam = checkedAtMs?.let {
            SimpleDateFormat("HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Jakarta")
            }.format(Date(it))
        }
        return tr(" (terakhir ${jam ?: "—"}, mengecek…)")
    }
    // Dua baris IP (0.1.112): tunnel + provider kartu
    // aktif, masing-masing akurat dari jalurnya sendiri.
    val tunnelIpLine = when {
        !state.isConnected ->
            tr("IP tunnel: — (belum terhubung)")
        state.tunnelIp == null -> tr("IP tunnel: mengecek…")
        state.tunnelIp.isEmpty() ->
            tr("IP tunnel: gagal dicek") +
                (state.tunnelIpError?.let { " ($it)" } ?: "")
        else -> "IP tunnel: ${state.tunnelIp}" +
            providerSuffix(state.tunnelProvider) +
            staleSuffix(
                state.tunnelIpStale, state.tunnelIpCheckedAtMs
            )
    }
    // 0.2.74 IP akurat: IP lama TIDAK tampil seolah
    // berlaku saat jaringan berubah/mengecek/offline.
    val providerIpLine = when {
        state.localIpError?.contains("tidak ada jaringan") == true ->
            tr("IP provider: tidak ada jaringan")
        state.localIpStale || state.providerIpRefreshing ->
            "IP provider" +
                (state.localIpSource?.let { " (${tr(it)})" } ?: "") +
                tr(": mengecek jaringan baru…")
        state.localIp == null -> tr("IP provider: mengecek…")
        state.localIp.isEmpty() ->
            tr("IP provider: gagal dicek") +
                (state.localIpError?.let { " ($it)" } ?: "")
        else -> "IP provider" +
            (state.localIpSource?.let { " (${tr(it)})" } ?: "") +
            ": ${state.localIp}" +
            providerSuffix(state.localProvider)
    }
    // Masa aktif SELALU tampil (0.2.1, koreksi conk):
    // dulu baris ini hilang diam-diam kalau konfig tidak
    // membawa expiry absolut .lwk. Angka relatif
    // (expiredInDays) dibaca apa adanya di bawah —
    // lihat audit ulang nomor 9.
    val expiredInDays = state.config?.expiredInDays
    // Audit v0.2.32: sisa >3 hari netral tanpa ⚠ (dulu
    // "⚠ Kedaluwarsa … sisa 30 hari" terbaca sudah habis),
    // ⚠ kuning hanya sisa <=3 hari, merah hanya sudah
    // lewat.
    var expiryColor = LuwakTokens.Muted
    val expiryText: String = when {
        expiresAt > 0L -> {
            val remainingMs = expiresAt - nowMs
            if (remainingMs <= 0L) {
                expiryColor = LuwakTokens.Danger
                tr("Sudah kedaluwarsa")
            } else {
                val days = remainingMs / 86_400_000L
                val hours =
                    (remainingMs % 86_400_000L) / 3_600_000L
                val english = LuwakI18n.isEnglish
                val format = SimpleDateFormat(
                    "dd MMM yyyy HH:mm",
                    if (english) {
                        Locale.ENGLISH
                    } else {
                        Locale("in", "ID")
                    }
                )
                format.timeZone =
                    TimeZone.getTimeZone("Asia/Jakarta")
                val whenText = format.format(Date(expiresAt))
                val soon = remainingMs <= 3L * 86_400_000L
                if (soon) expiryColor = LuwakTokens.Warning
                val warn = if (soon) "⚠ " else ""
                if (english) {
                    warn + "Active until $whenText WIB · " +
                        "${days}d ${hours}h left"
                } else {
                    warn + "Masa aktif s.d. $whenText WIB · " +
                        "sisa ${days} hari ${hours} jam"
                }
            }
        }
        expiredInDays != null -> {
            // Audit ulang nomor 9: expiredInDays
            // adalah angka relatif statis dari file
            // konfig/impor — tidak ada tanggal akhir
            // dan tidak ada tanggal jangkar, jadi
            // sisa nyatanya TIDAK bisa dihitung dan
            // angka yang sama tampil selamanya.
            // Dulu ditulis "sisa X hari" (merah/
            // kuning seolah mendesak, "sudah habis"
            // untuk 0) padahal CONNECT hanya
            // diblokir expiry absolut. Sekarang
            // netral dan disebut apa adanya.
            if (LuwakI18n.isEnglish) {
                "Active period: config states " +
                    "$expiredInDays day(s) (relative, " +
                    "no end date) — actual time left " +
                    "unknown; this number is not used " +
                    "by the app to block CONNECT."
            } else {
                tr(
                    "Masa aktif: konfig menyebut " +
                        "$expiredInDays hari (relatif, " +
                        "tanpa tanggal akhir) — sisa " +
                        "nyata tidak diketahui; angka " +
                        "ini tidak dipakai aplikasi " +
                        "untuk memblokir CONNECT."
                )
            }
        }
        state.config == null ->
            tr("Masa aktif: — (belum ada konfig)")
        else ->
            tr("Masa aktif: tidak diatur di konfig ini")
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 0.1.115 mock koreksi nomor 1: kartu tanpa
            // garis keliling/latar gelap, sudut emas saja.
            .goldCornerLines()
            .padding(
                horizontal = 11.dp,
                vertical = if (expanded) 9.dp else 5.dp
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onToggleExpanded() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tr("JALUR TERPILIH"),
                    color = LuwakTokens.Gold,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = if (jalur == null) {
                        tr("Belum ada konfig aktif")
                    } else {
                        jalur.modeText +
                            if (jalur.layersText.isBlank()) {
                                ""
                            } else {
                                " › " + tr(jalur.layersText)
                            }
                    },
                    color = if (jalur?.engineReady == false) {
                        LuwakTokens.Danger
                    } else {
                        LuwakTokens.White
                    },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    // 0.1.112: membungkus penuh, tidak
                    // kepotong titik-titik (mock perbaikan).
                    softWrap = true
                )
                if (state.v2rayOptionsPending) {
                    // Audit ulang nomor 8: Jalur di
                    // atas sudah mengikuti opsi V2Ray
                    // sementara Home — sebut statusnya
                    // di kartu ini juga, bukan hanya
                    // label di atas chip, supaya tidak
                    // terbaca sebagai isi konfig
                    // tersimpan.
                    Text(
                        tr(
                            "termasuk opsi V2Ray " +
                                "sementara — belum " +
                                "tersimpan ke konfig"
                        ),
                        color = LuwakTokens.Gold,
                        fontSize = 10.5.sp,
                        softWrap = true
                    )
                }
            }
            if (jalur != null) {
                Text(
                    jalur.protocolBadge,
                    color = LuwakTokens.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                if (jalur.protocolBadge == "UDP") {
                                    listOf(
                                        LuwakTokens.Cyan
                                            .copy(alpha = 0.55f),
                                        LuwakTokens.Pink
                                            .copy(alpha = 0.75f)
                                    )
                                } else {
                                    listOf(
                                        LuwakTokens.Pink
                                            .copy(alpha = 0.75f),
                                        LuwakTokens.Cyan
                                            .copy(alpha = 0.55f)
                                    )
                                }
                            ),
                            RoundedCornerShape(99.dp)
                        )
                        .border(
                            1.dp,
                            LuwakTokens.GoldSolid,
                            RoundedCornerShape(99.dp)
                        )
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            CollapseChevron(expanded = expanded)
        }
        if (expanded) {
            if (jalur != null && jalur.certText.isNotBlank()) {
                // Sertifikat pilihan 1 conk (0.2.1): ringkas
                // satu baris ikon perisai di Home, status
                // jujur tetap kelihatan; ketuk "detail"
                // membuka keterangan penuh, peringatan saat
                // CONNECT dan keterangan editor tetap.
                val certShort = when {
                    jalur.certText.contains("verifikasi OFF") ->
                        "Sertifikat: verifikasi OFF " +
                            "(allowInsecure)"
                    jalur.certText.contains(
                        "hostname terverifikasi"
                    ) && !jalur.certText.contains("TIDAK") ->
                        "Sertifikat: CA sistem · " +
                            "hostname terverifikasi"
                    else ->
                        "Sertifikat: CA sistem · " +
                            "hostname belum terverifikasi"
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement =
                        Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = LuwakIcons.Security,
                        contentDescription = null,
                        tint = LuwakTokens.Gold,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = tr(certShort),
                        color = LuwakTokens.White,
                        fontSize = 11.sp,
                        // 0.2.17: ekor pembeda keamanan
                        // tidak boleh hilang kepotong.
                        maxLines = 2,
                        softWrap = true,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = tr("rincian"),
                        color = LuwakTokens.Cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable {
                                certDetailOpen = !certDetailOpen
                            }
                            .padding(
                                horizontal = 8.dp, vertical = 11.dp
                            )
                            .wrapContentHeight(
                                Alignment.CenterVertically
                            )
                    )
                }
                if (certDetailOpen) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tr(jalur.certText),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp,
                        softWrap = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                LuwakTokens.InnerCard,
                                RoundedCornerShape(8.dp)
                            )
                            .border(
                                1.dp,
                                LuwakTokens.Gold.copy(alpha = 0.45f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(
                                horizontal = 7.dp, vertical = 4.dp
                            )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        LuwakTokens.Gold.copy(alpha = 0.25f)
                    )
            )
            Spacer(Modifier.height(6.dp))
            // Konfig aktif menyatu: baris memanjang
            // kiri-kanan, bukan kartu sendiri (mock v3-2).
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    // Kosong: penjelas menunjuk tab
                    // Konfig (0.2.40 point 6) — impor/
                    // tambah konfig ada di sana, bukan
                    // drawer garis tiga (drawer hanya
                    // mode + Tentang).
                    text = state.config?.fileName
                        ?.takeIf { it.isNotBlank() }
                        ?: tr(
                            "Belum ada konfig aktif. " +
                                "Tambah atau impor " +
                                "konfig di tab Konfig."
                        ),
                    color = LuwakTokens.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    // Nama file panjang membungkus 2 baris,
                    // bukan kepotong ellipsis satu baris.
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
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
                        .size(48.dp)
                        .clickable { onEditClick() }
                        .padding(14.dp)
                )
            }
            Text(
                text = expiryText,
                color = expiryColor,
                fontSize = 11.sp,
                fontWeight = if (
                    expiryColor == LuwakTokens.Muted
                ) {
                    FontWeight.Normal
                } else {
                    FontWeight.Bold
                },
                // 0.2.17: sisa masa aktif terbaca penuh.
                // Penjelas relatif nomor 9 lebih
                // panjang — 3 baris supaya ekornya
                // ("tidak memblokir CONNECT") tidak
                // kepotong di layar sempit.
                maxLines = 3,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = tunnelIpLine,
                color = LuwakTokens.White,
                fontSize = 11.sp,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = providerIpLine,
                    color = LuwakTokens.White,
                    fontSize = 11.sp,
                    softWrap = true,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                val refreshing = state.ipRefreshing ||
                    state.providerIpRefreshing
                Text(
                    text = if (refreshing) {
                        tr("↻ Mengecek…")
                    } else {
                        tr("↻ Perbarui IP")
                    },
                    color = LuwakTokens.Cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        // Refresh selalu bisa dipaksa
                        // (0.2.16), membatalkan cek berjalan.
                        .clickable { onRefreshIp() }
                        .padding(
                            horizontal = 8.dp, vertical = 11.dp
                        )
                        .wrapContentHeight(
                            Alignment.CenterVertically
                        )
                )
            }
        }
    }
}

@Composable
fun TrafficRingkasCard(
    state: HomeUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val downHistory = RingkasTrafficHistory.down
    val upHistory = RingkasTrafficHistory.up
    val stats = state.stats
    LaunchedEffect(stats, state.isConnected) {
        if (!state.isConnected) {
            downHistory.clear()
            upHistory.clear()
        } else if (stats != null) {
            downHistory.add(stats.downloadBytesPerSec)
            upHistory.add(stats.uploadBytesPerSec)
            while (downHistory.size > 60) downHistory.removeAt(0)
            while (upHistory.size > 60) upHistory.removeAt(0)
        }
    }
    var nowMs by remember {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(state.isConnected) {
        while (state.isConnected) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val pingText = when {
        !state.isConnected -> "Ping —"
        state.lastPingMs == null -> "Ping —"
        state.lastPingMs < 0L -> "Ping gagal"
        else -> "Ping ${state.lastPingMs} ms"
    }
    val durationText = if (state.isConnected &&
        state.sessionStartedAtMs != null
    ) {
        val seconds = ((nowMs - state.sessionStartedAtMs) / 1000L)
            .coerceAtLeast(0L)
        "Durasi %02d:%02d:%02d".format(
            seconds / 3600, (seconds % 3600) / 60, seconds % 60
        )
    } else {
        "Durasi —"
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 0.1.115 mock koreksi nomor 1: transparan,
            // sudut emas saja.
            .goldCornerLines(LuwakTokens.CardRadius)
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onToggleExpanded() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = tr("TRAFIK"),
                color = LuwakTokens.Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "$pingText · $durationText",
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            CollapseChevron(expanded = expanded)
        }
        if (expanded) {
            Spacer(Modifier.height(4.dp))
            // Legenda grafik (sebaiknya audit ulang):
            // warna titik = warna garis Canvas di
            // bawah (cyan download, pink upload),
            // bukan sekadar label kotak rate.
            Row(
                horizontalArrangement =
                    Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrafficLegendItem(
                    color = LuwakTokens.Cyan,
                    label = "↓ " + tr("Download")
                )
                TrafficLegendItem(
                    color = LuwakTokens.Pink,
                    label = "↑ " + tr("Upload")
                )
            }
            Spacer(Modifier.height(4.dp))
            Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .background(
                        LuwakTokens.LogBackground,
                        RoundedCornerShape(10.dp)
                    )
            ) {
                val maxValue = maxOf(
                    downHistory.maxOrNull() ?: 0L,
                    upHistory.maxOrNull() ?: 0L,
                    1L
                ).toFloat()
                fun drawLine(
                    values: List<Long>,
                    color: Color
                ) {
                    if (values.size < 2) return
                    val stepX = size.width / 59f
                    val path = Path()
                    values.forEachIndexed { index, value ->
                        val x = size.width -
                            (values.size - 1 - index) * stepX
                        val y = size.height -
                            (value.toFloat() / maxValue) *
                            (size.height - 8f) - 4f
                        if (index == 0) {
                            path.moveTo(x, y)
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                    drawPath(path, color, style = Stroke(width = 3f))
                }
                drawLine(downHistory, LuwakTokens.Cyan)
                drawLine(upHistory, LuwakTokens.Pink)
            }
            if (downHistory.size < 2) {
                Text(
                    text = tr(
                        if (state.isConnected) {
                            "Mengumpulkan data trafik…"
                        } else {
                            "Belum ada trafik — grafik " +
                                "muncul sesudah CONNECTED."
                        }
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RateColumn(
                    label = "↓ DOWNLOAD",
                    value = stats?.let {
                        "${formatRingkasBytes(it.downloadBytesPerSec)}/s"
                    } ?: "—",
                    session = stats?.let {
                        "Sesi ↓ " +
                            formatRingkasBytes(it.totalDownloadBytes)
                    } ?: "Sesi ↓ —",
                    accent = LuwakTokens.Cyan,
                    modifier = Modifier.weight(1f)
                )
                RateColumn(
                    label = "↑ UPLOAD",
                    value = stats?.let {
                        "${formatRingkasBytes(it.uploadBytesPerSec)}/s"
                    } ?: "—",
                    session = stats?.let {
                        "Sesi ↑ " +
                            formatRingkasBytes(it.totalUploadBytes)
                    } ?: "Sesi ↑ —",
                    accent = LuwakTokens.Pink,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Satu entri legenda grafik Trafik: titik warna
 * garis + label arahnya. */
@Composable
private fun TrafficLegendItem(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = LuwakTokens.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RateColumn(
    label: String,
    value: String,
    session: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    // Kotak rate ringkas (mock perbaikan 0.1.112):
    // label + angka sebaris, padding tipis, teks kecil;
    // ruangnya diberikan ke grafik Trafik yang membesar.
    Column(
        modifier = modifier
            .background(
                LuwakTokens.Card,
                RoundedCornerShape(8.dp)
            )
            .border(
                1.dp,
                LuwakTokens.CardBorder.copy(alpha = 0.5f),
                RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                color = accent,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = value,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = session,
            color = LuwakTokens.Muted,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Ikon panah tutup-buka pilihan conk (0.2.5,
 * foto acuan nomor 2): segitiga emas polos
 * kecil tanpa lingkaran tanpa pil, di tepi
 * kanan kartu, berputar saat kartu
 * ditutup/dibuka. Area sentuh mengikuti baris
 * judul kartu yang bisa diketuk.
 */
@Composable
fun CollapseChevron(
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "collapseChevronRotation"
    )
    Text(
        text = "\u25BC",
        color = LuwakTokens.Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Black,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .padding(start = 10.dp, end = 2.dp)
            .graphicsLayer(
                rotationZ = rotation
            )
    )
}

private fun formatRingkasBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

private object RingkasTrafficHistory {
    val down = mutableStateListOf<Long>()
    val up = mutableStateListOf<Long>()
}
