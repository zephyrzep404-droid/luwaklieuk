package com.luwaklieuk.tunnel.ui.settings

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.settings.AUTO_PING_MAX_RECONNECT_ATTEMPTS
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.settings.AutoPingMethod
import com.luwaklieuk.tunnel.core.settings.AutoPingMode
import com.luwaklieuk.tunnel.core.settings.AutoPingSettings
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Pengaturan Auto Ping (0.1.31, drawer PENGATURAN
 * > Auto Ping), gaya neon cyan-pink Luwaklieuk.
 *
 * Mode Nonaktif/Keep-alive/Reset/Agresif, metode
 * STUN/DNS/TCP/HTTP, target STUN + URL, interval, batas
 * waktu, ambang kegagalan, jeda coba ulang — semua nyata:
 * disimpan persisten (AppSettingsStore) dan dibaca service
 * tiap siklus, jadi perubahan saat terhubung biasanya
 * mulai berlaku siklus berikutnya. Hasil ping tampil di
 * log Home; ping gagal belum tentu tunnel putus (bisa
 * target/server/jaringan), teks halaman tidak mengklaim
 * mutlak (batch 5 kelompok C).
 *
 * Catatan jujur di halaman: STUN butuh UDP umum (mode SSH
 * + SlowDNS hanya DNS port 53), sambung ulang Reset/
 * Agresif dibatasi [AUTO_PING_MAX_RECONNECT_ATTEMPTS] kali
 * berturut-turut tanpa ping sukses.
 */
/**
 * Mode Auto Ping efektif yang BENAR-BENAR jalan di
 * service, cermin persis
 * LuwakVpnService.effectiveAutoPingSettings (0.2.32
 * item 3 — kalau logika service berubah, cermin ini
 * wajib ikut): saklar utama Panel Log Mini OFF =
 * Nonaktif sungguhan; saklar utama ON + Sambung ulang
 * otomatis ON menimpa Nonaktif/Keep-alive jadi Agresif;
 * saklar utama ON + mode Nonaktif saja = Keep-alive.
 */
internal fun effectiveAutoPingMode(
    context: Context,
    storedMode: AutoPingMode
): AutoPingMode {
    if (!AppSettingsStore.readAutoPingMasterEnabled(context)) {
        return AutoPingMode.OFF
    }
    val connection =
        AppSettingsStore.readConnectionSettings(context)
    return when {
        connection.autoReconnect &&
            (storedMode == AutoPingMode.OFF ||
                storedMode == AutoPingMode.KEEP_ALIVE) ->
            AutoPingMode.AGGRESSIVE
        storedMode == AutoPingMode.OFF ->
            AutoPingMode.KEEP_ALIVE
        else -> storedMode
    }
}

