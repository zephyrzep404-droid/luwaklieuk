package com.luwaklieuk.tunnel.ui.tools

import com.luwaklieuk.tunnel.ui.i18n.tr

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.core.tools.SplitMode
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val label: String, val packageName: String)

/**
 * Pemilih aplikasi untuk Per-app VPN.
 *
 * Daftar aplikasi terinstal yang punya launch intent (supaya daftar
 * masuk akal, bukan semua service di sistem), dimuat di Dispatchers.IO.
 * Pilihan disimpan ke SharedPreferences via PerAppVpnStore — dibaca
 * LuwakVpnService saat connect. Kosong = semua aplikasi lewat VPN.
 *
 * Back Android = Batal (0.1.12): kembali ke layar Tools
 * tanpa menyimpan, sama persis tombol Batal — dulu back
 * dari sini langsung pulang ke Home (BackHandler
 * MainActivity) dan pilihan yang belum disimpan hilang
 * tanpa penjelasan. Centang yang belum disimpan memang
 * tidak disimpan oleh back; itu perilaku Batal yang sama.
 *
 * Catatan: di Android 11+ daftar ini lengkap karena manifest
 * mendeklarasikan <queries> untuk launcher intent; tanpa itu sistem
 * hanya menampilkan sebagian aplikasi.
 */
