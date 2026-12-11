package com.luwaklieuk.tunnel.ui.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Config — gaya Luwaklieuk, cara kerja ala HTTP Custom.
 *
 * Isinya:
 * - Daftar format yang bisa masuk: .lwk, .hc, .ehi, .dtunnel/.dt
 * - Tombol Import BEKERJA: file picker di MainActivity
 *   (ActivityResultContracts.GetContent), bytes-nya diteruskan
 *   ke ConfigViewModel.importFile.
 * - Ringkasan config aktif setelah impor berhasil
 * - Pesan gagal yang jelas, termasuk untuk .ehi terenkripsi
 *
 * Halaman ini TIDAK connect. Connect tetap dari Home.
 */
@Composable
fun ConfigScreen(
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConfigViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Config", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        Text("Impor config dari file:", color = LuwakTokens.Muted, fontSize = 14.sp)
        state.supportedFormats.forEach { format ->
            Text("• ${format.label}", color = LuwakTokens.White, fontSize = 14.sp)
        }
        Button(
            onClick = onImportClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Import File Config")
        }
        Button(
            onClick = { viewModel.importManualSample() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Isi Manual (Contoh SG-VIP-LUWAK)")
        }
        Text(state.lastMessage, color = LuwakTokens.Muted, fontSize = 13.sp)
        state.activeConfig?.let { config ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Config aktif:", color = LuwakTokens.Cyan, fontWeight = FontWeight.Bold)
                Text("Nama: ${config.name}", color = LuwakTokens.White)
                Text("Mode: ${config.mode.label}", color = LuwakTokens.White)
                Text("Server: ${config.serverHost}:${config.serverPort}", color = LuwakTokens.White)
                Text("Sumber: ${config.sourceFormat.label} — ${config.sourceFileName}", color = LuwakTokens.White)
            }
        }
    }
}
