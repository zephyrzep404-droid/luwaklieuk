package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Statistik traffic tunnel sesi ini, dihitung LuwakVpnService
 * dari counter native hev (TProxyGetStats) tiap 1 detik.
 *
 * Arah (diverifikasi dari sumber hev-socks5-tunnel.c):
 * - tx = paket yang DIBACA dari TUN (perangkat -> tunnel)
 *   = UPLOAD dari sudut pandang user.
 * - rx = paket yang DITULIS ke TUN (tunnel -> perangkat)
 *   = DOWNLOAD dari sudut pandang user.
 * Counter native di-reset tiap tunnel start, jadi total di
 * sini adalah total SESI koneksi ini. Arah label tetap perlu
 * diverifikasi di perangkat nyata sebelum diklaim pasti.
 */
data class TunnelStats(
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
    val totalDownloadBytes: Long,
    val totalUploadBytes: Long
)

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

    /**
     * Statistik live; null = tidak terhubung ATAU statistik
     * tidak tersedia (tun2socks native tidak jalan / fallback
     * NoOp). UI menampilkan "—" untuk null, bukan angka contoh.
     */
    private val _stats = MutableStateFlow<TunnelStats?>(null)
    val stats: StateFlow<TunnelStats?> = _stats.asStateFlow()

    fun emit(line: LogLine) { _logs.tryEmit(line) }
    fun setConnected(value: Boolean) { _connected.value = value }
    fun setStats(value: TunnelStats?) { _stats.value = value }
}
