package com.luwaklieuk.tunnel.ui.tools

import android.app.Application
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.SessionSocks
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.net.ConnectivityTest
import com.luwaklieuk.tunnel.core.net.Ping
import com.luwaklieuk.tunnel.core.net.PublicIpInfo
import com.luwaklieuk.tunnel.core.tools.DnsClient
import com.luwaklieuk.tunnel.core.tools.DnsResult
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.core.tools.SplitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy

data class ToolsUiState(
    val splitMode: SplitMode = SplitMode.ALL,
    val hotspotEnabled: Boolean = false,
    val lastPingMs: Int? = null,
    val lastIp: String = "—",
    val lastDns: String = "—",
    val notice: String? = null,
    // 0.1.72: hasil SENDIRI tiap utilitas (halaman fokus
    // per alat) — hasil Ping tidak menimpa hasil Cek IP
    // dst, dan tiap alat punya indikator jalan sendiri.
    val pingResult: String? = null,
    val pingRunning: Boolean = false,
    val ipResult: String? = null,
    val ipRunning: Boolean = false,
    val dnsResult: String? = null,
    val dnsRunning: Boolean = false,
    val cacheResult: String? = null,
    val cacheRunning: Boolean = false,
    /** SSID + password asli hotspot lokal (null kalau hotspot mati). */
    val hotspotSsid: String? = null,
    val hotspotPassword: String? = null,
    /** Jumlah aplikasi yang dipilih untuk Per-app VPN. */
    val selectedAppCount: Int = 0
)

/** Alat Tools yang bisa dibuka langsung dari drawer Home. */
enum class ToolsAction { CHECK_IP, PING, HOTSPOT, TEST_DNS, CLEAR_CACHE, PER_APP_VPN }

/**
 * Tools — semua tombol melakukan pengukuran/aksi nyata di
 * background thread (Dispatchers.IO) dan melaporkan hasilnya
 * lewat ToolsUiState. Tidak ada lagi angka contoh.
 *
 * AndroidViewModel supaya punya Context (cacheDir,
 * PackageManager, WifiManager). viewModel() default di Activity
 * sudah mendukung AndroidViewModel tanpa factory khusus.
 *
 * Host server & server DNS diisi dari luar (MainActivity) lewat
 * setServerHost / setDnsServer; kalau null, dipakai default 1.1.1.1.
 */
class ToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    private var serverHost: String? = null
    private var dnsServer: String? = null

    /** Reservasi hotspot lokal aktif; ditutup saat toggle OFF / onCleared. */
    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null

    init {
        // Pulihkan status toggle Per-app VPN yang tersimpan;
        // tanpa ini toggle selalu OFF lagi setelah aplikasi ditutup.
        // Pertahanan 0.1.34: ViewModel ini dibuat saat
        // komposisi pertama MainActivity — kegagalan baca
        // prefs tidak boleh menjatuhkan startup.
        runCatching {
            val mode = PerAppVpnStore.readMode(getApplication())
            _uiState.update { it.copy(splitMode = mode) }
            refreshSelectedAppCount()
        }
    }

    /** Host server dari config aktif (diisi MainActivity). Null = pakai default. */
    fun setServerHost(host: String?) {
        serverHost = host?.takeIf { it.isNotBlank() }
    }

    /** Server DNS untuk Test DNS (diisi MainActivity). Null = pakai 1.1.1.1. */
    fun setDnsServer(host: String?) {
        dnsServer = host?.takeIf { it.isNotBlank() }
    }

    /** Baca ulang jumlah aplikasi terpilih dari SharedPreferences. */
    fun refreshSelectedAppCount() {
        val count = PerAppVpnStore.readSelectedPackages(getApplication()).size
        _uiState.update { it.copy(selectedAppCount = count) }
    }

    /** Simpan mode split tunneling; berlaku CONNECT berikutnya. */
    fun setSplitMode(mode: SplitMode) {
        PerAppVpnStore.saveMode(getApplication(), mode)
        _uiState.update {
            it.copy(
                splitMode = mode,
                notice = when (mode) {
                    SplitMode.ALL ->
                        "Per-app VPN: semua aplikasi lewat VPN " +
                            "(berlaku CONNECT berikutnya)"
                    SplitMode.ONLY_SELECTED ->
                        "Per-app VPN: hanya ${it.selectedAppCount} " +
                            "aplikasi terpilih lewat VPN " +
                            "(berlaku CONNECT berikutnya)"
                    SplitMode.EXCLUDE_SELECTED ->
                        "Per-app VPN: ${it.selectedAppCount} " +
                            "aplikasi dikecualikan dari VPN " +
                            "(berlaku CONNECT berikutnya)"
                }
            )
        }
    }

    /** Baca ulang mode tersimpan (sesudah picker Simpan). */
    fun refreshSplitMode() {
        val mode = PerAppVpnStore.readMode(getApplication())
        _uiState.update { it.copy(splitMode = mode) }
    }

    /** Dipanggil saat drawer Home membuka Tools dengan satu alat
     * yang dipilih (Pencari IP / Auto Ping / Share Net). */
    fun runAction(action: ToolsAction) {
        when (action) {
            ToolsAction.CHECK_IP -> checkIp()
            ToolsAction.PING -> runPing()
            ToolsAction.HOTSPOT -> startHotspot()
            ToolsAction.TEST_DNS -> testDns()
            ToolsAction.CLEAR_CACHE -> clearCache()
            // Dibuka langsung sebagai AppPicker di ToolsScreen.
            ToolsAction.PER_APP_VPN -> Unit
        }
    }

    // ---------------------------------------------------------------- Ping ---

    /** Ping BENARAN: jalankan binary `ping -c 3` dan parse rata-rata rtt. */
    fun runPing() {
        val host = serverHost ?: "1.1.1.1"
        _uiState.update {
            it.copy(pingRunning = true, pingResult = "Mengeping $host…")
        }
        viewModelScope.launch(Dispatchers.IO) {
            val (avgMs, error) = Ping.pingHost(host)
            if (avgMs != null) {
                _uiState.update {
                    it.copy(
                        lastPingMs = avgMs, pingRunning = false,
                        pingResult = "Ping $host: ${avgMs}ms",
                        notice = "Ping $host: ${avgMs}ms"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        lastPingMs = null, pingRunning = false,
                        pingResult = "Ping $host gagal: $error",
                        notice = "Ping gagal: $error"
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------- Check IP ---

    /**
     * Port SOCKS tunnel yang sedang terhubung, atau null
     * bila tidak terhubung / mode OpenVPN (tanpa SOCKS;
     * app sendiri masuk TUN OpenVPN jadi jalur langsung
     * memang lewat tunnel). Sejak 0.1.30 app sendiri
     * dikecualikan dari TUN mode SOCKS (anti-loop core),
     * jadi alat internal HARUS lewat SOCKS lokal supaya
     * hasil Cek IP/Test DNS benar-benar IP/DNS tunnel,
     * bukan jaringan asli yang menyamar.
     */
    private fun tunnelSocks(): SessionSocks? {
        if (TunnelLogBus.connectionState.value != ConnectionState.CONNECTED) {
            return null
        }
        if (TunnelLogBus.currentMode.value == TunnelMode.OPEN_VPN) {
            return null
        }
        // Port+auth SESI acak (0.1.100), diterbitkan service.
        // Port config tersimpan (1080) sudah tidak dipakai
        // engine sejak 0.1.83 — memakainya membuat Cek IP/
        // Tes DNS gagal atau menyamar.
        return TunnelLogBus.sessionSocks.value
    }

    /** CONNECTED mode SOCKS tapi sesi tidak diterbitkan:
     * hasil jujur gagal, JANGAN jatuh ke jaringan asli
     * berlabel tunnel. */
    private fun sessionMissing(): Boolean =
        TunnelLogBus.connectionState.value ==
            ConnectionState.CONNECTED &&
            TunnelLogBus.currentMode.value != TunnelMode.OPEN_VPN &&
            TunnelLogBus.sessionSocks.value == null

    /** IP publik BENARAN (0.1.68 jalur bersama
     * PublicIpInfo): HTTPS ipwho/ipinfo/ipapi/ipify,
     * IPv4+IPv6, lewat SOCKS tunnel bila terhubung. */
    fun checkIp() {
        _uiState.update {
            it.copy(ipRunning = true, ipResult = "Mengecek IP publik…")
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (sessionMissing()) {
                _uiState.update {
                    it.copy(
                        ipRunning = false,
                        ipResult = "Gagal cek IP: sesi SOCKS " +
                            "tunnel tidak tersedia",
                        notice = "Gagal cek IP: sesi SOCKS " +
                            "tunnel tidak tersedia"
                    )
                }
                return@launch
            }
            val socks = tunnelSocks()
            val socksPort = socks?.port
            val proxy = socksPort?.let {
                Proxy(
                    Proxy.Type.SOCKS,
                    InetSocketAddress("127.0.0.1", it)
                )
            }
            when (val result = PublicIpInfo.fetch(proxy)) {
                is PublicIpInfo.Result.Ok -> {
                    val via = if (socksPort != null) {
                        " (via tunnel)"
                    } else if (
                        TunnelLogBus.connectionState.value ==
                        ConnectionState.CONNECTED
                    ) {
                        " (via tunnel OpenVPN)"
                    } else {
                        " (langsung, VPN tidak terhubung)"
                    }
                    val provider =
                        result.info.provider.takeIf {
                            it.isNotEmpty()
                        }?.let { " · $it" } ?: ""
                    _uiState.update {
                        it.copy(
                            lastIp = result.info.ip,
                            ipRunning = false,
                            ipResult = "IP publik: " +
                                "${result.info.ip}$provider$via",
                            notice = "IP publik saat ini: " +
                                "${result.info.ip}$provider$via"
                        )
                    }
                }
                is PublicIpInfo.Result.Failed -> {
                    _uiState.update {
                        it.copy(
                            ipRunning = false,
                            ipResult = "Gagal cek IP: " +
                                result.reason,
                            notice = "Gagal cek IP: " +
                                result.reason
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------- Test DNS ---

    /** Test DNS BENARAN: query DNS nyata — lewat SOCKS
     * tunnel bila terhubung (jalur DNS sistem yang sama),
     * langsung via DnsClient bila tidak. */
    fun testDns() {
        val server = dnsServer ?: "1.1.1.1"
        _uiState.update {
            it.copy(
                dnsRunning = true,
                dnsResult = "Mengirim query DNS ke $server…"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (sessionMissing()) {
                _uiState.update {
                    it.copy(
                        dnsRunning = false,
                        dnsResult = "Tes DNS gagal: sesi SOCKS " +
                            "tunnel tidak tersedia",
                        notice = "Test DNS gagal: sesi SOCKS " +
                            "tunnel tidak tersedia"
                    )
                }
                return@launch
            }
            val socks = tunnelSocks()
            if (socks != null) {
                val (ok, detail) = try {
                    ConnectivityTest.dnsViaSocksUdp(
                        socks.port, server, socks.user, socks.pass
                    )
                } catch (e: Exception) {
                    false to "DNS gagal: ${e.message ?: e.javaClass.simpleName}"
                }
                val text = "$detail (via tunnel)"
                _uiState.update {
                    it.copy(
                        lastDns = text, dnsRunning = false,
                        dnsResult = if (ok) text
                        else "Tes DNS gagal: $detail (via tunnel)",
                        notice = if (ok) text else "Test DNS gagal: $detail"
                    )
                }
                return@launch
            }
            when (val result = DnsClient.queryDns(server)) {
                is DnsResult.Ok -> {
                    val text = "DNS $server OK • ${result.ms}ms"
                    _uiState.update {
                        it.copy(
                            lastDns = text, dnsRunning = false,
                            dnsResult = text, notice = text
                        )
                    }
                }
                is DnsResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            lastDns = "DNS $server — Gagal: ${result.reason}",
                            dnsRunning = false,
                            dnsResult = "Tes DNS gagal: DNS $server — ${result.reason}",
                            notice = "Test DNS gagal: ${result.reason}"
                        )
                    }
                }
            }
        }
    }

    // ----------------------------------------------------------- Clear Cache ---

    /** Hapus isi cacheDir aplikasi secara rekursif, laporkan byte yang dibebaskan. */
    fun clearCache() {
        _uiState.update {
            it.copy(cacheRunning = true, cacheResult = "Membersihkan cache…")
        }
        viewModelScope.launch(Dispatchers.IO) {
            val cacheDir = getApplication<Application>().cacheDir
            var freedBytes = 0L
            cacheDir.listFiles()?.forEach { freedBytes += deleteRecursively(it) }
            val notice = if (freedBytes <= 0) {
                "Cache sudah kosong"
            } else {
                "Cache dibersihkan • ${freedBytes / 1024} KB dibebaskan"
            }
            _uiState.update {
                it.copy(
                    cacheRunning = false,
                    cacheResult = notice,
                    notice = notice
                )
            }
        }
    }

    /** Hapus [file] rekursif (hanya dipanggil untuk isi cacheDir). @return byte terhapus. */
    private fun deleteRecursively(file: File): Long {
        var freed = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { freed += deleteRecursively(it) }
            file.delete() // direktori yang sudah kosong
        } else {
            val size = file.length()
            if (file.delete()) freed += size
        }
        return freed
    }

    // ------------------------------------------------- Hotspot lokal (Wi-Fi) ---

    /**
     * Hotspot LOKAL via WifiManager.startLocalOnlyHotspot (butuh Android 8+).
     * JUJUR: ini hotspot lokal-only — perangkat lain bisa terhubung ke
     * SSID ini, tapi TIDAK membagikan koneksi internet / VPN.
     * Izin runtime diminta dari ToolsScreen sebelum memanggil ini
     * (NEARBY_WIFI_DEVICES di Android 13+, ACCESS_FINE_LOCATION di
     * Android 12 ke bawah); kalau belum diberi, startLocalOnlyHotspot
     * melempar SecurityException dan kami laporkan dengan jelas.
     */
    fun startHotspot() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _uiState.update {
                it.copy(notice = "Hotspot lokal tidak didukung di Android 7 (butuh Android 8+)")
            }
            return
        }
        if (_uiState.value.hotspotEnabled) return // sudah jalan
        val app = getApplication<Application>()
        val wifiManager = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager == null) {
            _uiState.update { it.copy(notice = "Hotspot gagal: WifiManager tidak tersedia di perangkat ini") }
            return
        }
        val callback = object : WifiManager.LocalOnlyHotspotCallback() {
            override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                hotspotReservation = reservation
                val (ssid, password) = hotspotCredentials(reservation)
                _uiState.update {
                    it.copy(
                        hotspotEnabled = true,
                        hotspotSsid = ssid,
                        hotspotPassword = password,
                        notice = "Hotspot lokal aktif • SSID: ${ssid ?: "—"}"
                    )
                }
            }

            override fun onStopped() {
                hotspotReservation = null
                _uiState.update {
                    it.copy(
                        hotspotEnabled = false,
                        hotspotSsid = null,
                        hotspotPassword = null,
                        notice = "Hotspot lokal dimatikan"
                    )
                }
            }

            override fun onFailed(reason: Int) {
                hotspotReservation = null
                val detail = when (reason) {
                    WifiManager.LocalOnlyHotspotCallback.ERROR_GENERIC ->
                        "kesalahan umum"
                    WifiManager.LocalOnlyHotspotCallback.ERROR_INCOMPATIBLE_MODE ->
                        "mode Wi-Fi tidak kompatibel"
                    WifiManager.LocalOnlyHotspotCallback.ERROR_NO_CHANNEL ->
                        "tidak ada kanal tersedia"
                    WifiManager.LocalOnlyHotspotCallback.ERROR_TETHERING_DISALLOWED ->
                        "tethering tidak diizinkan di perangkat ini"
                    else -> "kode $reason"
                }
                _uiState.update {
                    it.copy(
                        hotspotEnabled = false,
                        hotspotSsid = null,
                        hotspotPassword = null,
                        notice = "Hotspot gagal: $detail"
                    )
                }
            }
        }
        try {
            // Overload publik SATU-SATUNYA di SDK (verifikasi javap android.jar 34):
            // startLocalOnlyHotspot(LocalOnlyHotspotCallback, Handler).
            // Overload (Executor, LocalOnlyHotspotCallback) tidak ada di API publik.
            // Handler main thread supaya callback (onStarted/dll) jalan di UI thread.
            @Suppress("DEPRECATION")
            wifiManager.startLocalOnlyHotspot(callback, Handler(Looper.getMainLooper()))
        } catch (e: SecurityException) {
            _uiState.update {
                it.copy(notice = "Izin dibutuhkan untuk hotspot lokal — izinkan lalu coba lagi")
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(notice = "Hotspot gagal: ${e.message ?: "kesalahan tidak diketahui"}")
            }
        }
    }

    /** Ambil SSID + password asli dari reservasi (API 30+ pakai SoftApConfiguration). */
    private fun hotspotCredentials(
        reservation: WifiManager.LocalOnlyHotspotReservation
    ): Pair<String?, String?> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val config = reservation.softApConfiguration
            config?.ssid to config?.passphrase
        } else {
            @Suppress("DEPRECATION")
            val config = reservation.wifiConfiguration
            config?.SSID?.trim('"') to config?.preSharedKey
        }
    }

    /** Matikan hotspot lokal: tutup reservasi, bersihkan SSID/password dari layar. */
    fun stopHotspot() {
        hotspotReservation?.close()
        hotspotReservation = null
        _uiState.update {
            it.copy(
                hotspotEnabled = false,
                hotspotSsid = null,
                hotspotPassword = null,
                notice = "Hotspot lokal dimatikan"
            )
        }
    }

    /** Dipanggil layar saat pengguna menolak izin runtime hotspot. */
    fun onHotspotPermissionDenied() {
        _uiState.update { it.copy(notice = "Izin dibutuhkan untuk hotspot lokal — izinkan lalu coba lagi") }
    }

    override fun onCleared() {
        hotspotReservation?.close()
        hotspotReservation = null
        super.onCleared()
    }

    fun clearNotice() { _uiState.update { it.copy(notice = null) } }
}
