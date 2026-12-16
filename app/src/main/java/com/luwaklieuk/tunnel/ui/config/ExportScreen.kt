package com.luwaklieuk.tunnel.ui.config

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.config.ConfigExporter
import com.luwaklieuk.tunnel.core.config.ExportField
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.util.Calendar
import java.util.TimeZone

/**
 * Halaman Ekspor Konfig (0.1.48, mock penjual disetujui):
 * teks promo HTML kosong diisi pembuat + pratinjau
 * tersanitasi, masa berlaku diisi sendiri (WIB), tiap
 * field toggle Tampil/Private, ekspor terkunci kata sandi
 * atau polos. 0.1.76: nama file .lwk bisa diedit manual
 * (A3, disanitasi ConfigExporter.sanitizeFileName) dan
 * teks Private jujur — Private hanya terkunci bila
 * ekspor memakai kata sandi (audit 4). 0.1.84: halaman
 * dirampingkan (padding/jarak lebih rapat, baris
 * Tampil/Private lebih pendek), kolom promo fleksibel
 * memanjang lalu gulir di dalam kolomnya sendiri, kolom
 * masa berlaku dirampingkan (label tidak lagi patah).
 */
@Composable
fun ExportScreen(
    config: LuwakConfig?,
    onExportLocked: (
        password: String,
        promoHtml: String,
        expiresAtEpochMs: Long,
        visibleFields: Set<ExportField>,
        fileName: String
    ) -> Unit,
    onExportPlain: (
        promoHtml: String,
        expiresAtEpochMs: Long,
        fileName: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var promo by remember { mutableStateOf(config?.promoHtml ?: "") }
    // 0.1.76 A3: nama file manual, default dari nama
    // konfig; hasil sanitasi ditampilkan apa adanya dan
    // dipakai ekspor polos maupun terkunci.
    var fileNameInput by remember(config?.name) {
        mutableStateOf(
            config?.let { ConfigExporter.suggestedFileName(it) }
                ?: ""
        )
    }
    var day by remember { mutableStateOf("") }
    var month by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var hour by remember { mutableStateOf("") }
    var minute by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordConfirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val visible = remember {
        mutableStateMapOf(
            ExportField.NAME to true,
            ExportField.MODE to true,
            ExportField.HOST to false,
            ExportField.PORT to false,
            ExportField.USERNAME to false,
            ExportField.PASSWORD to false,
            ExportField.PAYLOAD_SNI to false,
            ExportField.PROMO to true,
            ExportField.EXPIRY to true
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (config == null) {
            Text(
                tr("Belum ada konfig aktif — impor atau buat konfig dulu."),
                color = LuwakTokens.White
            )
            return@Column
        }
        Text(
            "Konfig: ${config.name} • ${config.mode.label}",
            color = LuwakTokens.Gold,
            fontWeight = FontWeight.Bold
        )

        ExportCard("NAMA FILE") {
            OutlinedTextField(
                value = fileNameInput,
                onValueChange = { fileNameInput = it },
                label = { Text(tr("Nama file .lwk")) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .goldCornerLines(LuwakTokens.FieldRadius)
            )
            Text(
                tr("File yang dibuat: ") +
                    ConfigExporter.sanitizeFileName(
                        fileNameInput, config
                    ),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }

        ExportCard("TEKS PROMO (HTML)") {
            OutlinedTextField(
                value = promo,
                onValueChange = { promo = it },
                placeholder = {
                    Text(tr("Kosong — isi & edit sendiri…"))
                },
                // 0.1.84: kolom promo fleksibel — memanjang
                // mengikuti isi sampai 10 baris, sesudah itu
                // gulir di dalam kolom ini saja (halaman
                // tidak ikut memanjang tanpa batas).
                modifier = Modifier
                    .fillMaxWidth()
                    .goldCornerLines(LuwakTokens.FieldRadius),
                minLines = 3,
                maxLines = 10
            )
            Text(
                "Contoh: <b><font color=\"#f472b6\">PROMO!</font></b> " +
                    "<i>Server cepat</i> — script tidak dijalankan.",
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
            if (promo.isNotBlank()) {
                Text(
                    tr("Pratinjau:"),
                    color = LuwakTokens.Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    renderPromoHtml(promo),
                    color = LuwakTokens.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        }

        ExportCard("MASA BERLAKU (WIB)") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DateField(day, { day = it }, "Tgl", Modifier.weight(1f))
                DateField(month, { month = it }, "Bln", Modifier.weight(1f))
                DateField(year, { year = it }, "Tahun", Modifier.weight(1.5f))
                DateField(hour, { hour = it }, "Jam", Modifier.weight(0.95f))
                DateField(minute, { minute = it }, "Mnt", Modifier.weight(0.95f))
            }
            Text(
                tr(
                    "Kosongkan semua = tanpa masa berlaku. Zona " +
                        "otomatis Asia/Jakarta (WIB); lewat waktu " +
                        "itu konfig tidak bisa connect."
                ),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        }

        ExportCard("TAMPIL / PRIVATE") {
            ExportField.entries.forEach { field ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr(field.label),
                        color = LuwakTokens.White,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (visible[field] == true) tr("Tampil") else "Private",
                        color = if (visible[field] == true) {
                            LuwakTokens.Green
                        } else {
                            LuwakTokens.Danger
                        },
                        fontSize = 13.sp
                    )
                    Switch(
                        checked = visible[field] == true,
                        onCheckedChange = { visible[field] = it }
                    )
                }
            }
            Text(
                tr(
                    "⚠ Private HANYA terkunci bila ekspor " +
                        "memakai kata sandi (tombol Ekspor " +
                        "Terkunci di bawah). Ekspor TANPA kata " +
                        "sandi: SEMUA isi file terbaca, " +
                        "termasuk field Private (host, " +
                        "username, password) — siapa pun yang " +
                        "memegang file bisa membacanya. Tampil " +
                        "selalu bisa dibaca pembeli."
                ),
                color = LuwakTokens.Danger,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }

        ExportCard("KATA SANDI KUNCI (OPSIONAL)") {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(tr("Kata sandi")) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password
                ),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .goldCornerLines(LuwakTokens.FieldRadius)
            )
            OutlinedTextField(
                value = passwordConfirm,
                onValueChange = { passwordConfirm = it },
                label = { Text(tr("Ulangi kata sandi")) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password
                ),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .goldCornerLines(LuwakTokens.FieldRadius)
            )
        }

        if (error.isNotBlank()) {
            Text(error, color = LuwakTokens.Danger)
        }
        // 0.1.74: ekspor file .lwk TANPA kata sandi adalah
        // jalur utama (permintaan user); kata sandi hanya
        // opsional untuk yang mau mengunci.
        Button(
            onClick = {
                val expiry = parseExpiry(day, month, year, hour, minute)
                error = if (expiry == null) {
                    "Tanggal/jam masa berlaku tidak valid — " +
                        "periksa lagi, atau kosongkan semua."
                } else {
                    ""
                }
                if (error.isBlank() && expiry != null) {
                    onExportPlain(
                        promo, expiry,
                        ConfigExporter.sanitizeFileName(
                            fileNameInput, config
                        )
                    )
                }
            },
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            // 0.1.82: gradasi merah-cyan kayak CONNECT +
            // outline emas + teks putih.
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                )
                .goldCornerLines(LuwakTokens.ButtonRadius)
        ) {
            Text(
                tr("Ekspor File .lwk (tanpa kata sandi)"),
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            tr(
                "Hasilnya file format .lwk beneran dan bisa " +
                    "diimpor balik. Tanpa kata sandi SEMUA " +
                    "isinya terbaca, termasuk field Private " +
                    "dan kredensial — simpan/bagikan hati-hati."
            ),
            color = LuwakTokens.White,
            fontSize = 12.sp
        )
        OutlinedButton(
            onClick = {
                val expiry = parseExpiry(day, month, year, hour, minute)
                error = when {
                    password.trim().length < 4 ->
                        "Kata sandi minimal 4 karakter."
                    password.trim() != passwordConfirm.trim() ->
                        "Kata sandi tidak sama."
                    expiry == null ->
                        "Tanggal/jam masa berlaku tidak valid — " +
                            "periksa lagi, atau kosongkan semua."
                    else -> ""
                }
                if (error.isBlank() && expiry != null) {
                    onExportLocked(
                        password.trim(),
                        promo,
                        expiry,
                        visible.filterValues { it }.keys,
                        ConfigExporter.sanitizeFileName(
                            fileNameInput, config
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .goldCornerLines(LuwakTokens.ButtonRadius)
        ) {
            Text(
                tr("Ekspor Terkunci Kata Sandi (opsional)"),
                color = LuwakTokens.Gold
            )
        }
    }
}

@Composable
private fun ExportCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LuwakTokens.Card)
            .goldCornerLines(14.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        content()
    }
}

@Composable
private fun DateField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(4)) },
        // 0.1.84: label satu baris kecil — "Jam"/"Mnt"
        // tidak lagi patah dua baris di kolom sempit.
        label = {
            Text(
                tr(label),
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        },
        textStyle = TextStyle(fontSize = 14.sp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number
        ),
        singleLine = true,
        modifier = modifier.goldCornerLines(
            LuwakTokens.FieldRadius
        )
    )
}

/** 0 = tanpa masa berlaku; null = isian tidak valid. */
private fun parseExpiry(
    day: String,
    month: String,
    year: String,
    hour: String,
    minute: String
): Long? {
    val parts = listOf(day, month, year, hour, minute)
    if (parts.all { it.isBlank() }) return 0L
    if (parts.any { it.isBlank() }) return null
    return runCatching {
        val calendar = Calendar.getInstance(
            TimeZone.getTimeZone("Asia/Jakarta")
        )
        calendar.isLenient = false
        calendar.set(
            year.toInt(), month.toInt() - 1, day.toInt(),
            hour.toInt(), minute.toInt(), 0
        )
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.timeInMillis
    }.getOrNull()
}
