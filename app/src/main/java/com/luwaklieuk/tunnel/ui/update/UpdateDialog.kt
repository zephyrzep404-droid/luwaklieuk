package com.luwaklieuk.tunnel.ui.update

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.update.UpdateChecker
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Dialog update SATU implementasi (Batch 3 point 13):
 * dulu AlertDialog yang sama ditulis tiga tempat —
 * notifikasi otomatis Home, Cek Update manual drawer
 * TENTANG, dan Cek Update manual Pengaturan TENTANG —
 * jadi perbaikan teks/tombol bisa tertinggal di salah
 * satu tempat. Sekarang ketiganya lewat sini; yang
 * berbeda hanya judul + kalimat pengingat + apa yang
 * terjadi saat dialog ditutup:
 * - Manual ([ManualUpdateDialog]): judul "Cek Update",
 *   hasil gagal/sudah terbaru ditutup tombol "Tutup",
 *   versi baru tombol persis "Download" (keputusan
 *   conk) + "Nanti".
 * - Otomatis ([AutoUpdateDialog]): judul "Update
 *   tersedia", kalimat pengingat 3 hari, dan SEMUA
 *   jalan keluar (Download/Nanti/ketuk luar) memanggil
 *   [AutoUpdateDialog.onDismiss] supaya pemanggil
 *   menandai versi itu sudah diberitahukan.
 * Membuka tautan tetap lewat [UpdateChecker.openDownload]
 * (gagal membuka terlihat Toast, Batch 2 point 11).
 */

@Composable
fun ManualUpdateDialog(
    result: UpdateChecker.Result,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val newer = result is UpdateChecker.Result.Ok &&
        UpdateChecker.isNewer(
            result.latest,
            BuildConfig.VERSION_CODE
        )
    UpdateDialogCore(
        title = "Cek Update",
        message = when (result) {
            is UpdateChecker.Result.Failed ->
                "Gagal mengecek update: " +
                    result.reason +
                    ". Coba lagi saat ada koneksi."
            is UpdateChecker.Result.Ok ->
                if (newer) {
                    updateAvailableMessage(result.latest)
                } else {
                    "Sudah versi terbaru " +
                        "v${BuildConfig.VERSION_NAME}."
                }
        },
        // Batch 5 point 31: file yang tidak cocok ABI
        // HP ini tidak diberi tombol Download sama
        // sekali (tombol utama jadi Tutup), supaya
        // user 32-bit tidak mengunduh file 64-bit.
        downloadUrl = if (newer &&
            (result as UpdateChecker.Result.Ok)
                .latest.downloadMatchesDevice
        ) {
            result.latest.downloadUrl
        } else {
            null
        },
        onDownload = { url ->
            UpdateChecker.openDownload(context, url)
            onDismiss()
        },
        onDismiss = onDismiss
    )
}

@Composable
fun AutoUpdateDialog(
    latest: UpdateChecker.Latest,
    // Dipanggil untuk Download, Nanti, dan ketuk luar:
    // pemanggil menandai versi ini sudah diberitahukan
    // + mengosongkan state dialog. Untuk Download,
    // onDismiss jalan SEBELUM tautan dibuka, sama
    // seperti urutan lama di Home.
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    UpdateDialogCore(
        title = "Update tersedia",
        message = updateAvailableMessage(latest) +
            // Batch 2 point 11 (audit 20): pengingat
            // 3 hari sesudah Nanti disebut apa adanya
            // di dialog, tidak lagi tersembunyi.
            "\n\nNanti = diingatkan lagi " +
            "dalam 3 hari. Cek Update " +
            "manual tetap bisa kapan saja.",
        downloadUrl = if (latest.downloadMatchesDevice) {
            latest.downloadUrl
        } else {
            null
        },
        onDownload = { url ->
            onDismiss()
            UpdateChecker.openDownload(context, url)
        },
        onDismiss = onDismiss
    )
}

private fun updateAvailableMessage(
    latest: UpdateChecker.Latest
): String {
    val base = "Versi baru v" + latest.versionName +
        " tersedia (terpasang v" +
        BuildConfig.VERSION_NAME + ")." +
        if (latest.notes.isNotBlank()) {
            "\n\n" + latest.notes
        } else {
            ""
        }
    // Batch 5 point 31-32: ABI file Download disebut
    // apa adanya; ukuran/SHA256 manifest ditampilkan
    // untuk dicek manual sesudah unduh (app membuka
    // tautan di browser, tidak mengklaim memverifikasi
    // file hasil unduhan).
    val abiLine = if (latest.downloadMatchesDevice) {
        "\n\n" + tr("File Download:") + " " +
            latest.downloadAbiLabel + ", " +
            tr("sesuai HP ini.")
    } else {
        "\n\n" + tr(
            "Peringatan: file Download di dialog ini " +
                "tidak cocok dengan HP ini, jadi tombol " +
                "Download dimatikan. Pakai link manual " +
                "sesuai bit HP ini dari pengembang."
        ) + " (" + latest.downloadAbiLabel + ")"
    }
    val sizeLine = latest.sizeBytes?.let {
        " " + tr("Ukuran:") + " " + it + " byte."
    } ?: ""
    val shaLine = latest.sha256?.let {
        " SHA256: " + it + "."
    } ?: ""
    return base + abiLine + sizeLine + shaLine
}

@Composable
private fun UpdateDialogCore(
    title: String,
    message: String,
    // null = tidak ada versi baru: tombol utama
    // "Tutup", tanpa tombol "Nanti".
    downloadUrl: String?,
    onDownload: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(title)) },
        text = { Text(tr(message)) },
        confirmButton = {
            if (downloadUrl != null) {
                TextButton(
                    onClick = { onDownload(downloadUrl) },
                    // Batch 3 point 14: target sentuh
                    // tombol dialog minimal 48dp.
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(tr("Download")) }
            } else {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(tr("Tutup")) }
            }
        },
        dismissButton = {
            if (downloadUrl != null) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(tr("Nanti")) }
            }
        }
    )
}
