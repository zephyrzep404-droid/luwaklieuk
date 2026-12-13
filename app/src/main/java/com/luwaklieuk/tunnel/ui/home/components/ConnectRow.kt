package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Baris Impor Konfig + Ekspor Konfig berdampingan di tengah
 * Home (redesign 0.1.4). Dulu file ini berisi ConnectRow
 * (CONNECT diapit Custom DNS/Log Overlay); kedua toggle itu
 * sekarang pindah ke drawer PENGATURAN dan CONNECT jadi
 * tombol besar penuh di bawah baris ini.
 *
 * Impor membuka file picker yang sama dengan tab Config.
 * Ekspor menulis config aktif jadi file .lwk lewat dialog
 * simpan sistem (MainActivity) — file berisi kredensial,
 * peringatan ditampilkan sebelum dialog dibuka.
 */
@Composable
fun ImportExportRow(
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ImportExportButton(
            icon = Icons.Filled.FileDownload,
            label = "Impor Konfig",
            onClick = onImportClick,
            modifier = Modifier.weight(1f)
        )
        ImportExportButton(
            icon = Icons.Filled.FileUpload,
            label = "Ekspor Konfig",
            onClick = onExportClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ImportExportButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LuwakTokens.Cyan, modifier = Modifier.size(18.dp))
        Text(
            label,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}
