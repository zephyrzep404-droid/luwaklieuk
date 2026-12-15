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
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.net.ConnectivityTest
import com.luwaklieuk.tunnel.core.net.Ping
import com.luwaklieuk.tunnel.core.tools.DnsClient
import com.luwaklieuk.tunnel.core.tools.DnsResult
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.net.ssl.HttpsURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

data class ToolsUiState(
    val perAppVpnEnabled: Boolean = false,
    val hotspotEnabled: Boolean = false,
    val lastPingMs: Int? = null,
    val lastIp: String = "—",
    val lastDns: String = "—",
    val notice: String? = null,
    /** SSID + password asli hotspot lokal (null kalau hotspot mati). */
    val hotspotSsid: String? = null,
    val hotspotPassword: String? = null,
    /** Jumlah aplikasi yang dipilih untuk Per-app VPN (0 = semua aplikasi). */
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
            val enabled = PerAppVpnStore.readEnabled(getApplication())
            if (enabled) {
                _uiState.update { it.copy(perAppVpnEnabled = true) }
            }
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

    fun togglePerAppVpn() {
        val on = !_uiState.value.perAppVpnEnabled
        // Simpan status toggle supaya MainActivity bisa membaca
        // saat CONNECT dan meneruskannya ke LuwakVpnService.
        PerAppVpnStore.saveEnabled(getApplication(), on)
        _uiState.update {
            it.copy(
                perAppVpnEnabled = on,
                notice = if (on) {
                    "Per-app VPN: ON — hanya ${it.selectedAppCount} aplikasi terpilih lewat VPN (0 = semua aplikasi)"
                } else {
                    "Per-app VPN: OFF — daftar aplikasi dipilih diabaikan, semua aplikasi lewat VPN"
                }
            )
        }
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
        viewModelScope.launch(Dispatchers.IO) {
            val (avgMs, error) = Ping.pingHost(host)
            if (avgMs != null) {
                _uiState.update { it.copy(lastPingMs = avgMs, notice = "Ping $host: ${avgMs}ms") }
            } else {
                _uiState.update { it.copy(lastPingMs = null, notice = "Ping gagal: $error") }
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
    private fun tunnelSocksPort(): Int? {
        if (TunnelLogBus.connectionState.value != ConnectionState.CONNECTED) {
            return null
        }
        if (TunnelLogBus.currentMode.value == TunnelMode.OPEN_VPN) {
            return null
        }
        val activeId = ServerListStore.loadActiveId() ?: return null
        return ServerListStore.load()
            .firstOrNull { it.id == activeId }
            ?.config?.socksPort
    }

    /** IP publik BENARAN: GET https://api.ipify.org (lewat
     * SOCKS tunnel bila terhubung), baca body sebagai teks IP. */
    fun checkIp() {
        viewModelScope.launch(Dispatchers.IO) {
            val socksPort = tunnelSocksPort()
            val (ip, error) = fetchPublicIp(socksPort)
            if (ip != null) {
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
                _uiState.update {
                    it.copy(lastIp = ip, notice = "IP publik saat ini: $ip$via")
                }
            } else {
                _uiState.update { it.copy(notice = "Gagal cek IP: $error") }
            }
        }
    }

    private fun fetchPublicIp(socksPort: Int?): Pair<String?, String?> {
        var connection: HttpsURLConnection? = null
        return try {
            connection = if (socksPort != null) {
                val proxy = Proxy(
                    Proxy.Type.SOCKS,
                    InetSocketAddress("127.0.0.1", socksPort)
                )
                URL("https://api.ipify.org").openConnection(proxy)
                    as HttpsURLConnection
            } else {
                URL("https://api.ipify.org").openConnection()
                    as HttpsURLConnection
            }
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) {
                return null to "server menjawab HTTP ${connection.responseCode}"
            }
            val ip = connection.inputStream.bufferedReader().use { it.readText() }.trim()
            if (ip.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) {
                ip to null
            } else {
                null to "respons server tidak valid"
            }
        } catch (e: IOException) {
            null to (e.message ?: "tidak ada koneksi internet")
        } finally {
            connection?.disconnect()
        }
    }

    // -------------------------------------------------------------- Test DNS ---

    /** Test DNS BENARAN: query DNS nyata — lewat SOCKS
     * tunnel bila terhubung (jalur DNS sistem yang sama),
     * langsung via DnsClient bila tidak. */
    fun testDns() {
        val server = dnsServer ?: "1.1.1.1"
        viewModelScope.launch(Dispatchers.IO) {
            val socksPort = tunnelSocksPort()
            if (socksPort != null) {
                val (ok, detail) = try {
                    ConnectivityTest.dnsViaSocksUdp(socksPort, server)
                } catch (e: Exception) {
                    false to "DNS gagal: ${e.message ?: e.javaClass.simpleName}"
                }
                val text = "$detail (via tunnel)"
                _uiState.update {
                    it.copy(
                        lastDns = text,
                        notice = if (ok) text else "Test DNS gagal: $detail"
                    )
                }
                return@launch
            }
            when (val result = DnsClient.queryDns(server)) {
                is DnsResult.Ok -> {
                    val text = "DNS $server OK • ${result.ms}ms"
                    _uiState.update { it.copy(lastDns = text, notice = text) }
                }
                is DnsResult.Failed -> {
                    _uiState.update {
                        it.copy(lastDns = "DNS $server — Gagal: ${result.reason}", notice = "Test DNS gagal: ${result.reason}")
                    }
                }
            }
        }
    }

    // ----------------------------------------------------------- Clear Cache ---

    /** Hapus isi cacheDir aplikasi secara rekursif, laporkan byte yang dibebaskan. */
    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val cacheDir = getApplication<Application>().cacheDir
            var freedBytes = 0L
            cacheDir.listFiles()?.forEach { freedBytes += deleteRecursively(it) }
            val notice = if (freedBytes <= 0) {
                "Cache sudah kosong"
            } else {
                "Cache dibersihkan • ${freedBytes / 1024} KB dibebaskan"
            }
            _uiState.update { it.copy(notice = notice) }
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
     * Izin lokasi runtime (ACCESS_FINE_LOCATION) diminta dari ToolsScreen
     * sebelum memanggil ini; kalau belum diberi, startLocalOnlyHotspot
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
                it.copy(notice = "Izin lokasi dibutuhkan untuk hotspot lokal")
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

    /** Dipanggil layar saat pengguna menolak izin lokasi runtime. */
    fun onHotspotPermissionDenied() {
        _uiState.update { it.copy(notice = "Izin lokasi dibutuhkan untuk hotspot lokal") }
    }

    override fun onCleared() {
        hotspotReservation?.close()
        hotspotReservation = null
        super.onCleared()
    }

    fun clearNotice() { _uiState.update { it.copy(notice = null) } }
}
