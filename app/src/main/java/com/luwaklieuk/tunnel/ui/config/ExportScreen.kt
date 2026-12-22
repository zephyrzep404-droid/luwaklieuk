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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.config.ConfigExporter
import com.luwaklieuk.tunnel.core.config.ExportField
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakIcons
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
 * 0.1.93 batch 1 antrean ringkas (mock disetujui
 * conk): garis emas hanya di kartu, kolom bersih &
 * pendek, label emas kecil di atas kolom, keterangan
 * satu baris abu-abu, promo dibatasi gulir di dalam,
 * baris Tampil/Private kecil, peringatan dobel
 * digabung satu, ikon mata kata sandi, tombol singkat.
 * Fungsi/validasi ekspor tidak berubah.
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
    // 0.2.23 QR konfig: promo/masa berlaku/Tampil-Private/
    // kata sandi yang sama dengan ekspor file di atas.
    onQrPlain: (
        promoHtml: String,
        expiresAtEpochMs: Long,
        fileName: String
    ) -> Unit = { _, _, _ -> },
    onQrLocked: (
        password: String,
        promoHtml: String,
        expiresAtEpochMs: Long,
        visibleFields: Set<ExportField>,
        fileName: String
    ) -> Unit = { _, _, _, _, _ -> },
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )

        ExportCard("NAMA FILE") {
            FieldLabel("Nama file .lwk")
            OutlinedTextField(
                value = fileNameInput,
                onValueChange = { fileNameInput = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp),
                colors = exportFieldColors(),
                shape = RoundedCornerShape(LuwakTokens.FieldRadius),
                modifier = Modifier.fillMaxWidth()
            )
            Caption(
                tr("File: ") +
                    ConfigExporter.sanitizeFileName(
                        fileNameInput, config
                    )
            )
        }

        ExportCard("TEKS PROMO (HTML)") {
            FieldLabel("Teks promo")
            OutlinedTextField(
                value = promo,
                onValueChange = { promo = it },
                placeholder = {
                    Text(tr("Kosong — isi & edit sendiri…"))
                },
                // 0.1.93: promo dibatasi 6 baris, gulir di
                // dalam kolomnya; halaman tidak memanjang.
                textStyle = TextStyle(fontSize = 12.sp),
                colors = exportFieldColors(),
                shape = RoundedCornerShape(LuwakTokens.FieldRadius),
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 6
            )
            Caption(
                "Contoh: <b><font color=\"#f472b6\">PROMO!</font></b> " +
                    "— script tidak dijalankan."
            )
            if (promo.isNotBlank()) {
                Text(
                    tr("Pratinjau:"),
                    color = LuwakTokens.Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    renderPromoHtml(promo),
                    fontSize = 13.sp,
                    color = LuwakTokens.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 72.dp)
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
            Caption(
                tr(
                    "Kosong = tanpa batas. Lewat waktu, " +
                        "konfig tidak bisa connect."
                )
            )
        }

        ExportCard("TAMPIL / PRIVATE") {
            ExportField.entries.forEachIndexed { index, field ->
                if (index > 0) {
                    HorizontalDivider(
                        color = LuwakTokens.CardBorder.copy(alpha = 0.5f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr(field.label),
                        color = LuwakTokens.White,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (visible[field] == true) tr("Tampil") else "Private",
                        color = if (visible[field] == true) {
                            LuwakTokens.Green
                        } else {
                            LuwakTokens.Danger
                        },
                        fontSize = 12.sp
                    )
                    Switch(
                        checked = visible[field] == true,
                        onCheckedChange = { visible[field] = it },
                        modifier = Modifier.scale(0.85f)
                    )
                }
            }
            Text(
                tr(
                    "⚠ Private hanya terkunci bila pakai " +
                        "kata sandi. Tanpa kata sandi, semua " +
                        "isi file terbaca."
                ),
                color = LuwakTokens.Danger,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }

        ExportCard("KATA SANDI KUNCI (OPSIONAL)") {
            PasswordExportField(
                label = "Kata sandi",
                value = password,
                onValueChange = { password = it }
            )
            PasswordExportField(
                label = "Ulangi kata sandi",
                value = passwordConfirm,
                onValueChange = { passwordConfirm = it }
            )
            Caption(
                tr(
                    "Min. 8 karakter (12+ / frasa lebih " +
                        "aman). Ketuk mata untuk lihat isi. " +
                        "Kosong = tanpa kunci."
                )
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
        ) {
            Text(
                tr("Ekspor .lwk (tanpa kata sandi)"),
                fontWeight = FontWeight.Bold
            )
        }
        Caption(tr("File .lwk, bisa diimpor balik."))
        OutlinedButton(
            onClick = {
                val expiry = parseExpiry(day, month, year, hour, minute)
                error = when {
                    password.trim().length < 8 ->
                        "Kata sandi minimal 8 karakter."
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
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                tr("Ekspor Terkunci (kata sandi)"),
                color = LuwakTokens.Gold
            )
        }
        // 0.2.23 QR konfig: isi sama dengan ekspor .lwk
        // (promo + masa berlaku ikut), bisa disimpan PNG.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val expiry = parseExpiry(day, month, year, hour, minute)
                    error = if (expiry == null) {
                        "Tanggal/jam masa berlaku tidak valid — " +
                            "periksa lagi, atau kosongkan semua."
                    } else {
                        ""
                    }
                    if (error.isBlank() && expiry != null) {
                        onQrPlain(
                            promo, expiry,
                            ConfigExporter.sanitizeFileName(
                                fileNameInput, config
                            )
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(tr("Buat QR"), color = LuwakTokens.Cyan)
            }
            OutlinedButton(
                onClick = {
                    val expiry = parseExpiry(day, month, year, hour, minute)
                    error = when {
                        password.trim().length < 8 ->
                            "Kata sandi minimal 8 karakter."
                        password.trim() != passwordConfirm.trim() ->
                            "Kata sandi tidak sama."
                        expiry == null ->
                            "Tanggal/jam masa berlaku tidak valid — " +
                                "periksa lagi, atau kosongkan semua."
                        else -> ""
                    }
                    if (error.isBlank() && expiry != null) {
                        onQrLocked(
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
                modifier = Modifier.weight(1f)
            ) {
                Text(tr("Buat QR Terkunci"), color = LuwakTokens.Gold)
            }
        }
        Caption(
            tr(
                "QR tanpa kata sandi terbaca siapa pun yang " +
                    "memindai. QR terkunci minta kata sandi " +
                    "saat diimpor. Isi terlalu besar untuk " +
                    "satu QR ditolak jujur — pakai file .lwk."
            )
        )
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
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
    // 0.1.93: label emas kecil DI ATAS kolom — tidak lagi
    // terpotong ("Ja…") di kolom sempit.
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FieldLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = {
                onChange(it.filter { c -> c.isDigit() }.take(4))
            },
            textStyle = TextStyle(fontSize = 13.sp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number
            ),
            singleLine = true,
            colors = exportFieldColors(),
            shape = RoundedCornerShape(LuwakTokens.FieldRadius),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Label emas kecil di atas kolom (0.1.93). */
@Composable
private fun FieldLabel(text: String) {
    Text(
        tr(text),
        color = LuwakTokens.Gold,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
}

/** Keterangan satu baris abu-abu (0.1.93). */
@Composable
private fun Caption(text: String) {
    Text(text, color = LuwakTokens.Muted, fontSize = 11.sp)
}

/**
 * Kolom kata sandi ekspor + ikon mata (0.1.93,
 * permintaan conk): ketuk mata lihat/sembunyikan isi,
 * pola sama PasswordField editor.
 */
@Composable
private fun PasswordExportField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    FieldLabel(label)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp),
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password
        ),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) {
                        LuwakIcons.VisibilityOff
                    } else {
                        LuwakIcons.Visibility
                    },
                    contentDescription = if (visible) {
                        "${tr("Sembunyikan")} ${tr(label)}"
                    } else {
                        "${tr("Lihat")} ${tr(label)}"
                    },
                    tint = LuwakTokens.Muted
                )
            }
        },
        colors = exportFieldColors(),
        shape = RoundedCornerShape(LuwakTokens.FieldRadius),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Warna kolom ekspor: sama editor (0.1.93). */
@Composable
private fun exportFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LuwakTokens.White,
    unfocusedTextColor = LuwakTokens.White,
    focusedContainerColor = LuwakTokens.InnerCard,
    unfocusedContainerColor = LuwakTokens.InnerCard,
    cursorColor = LuwakTokens.Cyan,
    focusedBorderColor = LuwakTokens.Cyan,
    unfocusedBorderColor = LuwakTokens.CardBorder,
    focusedPlaceholderColor = LuwakTokens.Muted,
    unfocusedPlaceholderColor = LuwakTokens.Muted,
    focusedTrailingIconColor = LuwakTokens.Muted,
    unfocusedTrailingIconColor = LuwakTokens.Muted
)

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
