package com.luwaklieuk.tunnel.ui.config

import com.luwaklieuk.tunnel.ui.i18n.tr

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.core.config.StoredServer
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Halaman Konfig gabungan 0.1.72 (mock disetujui conk):
 * satu halaman dari satu menu drawer "Konfig" — tombol
 * Tempel Link/Akun, Impor, Ekspor, Buat Manual di atas,
 * Daftar Server + Ping Semua Server di bawahnya.
 *
 * Isinya:
 * - Format resmi: .lwk (format Luwaklieuk), file teks
 *   .hc/.ehi/.dark, ekspor terbuka JSON, link URI, tempel
 *   teks/akun, profil .ovpn (OpenVPN native). File native
 *   tersegel tidak terbaca isinya.
 * - Tombol Import BEKERJA: file picker di MainActivity
 *   (ActivityResultContracts.GetContent), bytes-nya diteruskan
 *   ke ConfigViewModel.importFile.
 * - Tombol Tempel Link/Akun (0.1.17): dialog tempel
 *   link/akun/JSON (satu atau banyak baris campur) ->
 *   routing importer yang sama lewat
 *   ConfigViewModel.importPastedText.
 * - DAFTAR SERVER (multi-config): tiap baris menampilkan
 *   nama, mode, server:port, dan sumber. Ketuk baris = jadikan
 *   aktif; pensil = edit; bintang = favorit; tempat sampah =
 *   hapus. Baris aktif ber-border cyan + label "Aktif".
 * - EDITOR MANUAL (ConfigEditorForm): tombol "Buat Konfig
 *   Manual" / pensil di baris membuka form adaptif per mode
 *   sebagai state internal halaman ini — TANPA route navigasi
 *   baru. Batal/simpan kembali ke daftar.
 * - Pesan gagal yang jelas, termasuk untuk .ehi terenkripsi
 *
 * Halaman ini TIDAK connect. Connect tetap dari Home.
 */
