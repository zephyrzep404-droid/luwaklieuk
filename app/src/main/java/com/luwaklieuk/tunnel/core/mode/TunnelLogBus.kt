package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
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
 * Status koneksi tunnel — SATU sumber kebenaran untuk service
 * dan UI (audit 0.1.12). Dulu status hanya Boolean connected,
 * jadi selama engine menghubungkan UI tetap menampilkan
 * DISCONNECTED/CONNECT dan ketukan kedua memulai CONNECT lagi
 * alih-alih membatalkan.
 *
 * Transisi sah:
 * - DISCONNECTED -> CONNECTING (HomeViewModel saat CONNECT
 *   ditekan, dikonfirmasi LuwakVpnService saat start diterima)
 * - CONNECTING -> CONNECTED (engine benar-benar Started)
 * - CONNECTING -> DISCONNECTED (engine/service gagal, izin
 *   VPN ditolak)
 * - CONNECTING/CONNECTED -> DISCONNECTING (user membatalkan /
 *   memutuskan; service masih menghentikan engine)
 * - DISCONNECTING -> DISCONNECTED (service selesai berhenti)
 */
enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING
}

/**
 * Bukti internet sesi ini (0.1.100): CONNECTED hanya berarti
 * engine + TUN naik; internet baru VERIFIED sesudah tes
 * DNS+HTTP internal lolos. CHECKING = tes belum selesai,
 * UNPROVEN = tes gagal (tunnel tetap naik, UI wajib
 * membedakannya, bukan hijau seolah internet jalan).
 */
enum class InternetProof {
    CHECKING,
    VERIFIED,
    UNPROVEN
}

/**
 * SOCKS lokal sesi berjalan (0.1.100): port acak + auth acak
 * per CONNECT diterbitkan service ke sini supaya Tools
 * Cek IP/Tes DNS memakai sesi yang sama, bukan port config
 * tersimpan lama. Hanya memori proses, dibersihkan saat
 * DISCONNECTED, tidak pernah di-log/diekspor.
 */
