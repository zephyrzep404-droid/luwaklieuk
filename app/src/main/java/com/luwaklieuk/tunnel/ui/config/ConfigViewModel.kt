package com.luwaklieuk.tunnel.ui.config

import androidx.lifecycle.ViewModel
import com.luwaklieuk.tunnel.core.config.ConfigDetector
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.notifications.NotificationStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ConfigUiState(
    val activeConfig: LuwakConfig? = null,
    val lastMessage: String = "Belum ada config diimpor. Pilih file .lwk, .hc, .ehi, atau .dtunnel/.dt",
    val supportedFormats: List<ConfigFormat> = ConfigFormat.entries
)

/**
 * Halaman Config: impor file, bukan edit koneksi.
 * ViewModel hanya memanggil ConfigDetector.import(), lalu
 * menyimpan hasilnya sebagai activeConfig.
 */
class ConfigViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ConfigUiState())
    val uiState: StateFlow<ConfigUiState> = _uiState.asStateFlow()

    fun importFile(fileName: String, bytes: ByteArray) {
        when (val result = ConfigDetector.import(fileName, bytes)) {
            is ImportResult.Success -> {
                _uiState.update {
                    it.copy(
                        activeConfig = result.config,
                        lastMessage = "Berhasil impor ${result.config.sourceFileName} " +
                            "(${result.config.sourceFormat.label}) -> mode ${result.config.mode.label}"
                    )
                }
                NotificationStore.add(
                    "Config diimpor",
                    "${result.config.sourceFileName} (${result.config.sourceFormat.label}) • mode ${result.config.mode.label}"
                )
            }
            is ImportResult.Failure -> {
                _uiState.update {
                    it.copy(lastMessage = "Gagal impor ${result.fileName}: ${result.reason}")
                }
                NotificationStore.add(
                    "Gagal impor config",
                    "${result.fileName}: ${result.reason}"
                )
            }
        }
    }

    /** Isi manual — untuk .ehi terenkripsi: user salin datanya, lalu simpan sebagai .lwk.
     * Config KOSONG: dulu fungsi ini membuat config contoh
     * SG-VIP-LUWAK (sg-01.luwaklieuk.id / m.tiktok.com) dari
     * gambar referensi. Sekarang semua kolom kosong — user isi
     * server, username, dan password aslinya sendiri. */
    fun importManualBlank() {
        val blank = LuwakConfig(
            name = "Config Manual",
            mode = com.luwaklieuk.tunnel.core.TunnelMode.SSH_WEBSOCKET,
            serverHost = "",
            serverPort = 443,
            sshUsername = "",
            sshPassword = "",
            payload = "",
            sni = "",
            expiredInDays = null,
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "config-manual.lwk"
        )
        _uiState.update {
            it.copy(activeConfig = blank, lastMessage = "Config manual kosong dibuat — isi server, username, dan password asli sebelum connect.")
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(lastMessage = "") }
    }
}