@Composable
fun ConfigScreen(
    onImportClick: () -> Unit,
    onExportClick: () -> Unit = {},
    onScanQrClick: () -> Unit = {},
    onQrImageClick: () -> Unit = {},
    onBackupSaveClick: (String, String) -> Unit = { _, _ -> },
    onRestoreClick: () -> Unit = {},
    onBackToHome: () -> Unit = {},
    // 0.2.33 item 5: editor internal tab Konfig
    // melaporkan terbuka/tertutup supaya MainActivity
    // menyembunyikan bar bawah selama editor terbuka.
    onEditorOpenChanged: (Boolean) -> Unit = {},
    // 0.2.36 batch 3 (item 7): editor internal kotor
    // dilaporkan (header/tab/drawer wajib dialog di
    // MainActivity); draftResetKey naik sesudah Buang
    // supaya draft lama tidak balik saat editor dibuka
    // lagi, dan editor internal ikut tertutup.
    onEditorDirtyChanged: (Boolean) -> Unit = {},
    draftResetKey: Int = 0,
    modifier: Modifier = Modifier,
    viewModel: ConfigViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    // Editor manual = state internal halaman ini, bukan route
    // navigasi baru. Snapshot entri diambil saat pensil diketuk
    // supaya draft form tidak berubah di tengah edit.
    // Kunci editor tersimpan anti-rotasi (0.1.12): "new" atau
    // "edit:<id>"; entri Edit diresolusi ulang dari daftar saat
    // restore, draft form sendiri rememberSaveable di editor.
    var editorTargetKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Properti lokal Kotlin tidak boleh punya custom
    // getter/setter: target editor diturunkan sebagai val
    // dari kunci saveable, penulisan lewat fungsi lokal.
    val editorTarget: EditorTarget? = when {
        editorTargetKey == "new" -> EditorTarget.New
        editorTargetKey?.startsWith("edit:") == true ->
            state.servers.firstOrNull {
                it.id == editorTargetKey!!.removePrefix("edit:")
            }?.let { EditorTarget.Edit(it) }
        else -> null
    }
    LaunchedEffect(editorTarget != null) {
        onEditorOpenChanged(editorTarget != null)
    }
    DisposableEffect(Unit) {
        onDispose { onEditorOpenChanged(false) }
    }
    var editorDirty by remember { mutableStateOf(false) }
    var showEditorDiscard by remember {
        mutableStateOf(false)
    }
    // Buang dari MainActivity (header/tab/drawer):
    // kunci reset naik -> tutup editor internal.
    LaunchedEffect(draftResetKey) {
        if (draftResetKey > 0) {
            editorTargetKey = null
            editorDirty = false
            onEditorDirtyChanged(false)
        }
    }
    fun requestCloseEditor() {
        if (editorDirty) {
            showEditorDiscard = true
        } else {
            editorTargetKey = null
        }
    }
    if (showEditorDiscard) {
        AlertDialog(
            onDismissRequest = { showEditorDiscard = false },
            title = { Text(tr("Buang perubahan?")) },
            text = {
                Text(
                    tr(
                        "Isian editor yang belum disimpan " +
                            "akan dibuang. Konfig tersimpan " +
                            "sebelumnya tidak diubah."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showEditorDiscard = false
                    editorDirty = false
                    onEditorDirtyChanged(false)
                    editorTargetKey = null
                }) {
                    Text(
                        tr("Buang"),
                        color = LuwakTokens.Danger
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditorDiscard = false }
                ) { Text(tr("Tetap di sini")) }
            }
        )
    }
    fun setEditorTarget(value: EditorTarget?) {
        editorTargetKey = when (value) {
            null -> null
            EditorTarget.New -> "new"
            is EditorTarget.Edit -> "edit:" + value.server.id
        }
    }
    // Konfirmasi hapus (audit 0.1.10): ikon sampah bersebelahan
    // dengan bintang/pensil, hapus tanpa konfirmasi rawan salah ketuk.
    var pendingDelete by remember { mutableStateOf<StoredServer?>(null) }
    // Pencarian daftar server (sebaiknya batch 5):
    // remember biasa, BUKAN rememberSaveable — kata
    // pencarian bisa berupa host akun, tidak masuk
    // saved-state.
    var serverSearch by remember { mutableStateOf("") }
    pendingDelete?.let { server ->
        // Sebaiknya batch 5: hapus konfig AKTIF
        // mempromosikan entri pertama — akibatnya
        // disebut SEBELUM hapus, dengan nama konfig
        // yang akan jadi aktif, bukan sesudahnya saja.
        val promoted = if (server.id == state.activeConfigId) {
            state.servers.firstOrNull { it.id != server.id }
        } else {
            null
        }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("Hapus konfig?")) },
            text = {
                Text(
                    "\"${server.config.name}\" " +
                        tr("akan dihapus dari daftar server.") +
                        when {
                            server.id != state.activeConfigId ->
                                ""
                            promoted != null ->
                                "\n\n" + tr(
                                    "Ini konfig aktif. Sesudah " +
                                        "dihapus, konfig aktif " +
                                        "pindah ke entri pertama:"
                                ) + " \"${promoted.config.name}\"" +
                                    if (promoted.config.isExpired) {
                                        " " + tr(
                                            "(sudah kedaluwarsa, " +
                                                "tidak bisa CONNECT)"
                                        )
                                    } else {
                                        ""
                                    } + "."
                            else ->
                                "\n\n" + tr(
                                    "Ini konfig aktif dan " +
                                        "satu-satunya di daftar — " +
                                        "sesudah dihapus belum " +
                                        "ada konfig aktif."
                                )
                        }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteConfig(server.id)
                    pendingDelete = null
                }) { Text(tr("Hapus")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(tr("Batal")) }
            }
        )
    }
    // Dialog tempel teks/akun (0.1.17). Isi tempel SENGAJA
    // remember biasa (bukan rememberSaveable): teks berisi
    // kredensial tidak boleh ikut saved-state, dan dikosongkan
    // begitu impor/batal.
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = {
                showPasteDialog = false
                pasteText = ""
            },
            title = { Text(tr("Tempel Link / Akun / JSON")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("Link, akun, atau JSON — satu atau banyak baris. Yang terbaca masuk daftar, yang pertama jadi aktif."),
                        color = LuwakTokens.Muted,
                        fontSize = 12.sp
                    )
                    Text(
                        tr("⚠ File tersegel tidak terbaca — minta ekspor terbuka JSON/URI, atau isi manual."),
                        color = LuwakTokens.Danger,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        placeholder = {
                            Text(tr("Tempel link/akun/JSON di sini"))
                        },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Temuan 11: dialog menyebut apa yang
                    // akan diimpor (jumlah baris terisi),
                    // bukan generik. Isi tempel sendiri
                    // tidak diulang di teks lain.
                    val pasteLines = pasteText.lines()
                        .count { it.isNotBlank() }
                    if (pasteLines > 0) {
                        Text(
                            tr("Akan diimpor:") +
                                " $pasteLines " +
                                tr("baris terisi") +
                                " (${pasteText.length} " +
                                tr("karakter") + ").",
                            color = LuwakTokens.Muted,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.importPastedText(pasteText)
                        pasteText = ""
                        showPasteDialog = false
                    },
                    enabled = pasteText.isNotBlank()
                ) { Text(tr("Impor")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pasteText = ""
                    showPasteDialog = false
                }) { Text(tr("Batal")) }
            }
        )
    }
    // Cadangkan semua (0.2.24): kata sandi opsional.
    // Kata sandi SENGAJA remember biasa, dikosongkan
    // begitu dialog ditutup — tidak masuk saved-state.
    var showBackupDialog by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    var backupPasswordRepeat by remember { mutableStateOf("") }
    if (showBackupDialog) {
        // 0.2.32 (item 19): aturan spasi tepi SAMA dengan
        // ekspor terkunci — dipotong (trim) sebelum
        // dihitung, dibandingkan, dan dipakai. Dulu
        // validasi trim tapi ulangan dibandingkan apa
        // adanya, jadi " kata1234 " vs "kata1234" ditolak
        // padahal kata sandi efektifnya sama.
        val trimmedPassword = backupPassword.trim()
        val passwordReason = when {
            backupPassword.isEmpty() -> ""
            trimmedPassword.isEmpty() ->
                "Kata sandi hanya berisi spasi — kosongkan " +
                    "untuk tanpa kata sandi, atau isi " +
                    "minimal 8 karakter."
            trimmedPassword.length < 8 ->
                "Kata sandi minimal 8 karakter " +
                    "(spasi tepi tidak dihitung)."
            trimmedPassword != backupPasswordRepeat.trim() ->
                "Ulangi kata sandi belum sama."
            state.servers.isEmpty() ->
                "Belum ada konfig untuk dicadangkan."
            else -> ""
        }
        val passwordOk = passwordReason.isEmpty()
        AlertDialog(
            onDismissRequest = {
                showBackupDialog = false
                backupPassword = ""
                backupPasswordRepeat = ""
            },
            title = { Text(tr("Cadangkan Semua Konfig")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("Semua konfig di daftar (termasuk favorit dan konfig aktif) disimpan ke satu file cadangan."),
                        color = LuwakTokens.Muted,
                        fontSize = 12.sp
                    )
                    BackupPasswordField(
                        label = "Kata sandi (opsional, min. 8)",
                        value = backupPassword,
                        onValueChange = { backupPassword = it }
                    )
                    if (backupPassword.isNotEmpty()) {
                        BackupPasswordField(
                            label = "Ulangi kata sandi",
                            value = backupPasswordRepeat,
                            onValueChange = {
                                backupPasswordRepeat = it
                            }
                        )
                    }
                    Text(
                        tr(
                            "Spasi di awal/akhir kata sandi " +
                                "diabaikan (dipotong), sama " +
                                "seperti ekspor terkunci."
                        ),
                        color = LuwakTokens.Muted,
                        fontSize = 12.sp
                    )
                    if (passwordReason.isNotEmpty()) {
                        // Alasan tombol mati ditulis, bukan
                        // tombol abu-abu tanpa penjelasan.
                        Text(
                            tr(passwordReason),
                            color = LuwakTokens.Danger,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        if (trimmedPassword.isEmpty()) {
                            tr("Tanpa kata sandi, file berisi kredensial apa adanya — simpan hanya di tempat yang kamu percaya.")
                        } else {
                            tr("File terenkripsi kata sandi. Kalau kata sandi lupa, cadangan tidak bisa dibuka lagi.")
                        },
                        color = LuwakTokens.Danger,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val password = trimmedPassword
                            .takeIf { it.isNotEmpty() }
                        showBackupDialog = false
                        backupPassword = ""
                        backupPasswordRepeat = ""
                        viewModel.prepareBackup(password) { name, content ->
                            onBackupSaveClick(name, content)
                        }
                    },
                    enabled = passwordOk && state.servers.isNotEmpty()
                ) { Text(tr("Simpan Cadangan")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackupDialog = false
                    backupPassword = ""
                    backupPasswordRepeat = ""
                }) { Text(tr("Batal")) }
            }
        )
    }
    // Pulihkan: cadangan terkunci minta kata sandi.
    if (state.pendingBackupLockedName != null) {
        var restorePassword by remember { mutableStateOf("") }
        var restorePasswordVisible by remember {
            mutableStateOf(false)
        }
        AlertDialog(
            onDismissRequest = { viewModel.cancelPendingBackup() },
            title = { Text(tr("Cadangan Terkunci")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("File cadangan") + " \"" +
                            state.pendingBackupLockedName +
                            "\" " +
                            tr("terkunci kata sandi. Masukkan kata sandi saat cadangan dibuat."),
                        color = LuwakTokens.Muted,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text(tr("Kata sandi")) },
                        visualTransformation = if (
                            restorePasswordVisible
                        ) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    restorePasswordVisible =
                                        !restorePasswordVisible
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (
                                        restorePasswordVisible
                                    ) {
                                        LuwakIcons.VisibilityOff
                                    } else {
                                        LuwakIcons.Visibility
                                    },
                                    contentDescription = if (
                                        restorePasswordVisible
                                    ) {
                                        tr("Sembunyikan kata sandi")
                                    } else {
                                        tr("Lihat kata sandi")
                                    },
                                    tint = LuwakTokens.Muted
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        tr(
                            "Spasi di awal/akhir diabaikan " +
                                "(dipotong), sama seperti " +
                                "saat cadangan dibuat."
                        ),
                        color = LuwakTokens.Muted,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.unlockPendingBackup(
                            restorePassword.trim()
                        )
                        restorePassword = ""
                    },
                    enabled = restorePassword.trim().isNotEmpty() &&
                        !state.importRunning
                ) { Text(tr("Buka Cadangan")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.cancelPendingBackup()
                }) { Text(tr("Batal")) }
            }
        )
    }
    // Pulihkan: konfirmasi gabung / timpa.
    state.pendingRestoreCount?.let { backupCount ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelRestore() },
            title = { Text(tr("Pulihkan Cadangan?")) },
            text = {
                Text(
                    (state.pendingRestoreName?.let { name ->
                        tr("File:") + " \"$name\"\n\n"
                    } ?: "") +
                        tr("Cadangan berisi") + " $backupCount " +
                        tr("konfig. Daftar sekarang") +
                        " ${state.servers.size} " + tr("konfig.") +
                        "\n\n" +
                        tr("Gabung: konfig cadangan ditambahkan, yang sama persis dilewati, daftar sekarang tidak dihapus.") +
                        "\n\n" +
                        tr("Timpa Semua: daftar sekarang diganti isi cadangan.")
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.resolveRestore(replace = false)
                    }) { Text(tr("Gabung")) }
                    TextButton(onClick = {
                        viewModel.resolveRestore(replace = true)
                    }) {
                        Text(
                            tr("Timpa Semua"),
                            color = LuwakTokens.Danger
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelRestore() }) {
                    Text(tr("Batal"))
                }
            }
        )
    }
    val target = editorTarget
    if (target != null) {
        Column(
            modifier = modifier.fillMaxSize().padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (target) {
                EditorTarget.New -> ConfigEditorForm(
                    initial = null,
                    initiallyActive = false,
                    onCancel = { requestCloseEditor() },
                    onDirtyChanged = {
                        editorDirty = it
                        onEditorDirtyChanged(it)
                    },
                    draftResetKey = draftResetKey,
                    onSave = { config, makeActive ->
                        val saved = viewModel.addManualConfig(config, makeActive)
                        if (saved) setEditorTarget(null)
                        saved
                    }
                )
                is EditorTarget.Edit -> ConfigEditorForm(
                    initial = target.server.config,
                    initiallyActive = target.server.id == state.activeConfigId,
                    onCancel = { requestCloseEditor() },
                    onDirtyChanged = {
                        editorDirty = it
                        onEditorDirtyChanged(it)
                    },
                    draftResetKey = draftResetKey,
                    onSave = { config, makeActive ->
                        val saved = viewModel.updateConfig(
                            target.server.id, config, makeActive
                        )
                        if (saved) setEditorTarget(null)
                        saved
                    }
                )
            }
        }
        return
    }
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 0.2.32 (item 17): tombol berkelompok —
        // TAMBAH KONFIG / BAGIKAN / CADANGAN. Dulu 7
        // tombol datar dan tidak tertulis bahwa Ekspor
        // hanya untuk konfig aktif. Judul "Konfig" ada
        // di header MainActivity. 0.2.58 mock Konfig
        // kecil pilihan conk: tombol utama 40dp, tombol
        // lain 38dp, jarak 6dp — ramping tapi tetap
        // nyaman diketuk, fungsi tidak berubah.
        ConfigGroupLabel("TAMBAH KONFIG")
        Button(
            onClick = { showPasteDialog = true },
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            // 0.1.82: gradasi merah-cyan kayak CONNECT +
            // outline emas + teks putih (cyan penuh susah
            // dibaca di screenshot conk).
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.OnConnectGradient
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                )
        ) {
            Text(
                tr("Tempel Link / Akun / JSON"),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onImportClick,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Pink),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text(tr("Impor File"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { setEditorTarget(EditorTarget.New) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text(tr("Manual"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
        }
        // 0.2.23 QR konfig: pindai kamera / QR dari
        // gambar, jalur impor yang sama sesudah terbaca.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onScanQrClick,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Cyan),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text(tr("Pindai QR"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = onQrImageClick,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text(tr("QR dari Gambar"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
        }
        Text(
            tr("Format: .lwk \u00b7 JSON \u00b7 link URI \u00b7 .ovpn \u00b7 QR"),
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        ConfigGroupLabel("BAGIKAN")
        OutlinedButton(
            onClick = onExportClick,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            border = BorderStroke(1.dp, LuwakTokens.Cyan),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
            modifier = Modifier.fillMaxWidth().height(38.dp)
        ) { Text(tr("Ekspor / Buat QR"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
        Text(
            tr("Hanya konfig aktif."),
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        ConfigGroupLabel("CADANGAN")
        // 0.2.24 cadangkan/pulihkan semua konfig.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { showBackupDialog = true },
                enabled = state.servers.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Cyan),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text(tr("Cadangkan Semua"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = onRestoreClick,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text(tr("Pulihkan"), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
        }
        // Banner hasil aksi terakhir (0.2.32 item 18):
        // status ditulis ulang per aksi di ViewModel —
        // berhasil aksi itu = hijau, gagal = merah,
        // netral/berjalan = emas. Tombol Ke Beranda —
        // CONNECT hanya bila aksi itu baru menjadikan
        // konfig aktif (lastMessageShowConnect); ping
        // gagal tidak hijau dan tidak ada tombol itu.
        // Bisa ditutup, tidak menempel selamanya.
        if (state.lastMessage.isNotBlank()) {
            val ok = state.lastImportOk
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .background(LuwakTokens.InnerCard)
                    .border(
                        1.dp,
                        when (ok) {
                            true -> LuwakTokens.Green
                            false -> LuwakTokens.Danger
                            null -> LuwakTokens.Gold
                        },
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                    .goldCornerLines(LuwakTokens.ChipRadius)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (ok) {
                            true -> tr("✓ Berhasil")
                            false -> tr("⚠ Gagal")
                            null -> tr("Info")
                        },
                        color = when (ok) {
                            true -> LuwakTokens.Green
                            false -> LuwakTokens.Danger
                            null -> LuwakTokens.Gold
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr(state.lastMessage),
                        color = LuwakTokens.White,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.clearMessage() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = LuwakIcons.Close,
                            contentDescription = tr("Tutup pesan"),
                            tint = LuwakTokens.Muted
                        )
                    }
                }
                if (state.lastMessageShowConnect) {
                    Button(
                        onClick = onBackToHome,
                        shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                        border = BorderStroke(1.dp, LuwakTokens.Gold),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = LuwakTokens.OnConnectGradient
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .background(
                                LuwakTokens.ConnectGradient,
                                RoundedCornerShape(LuwakTokens.ButtonRadius)
                            )
                    ) {
                        Text(tr("Ke Beranda — CONNECT"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Daftar server menggantikan ringkasan "Config aktif"
        // yang lama — config aktif tetap terlihat (border cyan
        // + label "Aktif") di dalam daftar ini.
        if (state.servers.isEmpty()) {
            Text(
                tr("Belum ada konfig — impor file atau buat manual di atas."),
                color = LuwakTokens.Muted,
                fontSize = 13.sp
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${tr("Daftar Server")} (${state.servers.size})",
                    color = LuwakTokens.Gold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.autoPing() },
                    enabled = !state.autoPingRunning,
                    shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                    border = BorderStroke(1.dp, LuwakTokens.Gold),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = LuwakTokens.OnConnectGradient,
                        disabledContainerColor = Color.Transparent,
                        disabledContentColor = LuwakTokens.White
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(44.dp).then(
                        if (state.autoPingRunning) {
                            Modifier.background(LuwakTokens.InnerCard, RoundedCornerShape(LuwakTokens.ButtonRadius))
                        } else {
                            Modifier.background(LuwakTokens.ConnectGradient, RoundedCornerShape(LuwakTokens.ButtonRadius))
                        }
                    )
                ) {
                    Text(
                        if (state.autoPingRunning) {
                            // Point 12: progres n/total.
                            "${tr("Ping Semua")} ${state.autoPingDone}/${state.autoPingTotal}"
                        } else {
                            tr("Ping Semua")
                        },
                        fontSize = 12.sp, maxLines = 1, softWrap = false
                    )
                }
                if (state.autoPingRunning) {
                    Button(
                        onClick = { viewModel.cancelAutoPing() },
                        shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                        border = BorderStroke(1.dp, LuwakTokens.Danger),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = LuwakTokens.Danger
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(44.dp).padding(start = 6.dp)
                    ) {
                        Text(
                            tr("Batal"),
                            fontSize = 12.sp, maxLines = 1, softWrap = false
                        )
                    }
                }
            }
            // Pencarian daftar (sebaiknya batch 5):
            // saring tampilan saja — urutan, aktif,
            // favorit, dan Ping Semua tetap atas
            // daftar utuh. Cocok nama/mode/host/file.
            OutlinedTextField(
                value = serverSearch,
                onValueChange = { serverSearch = it },
                placeholder = {
                    Text(tr("Cari nama / mode / host / file…"))
                },
                singleLine = true,
                trailingIcon = if (serverSearch.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { serverSearch = "" },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = LuwakIcons.Close,
                                contentDescription =
                                    tr("Hapus pencarian"),
                                tint = LuwakTokens.Muted
                            )
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth()
            )
            val searchQuery = serverSearch.trim().lowercase()
            val visibleServers = if (searchQuery.isEmpty()) {
                state.servers
            } else {
                state.servers.filter { server ->
                    val config = server.config
                    config.name.lowercase()
                        .contains(searchQuery) ||
                        config.mode.label.lowercase()
                            .contains(searchQuery) ||
                        config.serverHost.lowercase()
                            .contains(searchQuery) ||
                        config.sourceFileName.lowercase()
                            .contains(searchQuery)
                }
            }
            if (searchQuery.isNotEmpty()) {
                Text(
                    tr("Hasil pencarian:") +
                        " ${visibleServers.size} " +
                        tr("dari") + " ${state.servers.size} " +
                        tr("konfig"),
                    color = LuwakTokens.Muted,
                    fontSize = 12.sp
                )
            }
            if (visibleServers.isEmpty()) {
                Text(
                    tr(
                        "Tidak ada konfig yang cocok dengan " +
                            "pencarian itu — daftar utuh " +
                            "tidak berubah, hapus pencarian " +
                            "untuk melihat semuanya."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 13.sp
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .background(LuwakTokens.InnerCard)
                    .goldCornerLines(LuwakTokens.ChipRadius)
                    .padding(vertical = 2.dp)
            ) {
                visibleServers.forEachIndexed { index, server ->
                    if (index > 0) HorizontalDivider(color = LuwakTokens.Muted.copy(alpha = 0.18f))
                    ServerRow(
                        server = server,
                        isActive = server.id == state.activeConfigId,
                        isFastest = server.id == state.fastestServerId,
                        onSelect = { viewModel.selectConfig(server.id) },
                        onEdit = { setEditorTarget(EditorTarget.Edit(server)) },
                        onToggleFavorite = { viewModel.toggleFavorite(server.id) },
                        onDelete = { pendingDelete = server }
                    )
                }
            }
            Text(
                tr("Ketuk baris = jadikan aktif. Ping Semua = ping host tiap server, bukan kecepatan tunnel."),
                color = LuwakTokens.Muted,
                fontSize = 12.sp
            )
            val fastest = state.servers.firstOrNull { it.id == state.fastestServerId }
            if (fastest != null && fastest.id != state.activeConfigId) {
                Button(
                    onClick = { viewModel.selectConfig(fastest.id) },
                    shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LuwakTokens.Pink,
                        contentColor = LuwakTokens.OnPink
                    ),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text("${tr("Pakai yang tercepat")}: ${fastest.config.name} (${fastest.lastPingMs}ms)", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Target editor manual: buat baru, atau edit entri tertentu. */
private sealed interface EditorTarget {
    object New : EditorTarget
    data class Edit(val server: StoredServer) : EditorTarget
}

/**
 * Satu baris daftar server.
 *
 * Ketuk baris = jadikan aktif. IconButton edit/bintang/hapus
 * di dalam baris punya clickable sendiri, jadi ketukannya
 * ditelan tombol itu dan TIDAK ikut mengaktifkan baris
 * (Compose: clickable dalam menelan klik sebelum clickable
 * luar).
 */
@Composable
private fun ServerRow(
    server: StoredServer,
    isActive: Boolean,
    isFastest: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val config = server.config
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .background(
                if (isActive) LuwakTokens.InnerCardTintCyan else Color.Transparent
            )
            // 0.1.65: garis emas sudut seperti kartu Home;
            // border cyan penuh hanya untuk server AKTIF
            // (penanda status, bersama tint + label "Aktif").
            .then(
                if (isActive) {
                    Modifier.border(
                        1.dp,
                        LuwakTokens.Cyan,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    config.name,
                    // 0.1.76 A1: nama konfig emas di latar
                    // kartu gelap (kontras ~8,95:1).
                    color = LuwakTokens.Gold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    // Nama panjang membungkus 2 baris,
                    // bukan kepotong ellipsis (item 29).
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isActive) {
                    Text(
                        tr("Aktif"),
                        color = LuwakTokens.OnCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(LuwakTokens.Cyan)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (isFastest) {
                    Text(
                        tr("Tercepat"),
                        color = LuwakTokens.OnPink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(LuwakTokens.Pink)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            // 0.2.32 (item 29): mode · host:port · ping.
            // Host di daftar konfig sendiri boleh tampil
            // (ini bukan log yang dibagikan). Ping yang
            // tidak merespons ditulis apa adanya.
            Text(
                text = buildString {
                    append(config.mode.label)
                    if (config.serverHost.isNotBlank()) {
                        append(" · ${config.serverHost}")
                        if (config.serverPort > 0) {
                            append(":${config.serverPort}")
                        }
                    } else if (config.serverPort > 0) {
                        append(" · port ${config.serverPort}")
                    }
                    when {
                        server.lastPingMs != null ->
                            append(" · ping ${server.lastPingMs}ms")
                        server.lastPingAtMillis != null &&
                            config.serverHost.isNotBlank() ->
                            append(" · ping tidak merespons")
                    }
                },
                color = LuwakTokens.Muted,
                fontSize = 12.sp,
                maxLines = 2
            )
            // Badge masa berlaku (sebaiknya batch 5):
            // hanya konfig bermasa berlaku absolut yang
            // dapat badge Kedaluwarsa / Belum
            // kedaluwarsa + tanggalnya (WIB, zona yang
            // sama dengan pengisian ekspor). Tanpa masa
            // berlaku = tanpa badge, tidak diklaim
            // apa-apa. Relatif expiredInDays statis
            // ditulis apa adanya, bukan sisa nyata.
            if (config.expiresAtEpochMs > 0L) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement =
                        Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        if (config.isExpired) {
                            tr("Kedaluwarsa")
                        } else {
                            tr("Belum kedaluwarsa")
                        },
                        color = if (config.isExpired) {
                            LuwakTokens.OnPink
                        } else {
                            LuwakTokens.OnCyan
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (config.isExpired) {
                                    LuwakTokens.Pink
                                } else {
                                    LuwakTokens.Cyan
                                }
                            )
                            .padding(
                                horizontal = 8.dp, vertical = 2.dp
                            )
                    )
                    Text(
                        (if (config.isExpired) {
                            tr("berakhir")
                        } else {
                            tr("s.d.")
                        }) + " " +
                            formatExpiryWib(
                                config.expiresAtEpochMs
                            ) + " WIB",
                        color = if (config.isExpired) {
                            LuwakTokens.Danger
                        } else {
                            LuwakTokens.Muted
                        },
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else if (config.expiredInDays != null) {
                Text(
                    tr("Masa aktif relatif dari sumber:") +
                        " ${config.expiredInDays} " +
                        tr(
                            "hari (bukan sisa nyata dari " +
                                "sekarang)"
                        ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (config.sourceFileName.isNotBlank()) {
                Text(
                    tr("File: ") + config.sourceFileName,
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = LuwakIcons.Edit,
                contentDescription = "${tr("Edit konfig")} ${config.name}",
                tint = LuwakTokens.Cyan,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = if (server.favorite) LuwakIcons.Star else LuwakIcons.StarBorder,
                contentDescription = if (server.favorite) tr("Hapus dari favorit") else tr("Jadikan favorit"),
                tint = if (server.favorite) LuwakTokens.Cyan else LuwakTokens.Muted,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = LuwakIcons.Delete,
                contentDescription = "${tr("Hapus konfig")} ${config.name}",
                tint = LuwakTokens.Danger,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Label grup tombol Konfig (0.2.32 item 17). */
@Composable
private fun ConfigGroupLabel(text: String) {
    Text(
        tr(text),
        color = LuwakTokens.Gold,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/**
 * Kolom kata sandi cadangan + ikon mata (0.2.32
 * item 19), pola sama ekspor/editor. Area ketuk
 * mata 44dp (item 25).
 */
@Composable
private fun BackupPasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(tr(label)) },
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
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
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Tanggal masa berlaku badge daftar server, zona
 * Asia/Jakarta (WIB) — zona yang sama dengan
 * pengisian masa berlaku di Ekspor, supaya tanggal
 * yang dibaca sama dengan yang diisi pembuatnya.
 */
private fun formatExpiryWib(epochMs: Long): String {
    val format = SimpleDateFormat(
        "dd MMM yyyy HH:mm", Locale("id", "ID")
    )
    format.timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    return format.format(Date(epochMs))
}
