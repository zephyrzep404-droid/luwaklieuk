package com.luwaklieuk.tunnel.ui.settings

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.settings.LogSettings
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Pengaturan Log (0.1.50, mock disetujui user,
 * drawer garis tiga > PENGATURAN > Pengaturan Log):
 * toggle hapus log otomatis + kolom simpan maksimal baris
 * dan hapus lebih tua dari X jam, keduanya diisi sendiri.
 * Tersimpan persisten; sesudah Simpan, batas langsung
 * diterapkan ke log yang tampil. Toggle OFF = perilaku
 * lama (maksimal 1000 baris, tanpa batas umur).
 */
@Composable
fun LogSettingsScreen(
    onSaved: (LogSettings) -> Unit,
    modifier: Modifier = Modifier,
    // 0.2.32 item 15: dialog belum-disimpan di
    // MainActivity saat back/header kembali ditekan.
    onDirtyChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val stored = remember { AppSettingsStore.readLogSettings(context) }
    var autoDelete by remember { mutableStateOf(stored.autoDelete) }
    var maxLinesText by remember {
        mutableStateOf(stored.maxLines.toString())
    }
    var maxAgeText by remember {
        mutableStateOf(stored.maxAgeHours.toString())
    }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    // Snapshot tersimpan terakhir (item 15).
    var savedLog by remember { mutableStateOf(stored) }
    val dirty = autoDelete != savedLog.autoDelete ||
        maxLinesText != savedLog.maxLines.toString() ||
        maxAgeText != savedLog.maxAgeHours.toString()
    LaunchedEffect(dirty) { onDirtyChanged(dirty) }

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
                "Perubahan di halaman ini wajib Simpan — " +
                    "keluar tanpa Simpan, perubahan dibuang."
            ),
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.CardRadius))
                .background(
                    LuwakTokens.CardGradientCyanToPink,
                    RoundedCornerShape(LuwakTokens.CardRadius)
                )
                // 0.1.68: radius disamakan kartu lain,
                // border netral lama diganti garis emas.
                .goldCornerLines()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                tr("PENGATURAN LOG"),
                color = LuwakTokens.Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        tr("Hapus log otomatis"),
                        color = LuwakTokens.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        tr(
                            "Baris lama terhapus sendiri sesuai batas. " +
                                "Mati = maks 1000 baris."
                        ),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = autoDelete,
                    onCheckedChange = { autoDelete = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LuwakTokens.White,
                        checkedTrackColor = LuwakTokens.Cyan,
                        uncheckedThumbColor = LuwakTokens.Muted,
                        uncheckedTrackColor = LuwakTokens.InnerCard,
                        uncheckedBorderColor = LuwakTokens.CardBorder
                    )
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LogNumberField(
                    label = "Simpan maksimal (baris)",
                    value = maxLinesText,
                    enabled = autoDelete,
                    onValueChange = {
                        maxLinesText = it.filter { c -> c.isDigit() }
                            .take(5)
                    },
                    modifier = Modifier.weight(1f)
                )
                LogNumberField(
                    label = "Hapus lebih tua (jam)",
                    value = maxAgeText,
                    enabled = autoDelete,
                    onValueChange = {
                        maxAgeText = it.filter { c -> c.isDigit() }
                            .take(4)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                tr(
                    "Rentang 10–10000 baris · 1–8760 jam " +
                            "(24 = log kemarin terhapus)."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp
            )
        }
        message?.let { text ->
            Text(
                text,
                color = if (messageIsError) {
                    LuwakTokens.Pink
                } else {
                    LuwakTokens.Green
                },
                fontSize = 13.sp
            )
        }
        Button(
            onClick = {
                val maxLines = maxLinesText.toIntOrNull()
                val maxAge = maxAgeText.toIntOrNull()
                when {
                    autoDelete && (maxLines == null ||
                        maxLines !in 10..10000) -> {
                        messageIsError = true
                        message = "Simpan maksimal harus " +
                            "angka 10–10000 baris."
                    }
                    autoDelete && (maxAge == null ||
                        maxAge !in 1..8760) -> {
                        messageIsError = true
                        message = "Batas umur harus angka " +
                            "1–8760 jam."
                    }
                    else -> {
                        val saved = LogSettings(
                            autoDelete = autoDelete,
                            maxLines = maxLines
                                ?: stored.maxLines,
                            maxAgeHours = maxAge
                                ?: stored.maxAgeHours
                        ).sanitized()
                        AppSettingsStore.saveLogSettings(
                            context, saved
                        )
                        savedLog = saved
                        // Samakan teks kolom ke nilai
                        // tersimpan (sanitized) supaya
                        // status belum-disimpan bersih.
                        maxLinesText = saved.maxLines.toString()
                        maxAgeText =
                            saved.maxAgeHours.toString()
                        onSaved(saved)
                        messageIsError = false
                        message = if (saved.autoDelete) {
                            "Tersimpan. Log disimpan " +
                                "maksimal ${saved.maxLines} " +
                                "baris dan ${saved.maxAgeHours} " +
                                "jam terakhir."
                        } else {
                            "Tersimpan. Hapus otomatis mati; " +
                                "log disimpan maksimal 1000 baris."
                        }
                    }
                }
            },
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            // 0.1.82: gradasi merah-cyan kayak CONNECT +
            // outline emas + teks putih.
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.OnConnectGradient
            ),
            modifier = Modifier.fillMaxWidth()
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                )
        ) {
            Text(tr("Simpan"), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LogNumberField(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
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
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number
            ),
            colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = LuwakTokens.White,
            unfocusedTextColor = LuwakTokens.White,
            disabledTextColor = LuwakTokens.Muted,
            focusedContainerColor = LuwakTokens.InnerCard,
            unfocusedContainerColor = LuwakTokens.InnerCard,
            disabledContainerColor = LuwakTokens.InnerCard,
            cursorColor = LuwakTokens.Cyan,
            focusedBorderColor = LuwakTokens.Cyan,
            unfocusedBorderColor = LuwakTokens.CardBorder,
            ),
            shape = RoundedCornerShape(LuwakTokens.FieldRadius),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