@Composable
fun AutoPingSettingsScreen(
    onSaved: (AutoPingSettings) -> Unit,
    modifier: Modifier = Modifier,
    // 0.2.32 item 15: MainActivity memakai ini untuk
    // dialog "perubahan belum disimpan" saat back/header
    // kembali ditekan. Default no-op = pemanggil lama aman.
    onDirtyChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var settings by remember {
        mutableStateOf(AppSettingsStore.readAutoPingSettings(context))
    }
    var stunPortText by remember {
        mutableStateOf(settings.stunPort.toString())
    }
    var intervalText by remember {
        mutableStateOf(settings.intervalSec.toString())
    }
    var timeoutText by remember {
        mutableStateOf(settings.timeoutSec.toString())
    }
    var thresholdText by remember {
        mutableStateOf(settings.failThreshold.toString())
    }
    var retryDelayText by remember {
        mutableStateOf(settings.retryDelaySec.toString())
    }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeIsError by remember { mutableStateOf(false) }
    // Snapshot tersimpan terakhir untuk deteksi
    // perubahan belum-disimpan (item 15).
    var savedSettings by remember { mutableStateOf(settings) }
    val candidate = settings.copy(
        stunPort = stunPortText.toIntOrNull() ?: -1,
        intervalSec = intervalText.toIntOrNull() ?: -1,
        timeoutSec = timeoutText.toIntOrNull() ?: -1,
        failThreshold = thresholdText.toIntOrNull() ?: -1,
        retryDelaySec = retryDelayText.toIntOrNull() ?: -1
    )
    val dirty = candidate != savedSettings
    LaunchedEffect(dirty) { onDirtyChanged(dirty) }
    // Keadaan penimpa mode (item 3), dibaca sekali saat
    // halaman dibuka: saklar utama Panel Log Mini +
    // Sambung ulang otomatis.
    val masterEnabled = remember {
        AppSettingsStore.readAutoPingMasterEnabled(context)
    }
    val autoReconnect = remember {
        AppSettingsStore.readConnectionSettings(context)
            .autoReconnect
    }
    val effectiveMode = effectiveAutoPingMode(
        context, settings.mode
    )

    fun applySettings(next: AutoPingSettings) {
        settings = next
        stunPortText = next.stunPort.toString()
        intervalText = next.intervalSec.toString()
        timeoutText = next.timeoutSec.toString()
        thresholdText = next.failThreshold.toString()
        retryDelayText = next.retryDelaySec.toString()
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
        Text(
            tr(
                "Ping berkala lewat tunnel, hasil tampil di log " +
                    "Beranda. Perubahan di halaman ini wajib " +
                    "Simpan — keluar tanpa Simpan, perubahan " +
                    "dibuang. Sesudah Simpan biasanya mulai " +
                    "berlaku pada siklus ping berikutnya walau " +
                    "terhubung; hasil ping sendiri tergantung " +
                    "mode, server, dan jaringan, jadi ping " +
                    "gagal belum tentu tunnel putus."
            ),
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )

        // 0.1.97 selaras mock persis: mode chip sebaris
        // + keterangan mode terpilih saja (sebelumnya 4
        // baris radio bertumpuk, keterangan semua tampil).
        SettingsCard(title = "MODE AUTO PING") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AutoPingMode.entries.forEach { mode ->
                    MethodChip(
                        label = tr(mode.label),
                        selected = settings.mode == mode,
                        onClick = {
                            settings = settings.copy(mode = mode)
                            notice = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                tr(
                    when (settings.mode) {
                        AutoPingMode.OFF ->
                            "Nonaktif di sini saja belum " +
                                "mematikan ping: saklar utama " +
                                "di Panel Log Mini (Beranda) " +
                                "yang menentukan."
                        AutoPingMode.KEEP_ALIVE ->
                            "Ping berkala, hasil di log. Mode " +
                                "ini tidak memicu sambung ulang " +
                                "walau ping gagal — koneksi " +
                                "tetap bisa putus karena sebab " +
                                "lain (jaringan/server)."
                        AutoPingMode.RESET ->
                            "Gagal mencapai ambang berturut-turut " +
                                "\u2192 aplikasi mencoba sambung " +
                                "ulang tunnel; berhasil atau " +
                                "tidak tergantung jaringan/server."
                        AutoPingMode.AGGRESSIVE ->
                            "Seperti Reset, plus mencoba ulang " +
                                "berkala bila sambung ulangnya " +
                                "gagal, sampai batas percobaan."
                    }
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                tr(
                    when {
                        !masterEnabled ->
                            "Saklar utama Panel Log Mini OFF " +
                                "— efektif: Nonaktif. Mode " +
                                "apa pun di sini tidak jalan " +
                                "sampai saklar utama ON."
                        effectiveMode != settings.mode &&
                            autoReconnect ->
                            "Efektif: ${effectiveMode.label} " +
                                "(bukan ${settings.mode.label}) " +
                                "— Sambung ulang otomatis ON " +
                                "memaksa Auto Ping Agresif."
                        effectiveMode != settings.mode ->
                            "Efektif: ${effectiveMode.label} " +
                                "(bukan ${settings.mode.label}) " +
                                "— saklar utama Panel Log " +
                                "Mini ON menimpa Nonaktif " +
                                "jadi Keep-alive."
                        else ->
                            "Efektif: ${effectiveMode.label}."
                    }
                ),
                color = if (effectiveMode != settings.mode) {
                    LuwakTokens.Gold
                } else {
                    LuwakTokens.Muted
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        SettingsCard(title = "METODE PING") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutoPingMethod.entries.forEach { method ->
                    MethodChip(
                        label = method.label,
                        selected = settings.method == method,
                        onClick = {
                            settings = settings.copy(method = method)
                            notice = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (settings.method) {
                    AutoPingMethod.STUN ->
                        "UDP ke server STUN lewat tunnel. Butuh UDP " +
                            "umum — di SSH/SlowDNS gagal jujur, " +
                            "pakai DNS/TCP/HTTP."
                    AutoPingMethod.DNS ->
                        "Query DNS (UDP 53) lewat tunnel. " +
                            "Dirancang jalan di mode SSH juga, " +
                            "tetapi bisa gagal bila server/" +
                            "jaringan menolak DNS itu."
                    AutoPingMethod.TCP ->
                        "TCP connect ke host:port URL lewat " +
                            "tunnel. Bisa gagal bila target " +
                            "tidak bisa dijangkau dari server."
                    AutoPingMethod.HTTP ->
                        "HTTP(S) GET lewat tunnel; HTTPS pakai " +
                            "TLS + verifikasi hostname. " +
                            "Target yang menolak/memblokir " +
                            "permintaan bisa terbaca gagal " +
                            "walau tunnel jalan."
                },
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
            // 0.1.97 selaras mock: kolom target di dalam
            // kartu METODE PING (bukan kartu TARGET
            // terpisah), mengikuti metode terpilih —
            // STUN saja Target+Port STUN, lain cukup URL.
            Spacer(Modifier.height(8.dp))
          if (settings.method == AutoPingMethod.STUN) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsField(
                    label = "Target STUN",
                    value = settings.stunHost,
                    onValueChange = {
                        settings = settings.copy(stunHost = it)
                        notice = null
                    },
                    modifier = Modifier.weight(2f)
                )
                SettingsField(
                    label = "Port STUN",
                    value = stunPortText,
                    onValueChange = {
                        stunPortText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
            }
          } else {
            SettingsField(
                label = "URL (DNS/TCP/HTTP)",
                value = settings.url,
                onValueChange = {
                    settings = settings.copy(url = it)
                    notice = null
                },
                keyboardType = KeyboardType.Uri
            )
          }
        }

        SettingsCard(title = "WAKTU & AMBANG") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsField(
                    label = "Interval (dtk)",
                    value = intervalText,
                    onValueChange = {
                        intervalText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                SettingsField(
                    label = "Batas waktu (dtk)",
                    value = timeoutText,
                    onValueChange = {
                        timeoutText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsField(
                    label = "Ambang gagal (kali)",
                    value = thresholdText,
                    onValueChange = {
                        thresholdText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                SettingsField(
                    label = "Jeda coba ulang (dtk)",
                    value = retryDelayText,
                    onValueChange = {
                        retryDelayText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                tr("Ambang + jeda dipakai mode Reset/Agresif. " +
                    "Sambung ulang maks " +
                    "$AUTO_PING_MAX_RECONNECT_ATTEMPTS kali " +
                    "berturut-turut tanpa ping sukses — batas " +
                    "tercapai ditulis di log, ping lanjut " +
                    "Keep-alive."),
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
        }

        SettingsCard(title = "LAPORAN DI LOG") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        tr("Tampilkan laporan di log"),
                        color = LuwakTokens.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        tr("Baris ping (ms) + Mbps. OFF = baris " +
                            "disembunyikan; monitor biasanya " +
                            "tetap jalan selama saklar utama " +
                            "Panel Log Mini ON."),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = settings.showReportInLog,
                    onCheckedChange = {
                        settings = settings.copy(showReportInLog = it)
                        notice = null
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LuwakTokens.OnCyan,
                        checkedTrackColor = LuwakTokens.Cyan
                    )
                )
            }
        }

        notice?.let { text ->
            Text(
                tr(text),
                color = if (noticeIsError) {
                    LuwakTokens.Pink
                } else {
                    LuwakTokens.Cyan
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .background(LuwakTokens.InnerCard)
                    // Border semantik sukses/gagal tetap,
                    // ditambah garis emas sudut.
                    .border(
                        1.dp,
                        if (noticeIsError) {
                            LuwakTokens.Pink
                        } else {
                            LuwakTokens.Cyan
                        },
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                    .goldCornerLines(LuwakTokens.ChipRadius)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        // 0.1.97 selaras mock: tombol sejajar —
        // Kembalikan Bawaan kiri, Simpan Auto Ping kanan.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    applySettings(AutoPingSettings())
                    notice = tr(
                        "Nilai bawaan dimuat — ketuk Simpan " +
                            "untuk menerapkannya."
                    )
                    noticeIsError = false
                },
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    tr("Bawaan"),
                    color = LuwakTokens.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Button(
                onClick = {
                    val candidate = settings.copy(
                        stunPort = stunPortText.toIntOrNull() ?: -1,
                        intervalSec = intervalText.toIntOrNull() ?: -1,
                        timeoutSec = timeoutText.toIntOrNull() ?: -1,
                        failThreshold = thresholdText.toIntOrNull() ?: -1,
                        retryDelaySec = retryDelayText.toIntOrNull() ?: -1
                    )
                    val problem = candidate.validationProblem()
                    if (problem != null) {
                        notice = problem
                        noticeIsError = true
                    } else {
                        val safe = candidate.sanitized()
                        AppSettingsStore.saveAutoPingSettings(context, safe)
                        savedSettings = safe
                        applySettings(safe)
                        notice = "Auto Ping tersimpan: ${safe.summary()}"
                        noticeIsError = false
                        onSaved(safe)
                    }
                },
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = LuwakTokens.OnConnectGradient
                ),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
                    .background(
                        LuwakTokens.ConnectGradient,
                        RoundedCornerShape(LuwakTokens.ButtonRadius)
                    )
            ) {
                Text(
                    tr("Simpan"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsCard(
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
            // 0.1.68: border netral lama diganti garis
            // emas sudut memudar seperti kartu Home/Konfig.
            .goldCornerLines()
            .padding(12.dp)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun MethodChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        label,
        color = if (selected) {
            LuwakTokens.OnConnectGradient
        } else {
            LuwakTokens.White
        },
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            // 0.1.82: chip terpilih gradasi merah-cyan +
            // outline emas + teks putih.
            .then(
                if (selected) {
                    Modifier.background(LuwakTokens.ConnectGradient)
                } else {
                    Modifier.background(LuwakTokens.InnerCard)
                }
            )
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        LuwakTokens.Gold,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 7.dp),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun SettingsField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(modifier = modifier) {
        Text(
            tr(label),
            color = LuwakTokens.Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(3.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LuwakTokens.White,
                unfocusedTextColor = LuwakTokens.White,
                focusedContainerColor = LuwakTokens.InnerCard,
                unfocusedContainerColor = LuwakTokens.InnerCard,
                cursorColor = LuwakTokens.Cyan,
                focusedBorderColor = LuwakTokens.Cyan,
                unfocusedBorderColor = LuwakTokens.CardBorder
            ),
            shape = RoundedCornerShape(LuwakTokens.FieldRadius),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
