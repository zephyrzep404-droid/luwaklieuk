package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bus log + status koneksi antara LuwakVpnService (proses service)
 * dan HomeViewModel (UI). Service emit log lewat sini, UI
 * mengumpulkannya dan menampilkan di Home/Logs.
 * Catatan: SharedFlow tanpa replay — log yang dikirim saat UI
 * belum mengumpulkan akan hilang. Service hanya mulai emit
 * setelah CONNECT ditekan dari UI yang sudah mengumpulkan.
 */
object TunnelLogBus {
    private val _logs = MutableSharedFlow<LogLine>(extraBufferCapacity = 64)
    val logs: SharedFlow<LogLine> = _logs.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    fun emit(line: LogLine) { _logs.tryEmit(line) }
    fun setConnected(value: Boolean) { _connected.value = value }
}