data class SessionSocks(
    val port: Int,
    val user: String,
    val pass: String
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

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    /**
     * Turunan Boolean lama, dipertahankan supaya pemanggil lama
     * tetap jalan. Selalu sinkron dengan [connectionState]:
     * true hanya saat CONNECTED (CONNECTING bukan terhubung).
     */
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

    /**
     * Kartu status Home 0.1.49: awal sesi CONNECTED (epoch
     * ms, untuk durasi), ping terakhir dari monitor kecepatan
     * (null = belum ada, -1 = gagal), dan IP publik lewat
     * tunnel (null = belum dicek, "" = cek gagal — UI jujur
     * menampilkan gagal, bukan IP karangan). Semua dibersihkan
     * saat DISCONNECTED supaya sesi lama tidak tampil live.
     */
    private val _sessionStartedAtMs = MutableStateFlow<Long?>(null)
    val sessionStartedAtMs: StateFlow<Long?> =
        _sessionStartedAtMs.asStateFlow()

    private val _lastPingMs = MutableStateFlow<Long?>(null)
    val lastPingMs: StateFlow<Long?> = _lastPingMs.asStateFlow()

    private val _tunnelIp = MutableStateFlow<String?>(null)
    val tunnelIp: StateFlow<String?> = _tunnelIp.asStateFlow()

    fun setLastPingMs(value: Long?) { _lastPingMs.value = value }

    fun setTunnelIp(value: String?) { _tunnelIp.value = value }

    /** Provider IP tunnel 0.1.52 (null = belum dicek,
     * "" = gagal — UI jujur). */
    private val _tunnelProvider = MutableStateFlow<String?>(null)
    val tunnelProvider: StateFlow<String?> =
        _tunnelProvider.asStateFlow()

    fun setTunnelProvider(value: String?) {
        _tunnelProvider.value = value
    }

    /** Alasan cek IP tunnel terakhir gagal (0.1.68), null =
     * belum gagal/berhasil. UI menampilkannya apa adanya
     * di samping "gagal dicek", bukan menebak penyebab. */
    private val _tunnelIpError = MutableStateFlow<String?>(null)
    val tunnelIpError: StateFlow<String?> =
        _tunnelIpError.asStateFlow()

    fun setTunnelIpError(value: String?) {
        _tunnelIpError.value = value
    }

    /**
     * Permintaan cek ulang IP tunnel manual (tombol refresh
     * Home, 0.1.68): penghitung naik tiap permintaan;
     * LuwakVpnService.speedLogLoop membandingkannya dan
     * langsung mengecek ulang, tidak menunggu jadwal
     * berkala. Tidak dibersihkan saat DISCONNECTED supaya
     * permintaan lama tidak terpicu ulang di sesi berikut
     * (service mencatat nilai terakhir saat loop mulai).
     */
    private val _tunnelIpRefreshRequest =
        MutableStateFlow(0L)
    val tunnelIpRefreshRequest: StateFlow<Long> =
        _tunnelIpRefreshRequest.asStateFlow()

    fun requestTunnelIpRefresh() {
        _tunnelIpRefreshRequest.value += 1L
    }

    /** Satu-satunya jalan mengubah status; [connected] ikut. */
    fun setConnectionState(state: ConnectionState) {
        _connectionState.value = state
        _connected.value = state == ConnectionState.CONNECTED
        when (state) {
            ConnectionState.CONNECTED -> {
                if (_sessionStartedAtMs.value == null) {
                    _sessionStartedAtMs.value =
                        System.currentTimeMillis()
                }
            }
            ConnectionState.DISCONNECTED -> {
                _sessionStartedAtMs.value = null
                _lastPingMs.value = null
                _tunnelIp.value = null
                _tunnelProvider.value = null
                _tunnelIpError.value = null
                _sessionSocks.value = null
                _internetProof.value = InternetProof.CHECKING
            }
            ConnectionState.CONNECTING -> {
                _internetProof.value = InternetProof.CHECKING
            }
            else -> Unit
        }
    }

    /**
     * Jalan lama (MainActivity: izin VPN ditolak). true =
     * CONNECTED, false = DISCONNECTED. JANGAN dipakai untuk
     * "meminta disconnect" — itu DISCONNECTING sampai service
     * benar-benar berhenti, bukan langsung DISCONNECTED.
     */
    fun setConnected(value: Boolean) {
        setConnectionState(
            if (value) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED
        )
    }

    fun setStats(value: TunnelStats?) { _stats.value = value }

    /**
     * Mode tunnel yang sedang menghubungkan/terhubung
     * (0.1.30), diisi LuwakVpnService saat CONNECT diterima
     * dan dibersihkan saat DISCONNECTED. Tools memakainya
     * untuk memutuskan jalur cek IP/DNS: mode SOCKS lewat
     * SOCKS lokal (app sendiri dikecualikan dari TUN),
     * OpenVPN langsung lewat TUN-nya.
     */
    private val _currentMode = MutableStateFlow<TunnelMode?>(null)
    val currentMode: StateFlow<TunnelMode?> = _currentMode.asStateFlow()

    fun setCurrentMode(mode: TunnelMode?) { _currentMode.value = mode }

    private val _sessionSocks = MutableStateFlow<SessionSocks?>(null)
    val sessionSocks: StateFlow<SessionSocks?> =
        _sessionSocks.asStateFlow()

    fun setSessionSocks(value: SessionSocks?) {
        _sessionSocks.value = value
    }

    /**
     * Channel direct-tcpip ditolak server sesi ini
     * (0.2.68): dihitung SocksProxyServer tiap percobaan
     * channel gagal, ditampilkan Diagnostik/Utilitas
     * tanpa host/IP tujuan. Direset saat sesi SOCKS baru
     * mulai, jadi angkanya milik sesi CONNECTED ini.
     */
    private val _channelRejectedCount = MutableStateFlow(0)
    val channelRejectedCount: StateFlow<Int> =
        _channelRejectedCount.asStateFlow()

    fun resetChannelRejectedCount() {
        _channelRejectedCount.value = 0
    }

    fun incrementChannelRejectedCount() {
        _channelRejectedCount.value += 1
    }

    /**
     * Paket UDP 443/QUIC yang dibuang sesi ini
     * (0.2.70): dihitung SocksProxyServer jalur SSH
     * saat UDP 443 tidak diteruskan (IPv6/domain/
     * UDPGW tidak tersedia atau kirim gagal), tanpa
     * alamat tujuan. Direset saat sesi SOCKS baru.
     * Mode non-SSH tidak mengisi counter ini.
     */
    private val _quicDroppedCount = MutableStateFlow(0)
    val quicDroppedCount: StateFlow<Int> =
        _quicDroppedCount.asStateFlow()

    fun resetQuicDroppedCount() {
        _quicDroppedCount.value = 0
    }

    fun incrementQuicDroppedCount() {
        _quicDroppedCount.value += 1
    }

    /**
     * Paket UDP 443/QUIC yang ditolak cepat sesi ini
     * (0.2.71): dihitung native hev saat ICMP
     * port-unreachable disintesis ke TUN, dipolling
     * service tiap detik ke sini. Terpisah dari
     * [quicDroppedCount] (dibuang diam-diam).
     */
    private val _quicRejectedCount = MutableStateFlow(0)
    val quicRejectedCount: StateFlow<Int> =
        _quicRejectedCount.asStateFlow()

    fun setQuicRejectedCount(value: Int) {
        _quicRejectedCount.value = value.coerceAtLeast(0)
    }

    /**
     * TCP IPv6 yang ditolak cepat sesi ini (0.2.71):
     * alamat AAAA dari DNS aman Chrome tidak bisa
     * disaring, jadi penolakan IPv6 di SOCKS dihitung
     * terpisah dari channel ditolak server.
     */
    private val _tcpIpv6RejectedCount = MutableStateFlow(0)
    val tcpIpv6RejectedCount: StateFlow<Int> =
        _tcpIpv6RejectedCount.asStateFlow()

    // 0.2.72: dua sumber satu angka jujur — penolakan
    // di SOCKS (toggle mati / jalur lama) + RST SYN
    // native di TUN. Keduanya tidak pernah menghitung
    // paket yang sama: SYN yang dijawab RST di TUN
    // tidak sampai ke SOCKS.
    private var tcpIpv6SocksRejected = 0
    private var tcpIpv6NativeRejected = 0

    @Synchronized
    private fun publishTcpIpv6Rejected() {
        _tcpIpv6RejectedCount.value =
            tcpIpv6SocksRejected + tcpIpv6NativeRejected
    }

    @Synchronized
    fun resetTcpIpv6RejectedCount() {
        tcpIpv6SocksRejected = 0
        tcpIpv6NativeRejected = 0
        publishTcpIpv6Rejected()
    }

    @Synchronized
    fun incrementTcpIpv6RejectedCount() {
        tcpIpv6SocksRejected += 1
        publishTcpIpv6Rejected()
    }

    @Synchronized
    fun setTcpIpv6NativeRejectedCount(value: Int) {
        tcpIpv6NativeRejected = value.coerceAtLeast(0)
        publishTcpIpv6Rejected()
    }

    /**
     * Channel direct-tcpip aktif + puncak sesi ini dan
     * yang gagal sesudah coba ulang habis (0.2.71),
     * untuk membedakan batas konkurensi server dari
     * penolakan sesaat. Tanpa host/IP tujuan.
     */
    private val _channelActiveCount = MutableStateFlow(0)
    val channelActiveCount: StateFlow<Int> =
        _channelActiveCount.asStateFlow()

    private val _channelPeakCount = MutableStateFlow(0)
    val channelPeakCount: StateFlow<Int> =
        _channelPeakCount.asStateFlow()

    private val _channelFailedAfterRetryCount =
        MutableStateFlow(0)
    val channelFailedAfterRetryCount: StateFlow<Int> =
        _channelFailedAfterRetryCount.asStateFlow()

    fun resetChannelDiagnostics() {
        _channelActiveCount.value = 0
        _channelPeakCount.value = 0
        _channelFailedAfterRetryCount.value = 0
    }

    fun setChannelActiveCount(value: Int) {
        val safe = value.coerceAtLeast(0)
        _channelActiveCount.value = safe
        if (safe > _channelPeakCount.value) {
            _channelPeakCount.value = safe
        }
    }

    fun incrementChannelFailedAfterRetryCount() {
        _channelFailedAfterRetryCount.value += 1
    }

    /**
     * Jembatan status UDPGW (0.2.71): SocksProxyServer
     * melaporkan UDPGW tersambung/gagal, service yang
     * memutuskan Tolak QUIC cepat AUTO menyala/mati.
     * Callback milik sesi CONNECT berjalan; service
     * memasang saat CONNECT dan melepas saat berhenti
     * supaya sesi lama tidak menyalakan flag sesi baru.
     */
    @Volatile
    var onUdpGwAvailability: ((Boolean) -> Unit)? = null

    fun notifyUdpGwAvailability(available: Boolean) {
        try {
            onUdpGwAvailability?.invoke(available)
        } catch (_: Exception) {
            // Keputusan QUIC gagal tidak boleh mematikan
            // relay UDP yang sedang melaporkan.
        }
    }

    private val _internetProof =
        MutableStateFlow(InternetProof.CHECKING)
    val internetProof: StateFlow<InternetProof> =
        _internetProof.asStateFlow()

    fun setInternetProof(value: InternetProof) {
        _internetProof.value = value
    }
}
