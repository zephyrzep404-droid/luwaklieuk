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
import androidx.compose.runtime.Composable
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
 * tiap siklus, jadi perubahan saat terhubung langsung
 * berlaku. Hasil ping tampil di log Home.
 *
 * Catatan jujur di halaman: STUN butuh UDP umum (mode SSH
 * + SlowDNS hanya DNS port 53), sambung ulang Reset/
 * Agresif dibatasi [AUTO_PING_MAX_RECONNECT_ATTEMPTS] kali
 * berturut-turut tanpa ping sukses.
 */
@Composable
fun AutoPingSettingsScreen(
    onSaved: (AutoPingSettings) -> Unit,
    modifier: Modifier = Modifier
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
                start = 16.dp, end = 16.dp,
                top = 8.dp, bottom = 16.dp
            ),
        verticalArrangement = Arrangement.spacedBy(LuwakTokens.CardSpacing)
    ) {
        Text(
            tr(
                "Ping berkala lewat tunnel selama terhubung. " +
                    "Hasilnya tampil di log Home. Perubahan " +
                    "langsung berlaku walau sedang terhubung."
            ),
            color = LuwakTokens.White,
            fontSize = 13.sp
        )

        SettingsCard(title = "MODE AUTO PING") {
            AutoPingMode.entries.forEach { mode ->
                ModeRow(
                    mode = mode,
                    selected = settings.mode == mode,
                    onClick = {
                        settings = settings.copy(mode = mode)
                        notice = null
                    }
                )
            }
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
                        "STUN Binding Request UDP ke target STUN " +
                            "lewat tunnel. Butuh UDP umum: jalan " +
                            "di V2Ray/Shadowsocks/WireGuard/" +
                            "Hysteria2/OpenVPN. Mode SSH + " +
                            "SlowDNS hanya meneruskan DNS " +
                            "(port 53), jadi STUN di sana gagal " +
                            "jujur di log — pakai DNS/TCP/HTTP."
                    AutoPingMethod.DNS ->
                        "Query DNS host URL ke server DNS konfig " +
                            "(UDP port 53) lewat tunnel. Jalan " +
                            "di semua mode, termasuk SSH."
                    AutoPingMethod.TCP ->
                        "TCP connect ke host:port URL lewat " +
                            "tunnel. Jalan di semua mode."
                    AutoPingMethod.HTTP ->
                        "HTTP(S) GET ke URL lewat tunnel, baris " +
                            "status dibaca. HTTPS memakai TLS " +
                            "+ verifikasi hostname beneran."
                },
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }

        SettingsCard(title = "TARGET") {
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
            Spacer(Modifier.height(8.dp))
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

        SettingsCard(title = "WAKTU & AMBANG") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsField(
                    label = "Interval (detik)",
                    value = intervalText,
                    onValueChange = {
                        intervalText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                SettingsField(
                    label = "Batas waktu (detik)",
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
                    label = "Ambang kegagalan (kali)",
                    value = thresholdText,
                    onValueChange = {
                        thresholdText = it.filter { c -> c.isDigit() }
                        notice = null
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                SettingsField(
                    label = "Jeda coba ulang (detik)",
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
                "Ambang + jeda dipakai mode Reset/Agresif. " +
                    "Sambung ulang dibatasi " +
                    "$AUTO_PING_MAX_RECONNECT_ATTEMPTS kali " +
                    "berturut-turut tanpa ping sukses, supaya " +
                    "tidak jadi loop reconnect — batas tercapai " +
                    "ditulis di log dan ping lanjut sebagai " +
                    "Keep-alive sampai ada ping sukses.",
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }

        SettingsCard(title = "LAPORAN DI LOG") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        tr("Tampilkan laporan Auto Ping di log"),
                        color = LuwakTokens.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Baris ping (ms) + kecepatan Mbps untuk " +
                            "semua metode (STUN/DNS/TCP/HTTP). " +
                            "OFF = laporan disembunyikan, " +
                            "monitor tetap jalan.",
                        color = LuwakTokens.White,
                        fontSize = 12.sp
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
                text,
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
                    applySettings(safe)
                    notice = "Auto Ping tersimpan: ${safe.summary()}"
                    noticeIsError = false
                    onSaved(safe)
                }
            },
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.White
            ),
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            modifier = Modifier.fillMaxWidth()
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                )
        ) {
            Text(tr("Simpan Pengaturan Auto Ping"), fontWeight = FontWeight.Bold)
        }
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
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(tr("Kembalikan Bawaan"), color = LuwakTokens.Danger)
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
            .padding(LuwakTokens.CardPadding)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun ModeRow(
    mode: AutoPingMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .then(
                if (selected) {
                    Modifier.background(
                        LuwakTokens.InnerGradientCyanToPink,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                } else {
                    Modifier.background(
                        LuwakTokens.InnerCard,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                }
            )
            // Border cyan penuh hanya penanda TERPILIH;
            // yang tidak terpilih cukup garis emas sudut.
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        LuwakTokens.Cyan,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                } else {
                    Modifier
                }
            )
            .goldCornerLines(LuwakTokens.ChipRadius)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Penanda radio neon: lingkaran isi cyan bila terpilih.
        Text(
            if (selected) "◉" else "○",
            color = if (selected) {
                LuwakTokens.Cyan
            } else {
                LuwakTokens.Muted
            },
            fontSize = 18.sp
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                tr(mode.label),
                color = if (selected) {
                    LuwakTokens.Cyan
                } else {
                    LuwakTokens.White
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                tr(mode.description),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }
    }
    Spacer(Modifier.height(8.dp))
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
        color = LuwakTokens.White,
        fontSize = 14.sp,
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
            .goldCornerLines(LuwakTokens.ChipRadius)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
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
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(tr(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = LuwakTokens.White,
            unfocusedTextColor = LuwakTokens.White,
            focusedContainerColor = LuwakTokens.InnerCard,
            unfocusedContainerColor = LuwakTokens.InnerCard,
            cursorColor = LuwakTokens.Cyan,
            focusedBorderColor = LuwakTokens.Cyan,
            unfocusedBorderColor = LuwakTokens.CardBorder,
            focusedLabelColor = LuwakTokens.Cyan,
            unfocusedLabelColor = LuwakTokens.White
        ),
        shape = RoundedCornerShape(LuwakTokens.FieldRadius),
        modifier = modifier.fillMaxWidth()
    )
}
