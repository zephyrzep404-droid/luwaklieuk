package com.luwaklieuk.tunnel.ui.config

import androidx.lifecycle.ViewModel
import com.luwaklieuk.tunnel.core.config.ConfigDetector
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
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
            is ImportResult.Success -> _uiState.update {
                it.copy(
                    activeConfig = result.config,
                    lastMessage = "Berhasil impor ${result.config.sourceFileName} " +
                        "(${result.config.sourceFormat.label}) -> mode ${result.config.mode.label}"
                )
            }
            is ImportResult.Failure -> _uiState.update {
                it.copy(lastMessage = "Gagal impor ${result.fileName}: ${result.reason}")
            }
        }
    }

    /** Isi manual — untuk .ehi terenkripsi: user salin datanya, lalu simpan sebagai .lwk. */
    fun importManualSample() {
        val sample = LuwakConfig(
            name = "SG-VIP-LUWAK",
            mode = com.luwaklieuk.tunnel.core.TunnelMode.SSH_WEBSOCKET,
            serverHost = "sg-01.luwaklieuk.id",
            serverPort = 443,
            sshUsername = "user",
            sshPassword = "",
            payload = "GET / HTTP/1.1[crlf]Host: m.tiktok.com[crlf][crlf]",
            sni = "m.tiktok.com",
            expiredInDays = 12,
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "SG-VIP-LUWAK.lwk"
        )
        _uiState.update {
            it.copy(activeConfig = sample, lastMessage = "Config manual SG-VIP-LUWAK.lwk dibuat. Isi server/user/password asli di sini sebelum connect.")
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(lastMessage = "") }
    }
}
