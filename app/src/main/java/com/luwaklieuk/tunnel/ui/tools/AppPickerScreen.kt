package com.luwaklieuk.tunnel.ui.tools

import com.luwaklieuk.tunnel.ui.i18n.tr

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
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
    // Toggle Per-app VPN ikut di sini (0.1.67): drawer
    // langsung membuka picker ini, jadi ON/OFF tidak perlu
    // balik ke Utilitas. State milik ToolsViewModel yang
    // sama dengan toggle Utilitas — tidak ada dua sumber.
    perAppVpnEnabled: Boolean = false,
    onTogglePerAppVpn: () -> Unit = {},
    onClose: () -> Unit = {},
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    // Back = Batal: handler ini terdaftar sesudah handler
    // MainActivity (komposisi anak), jadi dialah yang jalan
    // — kembali ke Tools, bukan Home.
    BackHandler { onClose() }
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        selected = withContext(Dispatchers.IO) {
            PerAppVpnStore.readSelectedPackages(context)
        }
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

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(tr("Pilih Aplikasi (Per-app VPN)"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        Text(
            "Hanya aplikasi yang dicentang yang lewat VPN saat Per-app VPN ON. " +
                "Kosong = semua aplikasi lewat VPN.",
            color = LuwakTokens.Muted, fontSize = 13.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (perAppVpnEnabled) {
                    "Per-app VPN: ON"
                } else {
                    "Per-app VPN: OFF — daftar di bawah diabaikan"
                },
                color = LuwakTokens.White, fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = perAppVpnEnabled,
                onCheckedChange = { onTogglePerAppVpn() }
            )
        }
        if (perAppVpnEnabled && selected.isEmpty()) {
            Text(
                "⚠ Belum ada aplikasi dipilih — semua aplikasi lewat VPN.",
                color = LuwakTokens.Gold, fontSize = 12.sp
            )
        }
        TextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(tr("Cari aplikasi")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "${selected.size} aplikasi dipilih",
            color = LuwakTokens.Cyan, fontSize = 13.sp
        )
        if (loadedApps == null) {
            Text(tr("Memuat aplikasi…"), color = LuwakTokens.Muted, fontSize = 13.sp)
        } else if (filtered.isEmpty()) {
            Text(tr("Tidak ada aplikasi yang cocok."), color = LuwakTokens.Muted, fontSize = 13.sp)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val checked = app.packageName in selected
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selected = if (isChecked) {
                                    selected + app.packageName
                                } else {
                                    selected - app.packageName
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = LuwakTokens.White, fontSize = 14.sp)
                            Text(app.packageName, color = LuwakTokens.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    PerAppVpnStore.saveSelectedPackages(context, selected)
                    onSaved()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(tr("Simpan"))
            }
            OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                Text(tr("Batal"))
            }
        }
    }
}

/** Semua aplikasi terinstal yang bisa diluncurkan, diurutkan berdasarkan label. */
@Suppress("DEPRECATION")
private fun loadLaunchableApps(context: Context): List<AppInfo> {
    val pm: PackageManager = context.packageManager
    return pm.getInstalledApplications(0)
        .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
        .map { AppInfo(pm.getApplicationLabel(it).toString(), it.packageName) }
        .sortedBy { it.label.lowercase() }
}