@Composable
fun AppPickerScreen(
    modifier: Modifier = Modifier,
    // Mode split tunneling awal dari ToolsViewModel;
    // pilihan di sini disimpan saat tombol Simpan.
    initialSplitMode: SplitMode = SplitMode.ALL,
    onClose: () -> Unit = {},
    onSaved: () -> Unit = {},
    // 0.2.36 batch 3 (sisa item 15 lama): kotor
    // dilaporkan ke MainActivity supaya panah header /
    // tab bawah / drawer juga wajib dialog buang,
    // bukan cuma back/Batal di layar ini.
    onDirtyChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var splitMode by remember { mutableStateOf(initialSplitMode) }
    var query by rememberSaveable { mutableStateOf("") }
    // Snapshot tersimpan saat halaman dibuka, untuk
    // dialog buang-perubahan (0.2.32 item 39). Null =
    // belum selesai dimuat, belum bisa kotor.
    var savedMode by remember { mutableStateOf<SplitMode?>(null) }
    var savedSelected by remember {
        mutableStateOf<Set<String>?>(null)
    }
    var showDiscardDialog by remember { mutableStateOf(false) }
    val dirty = savedMode != null &&
        (splitMode != savedMode || selected != savedSelected)
    fun requestClose() {
        if (dirty) {
            showDiscardDialog = true
        } else {
            onClose()
        }
    }
    // Back = Batal: handler ini terdaftar sesudah handler
    // MainActivity (komposisi anak), jadi dialah yang jalan
    // — kembali ke layar asal, bukan Home. Ada perubahan
    // belum disimpan = dialog dulu, tidak hilang diam-diam.
    BackHandler { requestClose() }
    LaunchedEffect(dirty) { onDirtyChanged(dirty) }
    DisposableEffect(Unit) {
        onDispose { onDirtyChanged(false) }
    }

    LaunchedEffect(Unit) {
        val loadedSelected = withContext(Dispatchers.IO) {
            PerAppVpnStore.readSelectedPackages(context) -
                context.packageName
        }
        val loadedMode = withContext(Dispatchers.IO) {
            PerAppVpnStore.readMode(context)
        }
        selected = loadedSelected
        splitMode = loadedMode
        savedSelected = loadedSelected
        savedMode = loadedMode
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }

    val loadedApps = apps
    val filtered = loadedApps
        ?.filter {
            query.isBlank() ||
                it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
        .orEmpty()

    // 0.2.36 batch 3: satu LazyColumn untuk semua isi
    // + tombol Simpan/Batal terpaku di bawah. Dulu
    // kolom tetap (judul+mode+cari+hitung) + daftar
    // weight: di HP pendek jumlah tetapnya melebihi
    // layar dan tombol kepotong navigasi bawah
    // (screenshot conk 21:41). Sekarang yang mengalah
    // daftarnya, tombol selalu utuh terlihat.
    Column(
        modifier = modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                .background(LuwakTokens.Card)
                .goldCornerLines(LuwakTokens.ChipRadius)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {
                Text(tr("Pilih Aplikasi (Per-app VPN)"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.Gold)
                Text(
                    tr(
                        "Pilih mode, lalu centang aplikasi. " +
                            "Perubahan wajib Simpan — Batal/back " +
                            "tanpa Simpan membuang perubahan. " +
                            "Berlaku CONNECT berikutnya."
                    ),
                    color = LuwakTokens.Muted, fontSize = 12.sp
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                        .background(LuwakTokens.InnerCard)
                        .goldCornerLines(LuwakTokens.ChipRadius)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        tr("Mode Per-app VPN"),
                        color = LuwakTokens.Gold, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    SplitModeRow(
                        title = tr("Semua aplikasi"),
                        caption = tr("Semua lewat VPN, daftar disimpan tidak dipakai."),
                        selected = splitMode == SplitMode.ALL
                    ) { splitMode = SplitMode.ALL }
                    SplitModeRow(
                        title = tr("Hanya terpilih"),
                        caption = tr("Hanya yang dicentang lewat VPN."),
                        selected = splitMode == SplitMode.ONLY_SELECTED
                    ) { splitMode = SplitMode.ONLY_SELECTED }
                    SplitModeRow(
                        title = tr("Kecualikan terpilih"),
                        caption = tr("Semua lewat VPN kecuali yang dicentang."),
                        selected = splitMode == SplitMode.EXCLUDE_SELECTED
                    ) { splitMode = SplitMode.EXCLUDE_SELECTED }
                }
                if (splitMode != SplitMode.ALL && selected.isEmpty()) {
                    Text(
                        tr("⚠ Belum ada aplikasi dipilih — semua aplikasi lewat VPN."),
                        color = LuwakTokens.Danger, fontSize = 11.sp
                    )
                }
                if (splitMode == SplitMode.ALL) {
                    Text(
                        tr(
                            "Mode Semua aplikasi: daftar di bawah " +
                                "nonaktif dan pilihan tersimpan " +
                                "tidak dipakai."
                        ),
                        color = LuwakTokens.Muted, fontSize = 11.sp
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(tr("Cari aplikasi")) },
                    singleLine = true,
                    enabled = splitMode != SplitMode.ALL,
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
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${selected.size} ${tr("aplikasi dipilih")}",
                        color = LuwakTokens.White, fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { selected = emptySet() },
                        enabled = splitMode != SplitMode.ALL &&
                            selected.isNotEmpty()
                    ) {
                        Text(
                            tr("Kosongkan"),
                            color = if (
                                splitMode != SplitMode.ALL &&
                                selected.isNotEmpty()
                            ) {
                                LuwakTokens.Gold
                            } else {
                                LuwakTokens.Muted
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                }
            }
            if (loadedApps == null) {
                item {
                    PickerInfoText(tr("Memuat aplikasi…"))
                }
            } else if (filtered.isEmpty()) {
                item {
                    PickerInfoText(
                        tr("Tidak ada aplikasi yang cocok.")
                    )
                }
            } else {
            itemsIndexed(
                filtered,
                key = { _, app -> app.packageName }
            ) { index, app ->
                val checked = app.packageName in selected
                fun setChecked(isChecked: Boolean) {
                    selected = if (isChecked) {
                        selected + app.packageName
                    } else {
                        selected - app.packageName
                    }
                }
                if (index > 0) {
                    HorizontalDivider(
                        color = LuwakTokens.Muted
                            .copy(alpha = 0.18f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                        .background(
                            if (checked) {
                                LuwakTokens.InnerCardTintCyan
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable(
                            enabled =
                                splitMode != SplitMode.ALL
                        ) { setChecked(!checked) }
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { setChecked(it) },
                        enabled =
                            splitMode != SplitMode.ALL,
                        colors = CheckboxDefaults.colors(
                            checkedColor = LuwakTokens.Cyan,
                            checkmarkColor = LuwakTokens.OnCyan,
                            uncheckedColor = LuwakTokens.Muted
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            app.label,
                            color = LuwakTokens.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            app.packageName,
                            color = LuwakTokens.Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    PerAppVpnStore.saveMode(context, splitMode)
                    PerAppVpnStore.saveSelectedPackages(
                        context, selected - context.packageName
                    )
                    savedMode = splitMode
                    savedSelected =
                        selected - context.packageName
                    onSaved()
                },
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = LuwakTokens.OnConnectGradient
                ),
                modifier = Modifier.weight(1f).height(40.dp)
                    .background(
                        LuwakTokens.ConnectGradient,
                        RoundedCornerShape(LuwakTokens.ButtonRadius)
                    )
            ) {
                Text(tr("Simpan"), fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { requestClose() },
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                border = BorderStroke(1.dp, LuwakTokens.Cyan),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = LuwakTokens.Cyan
                ),
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Text(tr("Batal"))
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(tr("Buang perubahan?")) },
            text = {
                Text(
                    tr(
                        "Mode/centang Per-app VPN yang belum " +
                            "disimpan akan dibuang. Pilihan " +
                            "tersimpan sebelumnya tidak diubah."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    onClose()
                }) {
                    Text(
                        tr("Buang"),
                        color = LuwakTokens.Danger
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false }
                ) { Text(tr("Tetap di sini")) }
            }
        )
    }
}

/** Satu baris pilihan mode split tunneling. */
@Composable
private fun SplitModeRow(
    title: String,
    caption: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .background(
                if (selected) {
                    LuwakTokens.InnerCardTintCyan
                } else {
                    Color.Transparent
                }
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (selected) "◉" else "○",
            color = if (selected) {
                LuwakTokens.Cyan
            } else {
                LuwakTokens.Muted
            },
            fontSize = 15.sp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title, color = LuwakTokens.White,
                fontSize = 13.sp, fontWeight = FontWeight.Medium
            )
            Text(
                caption, color = LuwakTokens.Muted,
                fontSize = 11.sp, softWrap = true
            )
        }
    }
}

/** Teks info pemilih (memuat/kosong) sebagai kartu garis emas. */
@Composable
private fun PickerInfoText(text: String) {
    Text(
        text,
        color = LuwakTokens.White,
        fontSize = 12.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .background(LuwakTokens.InnerCard)
            .goldCornerLines(LuwakTokens.ChipRadius)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

/** Semua aplikasi terinstal yang bisa diluncurkan, diurutkan berdasarkan label. */
@Suppress("DEPRECATION")
private fun loadLaunchableApps(context: Context): List<AppInfo> {
    val pm: PackageManager = context.packageManager
    return pm.getInstalledApplications(0)
        .filter {
            it.packageName != context.packageName &&
                pm.getLaunchIntentForPackage(it.packageName) != null
        }
        .map { AppInfo(pm.getApplicationLabel(it).toString(), it.packageName) }
        .sortedBy { it.label.lowercase() }
}
