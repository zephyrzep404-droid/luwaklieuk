package com.luwaklieuk.tunnel.ui.config

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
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
    modifier: Modifier = Modifier,
    // 0.2.36 batch 3 (item 7): isian ekspor kotor
    // dilaporkan; keluar wajib dialog buang dulu.
    onDirtyChanged: (Boolean) -> Unit = {}
) {
    var promo by remember(config?.promoHtml) {
        mutableStateOf(config?.promoHtml ?: "")
    }
    // 0.1.76 A3: nama file manual, default dari nama
    // konfig; hasil sanitasi ditampilkan apa adanya dan
    // dipakai ekspor polos maupun terkunci.
    var fileNameInput by remember(config?.name) {
        mutableStateOf(
            config?.let { ConfigExporter.suggestedFileName(it) }
                ?: ""
        )
    }
    // 0.2.32 (item 24): masa berlaku lama konfig dimuat
    // ulang saat ekspor ulang — dulu kolom selalu kosong,
    // ekspor ulang diam-diam menghilangkan batasnya.
    // Nilai lampau tetap dimuat apa adanya lalu
    // diperingatkan/ditolak di bawah, bukan dibuang diam.
    val initialExpiry = remember(config?.expiresAtEpochMs) {
        expiryFields(config?.expiresAtEpochMs ?: 0L)
    }
    var day by remember(config?.expiresAtEpochMs) {
        mutableStateOf(initialExpiry[0])
    }
    var month by remember(config?.expiresAtEpochMs) {
        mutableStateOf(initialExpiry[1])
    }
    var year by remember(config?.expiresAtEpochMs) {
        mutableStateOf(initialExpiry[2])
    }
    var hour by remember(config?.expiresAtEpochMs) {
        mutableStateOf(initialExpiry[3])
    }
    var minute by remember(config?.expiresAtEpochMs) {
        mutableStateOf(initialExpiry[4])
    }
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
    val initialVisible = remember {
        mapOf(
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
    val exportDirty = config != null && (
        promo != config.promoHtml ||
            fileNameInput !=
                ConfigExporter.suggestedFileName(config) ||
            day != initialExpiry[0] ||
            month != initialExpiry[1] ||
            year != initialExpiry[2] ||
            hour != initialExpiry[3] ||
            minute != initialExpiry[4] ||
            password.isNotEmpty() ||
            passwordConfirm.isNotEmpty() ||
            visible.toMap() != initialVisible
        )
    LaunchedEffect(exportDirty) { onDirtyChanged(exportDirty) }
    DisposableEffect(Unit) {
        onDispose { onDirtyChanged(false) }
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
            // 0.2.75 A3: pratinjau kecil di atas kolom,
            // penjelasan panjang dilipat ketuk-buka.
            if (promo.isNotBlank()) {
                Text(
                    tr("Pratinjau:"),
                    color = LuwakTokens.Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                if (!promoHtmlHasVisibleText(promo)) {
                    Text(
                        tr(
                            "⚠ Pratinjau kosong — teks " +
                                "promo hanya berisi " +
                                "tag/gambar/script yang " +
                                "dibuang, jadi banner di " +
                                "Beranda tidak menampilkan " +
                                "teks promo. Tambahkan teks " +
                                "biasa di luar tag."
                        ),
                        color = LuwakTokens.Danger,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                } else {
                    val previewScroll = rememberScrollState()
                    Box(modifier = Modifier.fillMaxWidth()) {
                        SelectionContainer {
                            Text(
                                renderPromoHtml(promo),
                                fontSize = 13.sp,
                                color = LuwakTokens.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 72.dp)
                                    .verticalScroll(previewScroll)
                            )
                        }
                        if (previewScroll.maxValue in
                            1 until Int.MAX_VALUE &&
                            previewScroll.value <
                            previewScroll.maxValue
                        ) {
                            Text(
                                "⌄ " + tr("gulir"),
                                color = LuwakTokens.Gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .clip(
                                        RoundedCornerShape(999.dp)
                                    )
                                    .background(LuwakTokens.Card)
                                    .padding(
                                        horizontal = 8.dp,
                                        vertical = 2.dp
                                    )
                            )
                        }
                    }
                }
            }
            FieldLabel("Teks promo")
            OutlinedTextField(
                value = promo,
                onValueChange = { promo = it },
                placeholder = {
                    Text(tr("Kosong — isi & edit sendiri…"))
                },
                textStyle = TextStyle(fontSize = 12.sp),
                colors = exportFieldColors(),
                shape = RoundedCornerShape(LuwakTokens.FieldRadius),
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 6
            )
            var showPromoHelp by remember {
                mutableStateOf(false)
            }
            Text(
                tr("Contoh & warna") +
                    if (showPromoHelp) " ▴" else " ▾",
                color = LuwakTokens.Cyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        showPromoHelp = !showPromoHelp
                    }
                    .padding(vertical = 6.dp)
            )
            if (showPromoHelp) {
                Caption(
                    "Contoh: <b><font color=\"#f472b6\">PROMO!</font></b>"
                )
                Caption(
                    tr(
                        "Didukung: <b>/<strong> tebal, " +
                            "<i>/<em> miring, <u> garis bawah, " +
                            "<br> baris baru, </p>/</div> akhir " +
                            "paragraf, <li> daftar, dan warna " +
                            "<font color=\"…\"> atau " +
                            "<span style=\"color:…\"> berupa " +
                            "#RRGGBB, #RGB, nama warna Inggris umum " +
                            "(mis. red, gold, cyan), atau " +
                            "rgb(255,0,0)."
                    )
                )
                Caption(
                    tr(
                        "Di Beranda kartu banner membesar " +
                            "otomatis mengikuti isi teks ini " +
                            "dan teksnya bisa disalin dengan " +
                            "tekan lama."
                    )
                )
            }
            var showPromoSecurity by remember {
                mutableStateOf(false)
            }
            Text(
                tr("Keamanan promo") +
                    if (showPromoSecurity) " ▴" else " ▾",
                color = LuwakTokens.Cyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        showPromoSecurity =
                            !showPromoSecurity
                    }
                    .padding(vertical = 6.dp)
            )
            if (showPromoSecurity) {
                Caption(
                    tr(
                        "Dibuang demi keamanan: gambar " +
                            "(termasuk teks alt), " +
                            "<script>/<style> beserta isinya. " +
                            "Tautan tidak bisa diklik — teksnya " +
                            "tetap tampil, alamatnya dibuang. " +
                            "Ukuran/jenis font dan warna latar " +
                            "tidak dipakai. Tag lain dibuang, " +
                            "teks di dalamnya tetap tampil."
                    )
                )
            } else {
                Caption(
                    tr(
                        "Gambar, script, tautan klik dibuang."
                    )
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
                        "konfig tidak bisa connect. Nilai " +
                        "lama konfig dimuat ulang di sini."
                )
            )
            val expiryNow = parseExpiry(day, month, year, hour, minute)
            if (expiryNow != null && expiryNow in 1..System.currentTimeMillis()) {
                Text(
                    tr(
                        "⚠ Masa berlaku ini sudah lewat — " +
                            "konfig hasil ekspor langsung tidak " +
                            "bisa connect. Ekspor/QR ditolak " +
                            "sampai tanggal diganti sesudah " +
                            "sekarang, atau dikosongkan semua " +
                            "untuk tanpa batas."
                    ),
                    color = LuwakTokens.Danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        ExportCard("TAMPIL / TERSEMBUNYI") {
            Caption(
                tr(
                    "Tampil = terlihat sebelum kata sandi " +
                        "dimasukkan. Tersembunyi = baru " +
                        "terlihat sesudah kata sandi benar. " +
                        "Hanya berlaku untuk ekspor/QR " +
                        "terkunci. Ketuk baris untuk mengganti."
                )
            )
            // Sebaiknya batch 5: baris hanya untuk field
            // yang BENAR-BENAR terisi di konfig ini.
            // Dulu konfig V2Ray/Hysteria tetap ditawari
            // Username/Password/Payload-SNI kosong,
            // sementara rahasia aslinya (UUID/auth/
            // kunci) tidak punya baris sama sekali —
            // pembuat bisa salah kira toggle itu
            // mengendalikan rahasia konfig-nya.
            val relevantFields = ExportField.entries
                .filter { field ->
                    when (field) {
                        ExportField.NAME,
                        ExportField.MODE,
                        ExportField.PROMO,
                        ExportField.EXPIRY -> true
                        ExportField.HOST ->
                            config.serverHost.isNotBlank()
                        ExportField.PORT ->
                            config.serverPort > 0
                        ExportField.USERNAME ->
                            config.sshUsername.isNotBlank() ||
                                config.proxyUsername.isNotBlank()
                        ExportField.PASSWORD ->
                            config.sshPassword.isNotBlank() ||
                                config.proxyPassword.isNotBlank()
                        ExportField.PAYLOAD_SNI ->
                            config.payload.isNotBlank() ||
                                config.sni.isNotBlank()
                    }
                }
            relevantFields.forEachIndexed { index, field ->
                if (index > 0) {
                    HorizontalDivider(
                        color = LuwakTokens.CardBorder.copy(alpha = 0.5f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clickable {
                            visible[field] = visible[field] != true
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr(field.label),
                        color = LuwakTokens.White,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (visible[field] == true) tr("Tampil") else tr("Tersembunyi"),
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
                    "⚠ Tersembunyi hanya terkunci bila pakai " +
                        "kata sandi. Tanpa kata sandi, semua " +
                        "isi file terbaca."
                ),
                color = LuwakTokens.Danger,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            // Kelengkapan baris rahasia (sebaiknya
            // batch 5): rahasia di luar ExportField
            // tidak punya pilihan Tampil — di ekspor
            // terkunci mereka SELALU di bagian
            // terenkripsi. Disebut namanya (kategori
            // saja, bukan nilainya) supaya pembuat
            // tahu persis apa yang ikut terkunci.
            val alwaysHidden = alwaysHiddenSecrets(config)
            if (alwaysHidden.isNotEmpty()) {
                Caption(
                    tr(
                        "Selalu tersembunyi di ekspor/QR " +
                            "terkunci (tanpa pilihan " +
                            "Tampil, hanya terbaca sesudah " +
                            "kata sandi benar):"
                    ) + " " + alwaysHidden.joinToString(", ") +
                        "."
                )
            }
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
                        "aman). Spasi di awal/akhir diabaikan " +
                        "(dipotong), sama seperti cadangan. " +
                        "Ketuk mata untuk lihat isi. " +
                        "Kosong = tanpa kunci."
                )
            )
        }

        if (error.isNotBlank()) {
            Text(error, color = LuwakTokens.Danger, fontSize = 13.sp)
        }
        // 0.2.32 (item 2): kata sandi terisi = tombol
        // TERKUNCI jadi utama (gradasi, di atas) untuk
        // ekspor maupun QR. Dulu tombol utama selalu
        // tanpa kata sandi, jadi kata sandi + pilihan
        // Tersembunyi yang sudah diatur terabaikan
        // diam-diam. Jalur tanpa kunci tetap ada,
        // berlabel jelas + caption pengabaian itu.
        // Masa berlaku lampau ditolak di semua jalur
        // (item 24) lewat expiryError().
        val hasPassword = password.isNotEmpty()
        val exportPlain: () -> Unit = {
            val expiry = parseExpiry(day, month, year, hour, minute)
            error = expiryError(expiry)
            if (error.isBlank() && expiry != null) {
                onExportPlain(
                    promo, expiry,
                    ConfigExporter.sanitizeFileName(
                        fileNameInput, config
                    )
                )
            }
        }
        val exportLocked: () -> Unit = {
            val expiry = parseExpiry(day, month, year, hour, minute)
            error = when {
                password.trim().length < 8 ->
                    "Kata sandi minimal 8 karakter " +
                        "(spasi tepi tidak dihitung)."
                password.trim() != passwordConfirm.trim() ->
                    "Kata sandi tidak sama."
                else -> expiryError(expiry)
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
        }
        val qrPlain: () -> Unit = {
            val expiry = parseExpiry(day, month, year, hour, minute)
            error = expiryError(expiry)
            if (error.isBlank() && expiry != null) {
                onQrPlain(
                    promo, expiry,
                    ConfigExporter.sanitizeFileName(
                        fileNameInput, config
                    )
                )
            }
        }
        val qrLocked: () -> Unit = {
            val expiry = parseExpiry(day, month, year, hour, minute)
            error = when {
                password.trim().length < 8 ->
                    "Kata sandi minimal 8 karakter " +
                        "(spasi tepi tidak dihitung)."
                password.trim() != passwordConfirm.trim() ->
                    "Kata sandi tidak sama."
                else -> expiryError(expiry)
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
        }
        if (hasPassword) {
            ExportActionButton(
                label = "Ekspor .lwk Terkunci (kata sandi)",
                primary = true,
                onClick = exportLocked,
                modifier = Modifier.fillMaxWidth()
            )
            ExportActionButton(
                label = "Ekspor .lwk (tanpa kata sandi)",
                primary = false,
                onClick = exportPlain,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            ExportActionButton(
                label = "Ekspor .lwk (tanpa kata sandi)",
                primary = true,
                onClick = exportPlain,
                modifier = Modifier.fillMaxWidth()
            )
            ExportActionButton(
                label = "Ekspor .lwk Terkunci (kata sandi)",
                primary = false,
                onClick = exportLocked,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Caption(
            tr(
                "Tanpa kunci: kata sandi & pilihan " +
                    "Tersembunyi di atas diabaikan, semua " +
                    "isi terbaca. File .lwk bisa diimpor balik."
            )
        )
        // 0.2.23 QR konfig: isi sama dengan ekspor .lwk
        // (promo + masa berlaku ikut), bisa disimpan PNG.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasPassword) {
                ExportActionButton(
                    label = "Buat QR Terkunci (kata sandi)",
                    primary = true,
                    onClick = qrLocked,
                    modifier = Modifier.weight(1f)
                )
                ExportActionButton(
                    label = "Buat QR (tanpa kata sandi)",
                    primary = false,
                    onClick = qrPlain,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ExportActionButton(
                    label = "Buat QR (tanpa kata sandi)",
                    primary = false,
                    onClick = qrPlain,
                    modifier = Modifier.weight(1f)
                )
                ExportActionButton(
                    label = "Buat QR Terkunci (kata sandi)",
                    primary = false,
                    onClick = qrLocked,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Caption(
            tr(
                "QR ini tanpa kata sandi dan berisi " +
                    "kredensial utuh. Siapa pun yang " +
                    "memindai bisa memakai konfig ini — " +
                    "kata sandi & pilihan Tersembunyi di " +
                    "atas diabaikan untuk QR polos. QR ini " +
                    "terkunci kata sandi. Penerima harus " +
                    "tahu kata sandinya. Jangan bagikan " +
                    "kata sandi di tempat yang sama. Isi " +
                    "terlalu besar untuk satu QR ditolak " +
                    "jujur — pakai file .lwk."
            )
        )
    }
}

/**
 * Tombol aksi ekspor/QR (0.2.32): utama = gradasi
 * merah-cyan + outline emas (pola CONNECT), sekunder =
 * outline. Tinggi minimum 48dp (item 25).
 */
@Composable
private fun ExportActionButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (primary) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.OnConnectGradient
            ),
            modifier = modifier
                .heightIn(min = 48.dp)
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                )
        ) {
            Text(
                tr(label),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            Text(
                tr(label),
                color = LuwakTokens.Gold,
                fontSize = 13.sp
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
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
}

/** Keterangan satu baris abu-abu (0.1.93). */
@Composable
private fun Caption(text: String) {
    Text(text, color = LuwakTokens.Muted, fontSize = 12.sp)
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
            IconButton(
                onClick = { visible = !visible },
                modifier = Modifier.size(44.dp)
            ) {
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

/**
 * Error masa berlaku untuk semua jalur ekspor/QR
 * (0.2.32 item 24): kosong "" = sah (termasuk 0 =
 * tanpa batas). Tanggal lampau DITOLAK — dulu diterima
 * dan konfig hasil ekspor langsung mati/tidak bisa
 * connect tanpa peringatan.
 */
private fun expiryError(expiry: Long?): String = when {
    expiry == null ->
        "Tanggal/jam masa berlaku tidak valid — " +
            "periksa lagi, atau kosongkan semua."
    expiry in 1..System.currentTimeMillis() ->
        "Masa berlaku sudah lewat — konfig hasil ekspor " +
            "langsung tidak bisa connect. Pilih tanggal " +
            "sesudah sekarang, atau kosongkan semua " +
            "untuk tanpa batas."
    else -> ""
}

/**
 * Pecah masa berlaku lama konfig jadi kolom
 * Tgl/Bln/Tahun/Jam/Mnt zona WIB (Asia/Jakarta), sama
 * dengan parseExpiry. 0/negatif = semua kosong.
 */
private fun expiryFields(epochMs: Long): List<String> {
    if (epochMs <= 0L) return listOf("", "", "", "", "")
    val calendar = Calendar.getInstance(
        TimeZone.getTimeZone("Asia/Jakarta")
    )
    calendar.timeInMillis = epochMs
    fun two(value: Int): String = value.toString().padStart(2, '0')
    return listOf(
        two(calendar.get(Calendar.DAY_OF_MONTH)),
        two(calendar.get(Calendar.MONTH) + 1),
        calendar.get(Calendar.YEAR).toString(),
        two(calendar.get(Calendar.HOUR_OF_DAY)),
        two(calendar.get(Calendar.MINUTE))
    )
}

/**
 * Kategori rahasia konfig ini yang TIDAK punya baris
 * Tampil/Tersembunyi (di luar ExportField) dan karena
 * itu selalu berada di bagian terenkripsi ekspor
 * terkunci. Hanya nama kategori yang terisi yang
 * dikembalikan — nilainya tidak pernah ditampilkan.
 */
private fun alwaysHiddenSecrets(
    config: LuwakConfig
): List<String> = listOfNotNull(
    if (config.proxyHost.isNotBlank()) {
        "host proxy"
    } else {
        null
    },
    if (config.v2rayUuid.isNotBlank()) {
        "UUID V2Ray"
    } else {
        null
    },
    if (config.v2rayPassword.isNotBlank()) {
        "kata sandi V2Ray/Shadowsocks"
    } else {
        null
    },
    if (config.v2rayHost.isNotBlank()) {
        "host V2Ray"
    } else {
        null
    },
    if (config.v2rayPath.isNotBlank() ||
        config.v2rayServiceName.isNotBlank()
    ) {
        "path/service V2Ray"
    } else {
        null
    },
    if (config.v2rayRealityPublicKey.isNotBlank() ||
        config.v2rayRealityShortId.isNotBlank()
    ) {
        "kunci/shortId REALITY"
    } else {
        null
    },
    if (config.v2rayWireguardPrivateKey.isNotBlank() ||
        config.v2rayWireguardPresharedKey.isNotBlank() ||
        config.v2rayWireguardPublicKey.isNotBlank()
    ) {
        "kunci WireGuard"
    } else {
        null
    },
    if (config.dnsttServerName.isNotBlank() ||
        config.dnsttPublicKey.isNotBlank()
    ) {
        "nama/kunci SlowDNS"
    } else {
        null
    },
    if (config.hysteriaAuth.isNotBlank() ||
        config.hysteriaObfsPassword.isNotBlank() ||
        config.hysteriaPinSha256.isNotBlank()
    ) {
        "auth/obfs/pin Hysteria2"
    } else {
        null
    },
    if (config.rawV2rayJson.isNotBlank()) {
        "JSON mentah"
    } else {
        null
    },
    if (config.rawOvpnConfig.isNotBlank()) {
        "profil OpenVPN mentah"
    } else {
        null
    },
    if (config.ssPlugin.isNotBlank()) {
        "plugin Shadowsocks"
    } else {
        null
    }
)
