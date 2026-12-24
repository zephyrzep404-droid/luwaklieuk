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
import com.luwaklieuk.tunnel.core.net.DohTest
import com.luwaklieuk.tunnel.core.net.HttpsTunnelTest
import com.luwaklieuk.tunnel.core.net.Ping
import com.luwaklieuk.tunnel.core.net.PublicIpInfo
import com.luwaklieuk.tunnel.core.tools.DnsClient
import com.luwaklieuk.tunnel.core.tools.DnsResult
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.core.tools.SplitMode
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.tools.LoadBalanceSettings
import com.luwaklieuk.tunnel.core.tools.LoadBalanceStore
import com.luwaklieuk.tunnel.core.tools.LoadBalanceStrategy
import com.luwaklieuk.tunnel.core.tools.ShareTunnelServer
import com.luwaklieuk.tunnel.core.tools.IpRenewEngine
import com.luwaklieuk.tunnel.core.tools.IpRenewSettings
import com.luwaklieuk.tunnel.core.tools.IpRenewStore
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.net.NetworkInterface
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
    /** Hotspot sedang diminta menyala, callback sistem
     * belum datang (batch 5 kelompok C: cegah dobel
     * start + OFF saat mulai kalah callback). */
    val hotspotStarting: Boolean = false,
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
    // 0.2.68: Tes DNS Aman (DoH) Google + Cloudflare
    // via SOCKS sesi tunnel.
    val dohResult: String? = null,
    val dohRunning: Boolean = false,
    val lastDoh: String = "—",
    // 0.2.70: Tes HTTPS via tunnel TCP 443 per host.
    val httpsResult: String? = null,
    val httpsRunning: Boolean = false,
    val lastHttps: String = "—",
    val cacheResult: String? = null,
    val cacheRunning: Boolean = false,
    /** SSID + password asli hotspot lokal (null kalau hotspot mati). */
    val hotspotSsid: String? = null,
    val hotspotPassword: String? = null,
    /** Jumlah aplikasi yang dipilih untuk Per-app VPN. */
    val selectedAppCount: Int = 0,
    // 0.2.28 poin 8: Load Balance / Bagikan Tunnel / Diagnostik.
    val loadBalance: LoadBalanceSettings = LoadBalanceSettings(),
    /** Nama profil terpilih untuk label (id -> nama konfig). */
    val profileNames: Map<String, String> = emptyMap(),
    val shareEnabled: Boolean = false,
    val shareAddress: String? = null,
    val sharePort: Int = 0,
    val shareCode: String? = null,
    val diagnosticsRunning: Boolean = false,
    val diagnosticsLines: List<String> = emptyList(),
    /** Waktu cek Diagnostik terakhir selesai; null =
     * belum pernah dicek (hasil lama tidak menyamar
     * sebagai keadaan sekarang). */
    val diagnosticsCheckedAtMs: Long? = null,
    /** Peringatan daftar server gagal dibaca/dekripsi
     * (ServerListStore.loadWarning), null bila normal. */
    val serverListWarning: String? = null,
    // 0.2.29 poin 7: Ganti IP Terjadwal.
    val ipRenew: IpRenewSettings = IpRenewSettings(),
    val ipRenewAssistant: String = "",
    val ipRenewCellularIp: String? = null,
    val ipRenewStatus: String = "",
    val ipRenewRunning: Boolean = false,
    val ipRenewProgress: String? = null,
    val ipRenewCanCancel: Boolean = false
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
    private var shareServer: ShareTunnelServer? = null

    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null

    /**
     * Generasi permintaan hotspot: naik tiap start/stop.
     * Callback sistem yang datang terlambat untuk
     * generasi lama (user sudah OFF / start ulang)
     * diabaikan — reservasi basi langsung ditutup,
     * tidak menimpa keadaan sekarang (race hotspot).
     */
    private var hotspotGeneration: Int = 0

    /**
     * Generasi ping host: naik bila host aktif berubah.
     * Hasil ping host lama yang selesai sesudah host
     * berganti dibuang, tidak ditampilkan sebagai hasil
     * host sekarang.
     */
    private var pingGeneration: Int = 0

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
            refreshLoadBalance()
            refreshIpRenew()
        }
        // Bagikan Tunnel mati sendiri bila tunnel putus:
        // proxy tanpa tunnel tidak boleh diam-diam
        // meneruskan lewat jaringan asli.
        viewModelScope.launch {
            TunnelLogBus.connectionState.collect { state ->
                if (state != ConnectionState.CONNECTED &&
                    shareServer != null
                ) {
                    stopShareTunnel(
                        "Bagikan Tunnel dimatikan: tunnel " +
                            "tidak lagi CONNECTED"
                    )
                }
            }
        }
    }

    /** Host server dari config aktif (diisi MainActivity). Null = pakai default. */
    fun setServerHost(host: String?) {
        val next = host?.takeIf { it.isNotBlank() }
        if (next == serverHost) return
        serverHost = next
        // Host berganti: hasil ping host lama tidak lagi
        // mewakili host sekarang — bersihkan, dan ping
        // yang sedang jalan hasilnya dibuang saat selesai
        // (generasi naik).
        pingGeneration++
        _uiState.update {
            it.copy(lastPingMs = null, pingResult = null)
        }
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
        if (_uiState.value.pingRunning) return
        val host = serverHost ?: "1.1.1.1"
        val generation = pingGeneration
        _uiState.update {
            it.copy(pingRunning = true, pingResult = "Mengeping $host…")
        }
        viewModelScope.launch(Dispatchers.IO) {
            val (avgMs, error) = Ping.pingHost(host)
            if (generation != pingGeneration) {
                // Host aktif berganti selama ping jalan:
                // hasil ini milik host lama, jangan
                // ditampilkan sebagai hasil host sekarang.
                _uiState.update {
                    it.copy(
                        pingRunning = false,
                        pingResult = "Host aktif berganti " +
                            "selama ping — hasil host " +
                            "lama dibuang, jalankan lagi.",
                        notice = "Ping dibuang: host aktif " +
                            "berganti, jalankan lagi."
                    )
                }
                return@launch
            }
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
        if (_uiState.value.ipRunning) return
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
        if (_uiState.value.dnsRunning) return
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
                        notice = "Tes DNS gagal: sesi SOCKS " +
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
                        notice = if (ok) text else "Tes DNS gagal: $detail"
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
                            notice = "Tes DNS gagal: ${result.reason}"
                        )
                    }
                }
            }
        }
    }

    // ------------------------------------------------- Tes DNS Aman (DoH) ---

    /**
     * Tes DNS Aman nyata (0.2.68): TLS ke DoH Google +
     * Cloudflare lewat SOCKS sesi tunnel, jalur yang sama
     * dengan Chrome DNS aman. Tidak CONNECTED / sesi
     * tidak tersedia = dinyatakan belum tersedia, TIDAK
     * dites lewat jaringan asli berlabel tunnel.
     */
    fun testDoh() {
        if (_uiState.value.dohRunning) return
        _uiState.update {
            it.copy(
                dohRunning = true,
                dohResult = "Menguji DNS aman via tunnel…"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val socks = tunnelSocks()
            if (socks == null) {
                val text = "Tes DNS Aman belum tersedia: " +
                    "tunnel tidak terhubung"
                _uiState.update {
                    it.copy(
                        dohRunning = false,
                        dohResult = text,
                        lastDoh = "belum tersedia",
                        notice = text
                    )
                }
                return@launch
            }
            val proxy = Proxy(
                Proxy.Type.SOCKS,
                InetSocketAddress("127.0.0.1", socks.port)
            )
            val results = DohTest.run(proxy)
            val summary = DohTest.summary(results)
            val allOk = results.all { it.ok }
            val text = "DNS Aman via tunnel: $summary"
            _uiState.update {
                it.copy(
                    dohRunning = false,
                    dohResult = text,
                    lastDoh = if (allOk) {
                        "OK"
                    } else {
                        "Gagal"
                    },
                    notice = text
                )
            }
        }
    }

    // ------------------------------------------------- Tes HTTPS via tunnel ---

    /**
     * Tes HTTPS nyata (0.2.70): TCP 443 + handshake TLS
     * ke beberapa host umum lewat SOCKS sesi tunnel,
     * tanpa membuka isi TLS. Tidak CONNECTED / sesi
     * tidak tersedia = belum tersedia, TIDAK dites
     * lewat jaringan fisik berlabel tunnel.
     */
    fun testHttps() {
        if (_uiState.value.httpsRunning) return
        _uiState.update {
            it.copy(
                httpsRunning = true,
                httpsResult = "Menguji HTTPS via tunnel…"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val socks = tunnelSocks()
            if (socks == null) {
                val text = "Tes HTTPS belum tersedia: " +
                    "tunnel tidak terhubung"
                _uiState.update {
                    it.copy(
                        httpsRunning = false,
                        httpsResult = text,
                        lastHttps = "belum tersedia",
                        notice = text
                    )
                }
                return@launch
            }
            val proxy = Proxy(
                Proxy.Type.SOCKS,
                InetSocketAddress("127.0.0.1", socks.port)
            )
            val results = HttpsTunnelTest.run(proxy)
            val summary = HttpsTunnelTest.summary(results)
            val allOk = results.all { it.ok }
            val text = "HTTPS via tunnel: $summary"
            _uiState.update {
                it.copy(
                    httpsRunning = false,
                    httpsResult = text,
                    lastHttps = if (allOk) {
                        "OK"
                    } else {
                        "Gagal"
                    },
                    notice = text
                )
            }
        }
    }

    // ----------------------------------------------------------- Clear Cache ---

    /** Hapus isi cacheDir aplikasi secara rekursif, laporkan byte yang dibebaskan. */
    fun clearCache() {
        if (_uiState.value.cacheRunning) return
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
        // Race hotspot (batch 5 kelompok C): dobel ketuk /
        // izin + initialAction bersamaan tidak boleh
        // start dua kali — reservasi pertama akan bocor
        // tertimpa callback kedua.
        if (_uiState.value.hotspotEnabled ||
            _uiState.value.hotspotStarting
        ) {
            return
        }
        val app = getApplication<Application>()
        val wifiManager = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager == null) {
            _uiState.update { it.copy(notice = "Hotspot gagal: WifiManager tidak tersedia di perangkat ini") }
            return
        }
        val generation = ++hotspotGeneration
        _uiState.update {
            it.copy(
                hotspotStarting = true,
                notice = "Hotspot lokal sedang dinyalakan…"
            )
        }
        val callback = object : WifiManager.LocalOnlyHotspotCallback() {
            override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                if (generation != hotspotGeneration) {
                    // User sudah OFF / start ulang sebelum
                    // sistem menjawab: tutup reservasi basi
                    // ini, jangan hidupkan UI lagi.
                    runCatching { reservation.close() }
                    return
                }
                hotspotReservation = reservation
                val (ssid, password) = hotspotCredentials(reservation)
                _uiState.update {
                    it.copy(
                        hotspotEnabled = true,
                        hotspotStarting = false,
                        hotspotSsid = ssid,
                        hotspotPassword = password,
                        notice = "Hotspot lokal aktif • SSID: ${ssid ?: "—"}"
                    )
                }
            }

            override fun onStopped() {
                if (generation != hotspotGeneration) return
                hotspotReservation = null
                _uiState.update {
                    it.copy(
                        hotspotEnabled = false,
                        hotspotStarting = false,
                        hotspotSsid = null,
                        hotspotPassword = null,
                        notice = "Hotspot lokal dimatikan"
                    )
                }
            }

            override fun onFailed(reason: Int) {
                if (generation != hotspotGeneration) return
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
                        hotspotStarting = false,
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
            // Batalkan generasi ini: callback terlambat
            // (kalau ada) tidak boleh menghidupkan UI.
            hotspotGeneration++
            _uiState.update {
                it.copy(
                    hotspotStarting = false,
                    notice = "Izin dibutuhkan untuk hotspot lokal — izinkan lalu coba lagi"
                )
            }
        } catch (e: Exception) {
            hotspotGeneration++
            _uiState.update {
                it.copy(
                    hotspotStarting = false,
                    notice = "Hotspot gagal: ${e.message ?: "kesalahan tidak diketahui"}"
                )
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
        val wasStarting = _uiState.value.hotspotStarting
        // Naikkan generasi DULU: callback onStarted yang
        // datang sesudah OFF ini dianggap basi dan
        // reservasinya langsung ditutup di callback.
        hotspotGeneration++
        runCatching { hotspotReservation?.close() }
        hotspotReservation = null
        _uiState.update {
            it.copy(
                hotspotEnabled = false,
                hotspotStarting = false,
                hotspotSsid = null,
                hotspotPassword = null,
                notice = if (wasStarting) {
                    "Hotspot lokal dibatalkan — bila sistem " +
                        "telanjur menyalakannya, langsung " +
                        "dimatikan."
                } else {
                    "Hotspot lokal dimatikan"
                }
            )
        }
    }


    // ------------------------------------- Load Balance (0.2.28) ---

    fun refreshLoadBalance() {
        val settings = LoadBalanceStore.read(getApplication())
        val names = runCatching {
            ServerListStore.load().associate {
                it.id to it.config.name
            }
        }.getOrDefault(emptyMap())
        _uiState.update {
            it.copy(
                loadBalance = settings,
                profileNames = names,
                serverListWarning =
                    ServerListStore.loadWarning
            )
        }
    }

    fun setLoadBalanceEnabled(enabled: Boolean) {
        val next = _uiState.value.loadBalance.copy(
            enabled = enabled
        )
        LoadBalanceStore.save(getApplication(), next)
        _uiState.update {
            it.copy(
                loadBalance = next,
                notice = if (enabled && !next.ready) {
                    "Load Balance ON — pilih Profil A dan B " +
                        "yang berbeda dulu"
                } else if (enabled) {
                    when (next.strategy) {
                        LoadBalanceStrategy.FAILOVER ->
                            "Load Balance ON — Profil A " +
                                "dulu, gagal dicoba Profil " +
                                "B sekali"
                        LoadBalanceStrategy.FASTEST ->
                            "Load Balance ON — ping " +
                                "terakhir lebih kecil " +
                                "dicoba dulu, gagal dicoba " +
                                "profil lain sekali"
                        LoadBalanceStrategy.ALTERNATE ->
                            "Load Balance ON — giliran " +
                                "A/B tiap CONNECT, gagal " +
                                "dicoba profil lain sekali"
                    }
                } else {
                    "Load Balance OFF"
                }
            )
        }
    }

    fun setLoadBalanceProfile(isA: Boolean, id: String) {
        val current = _uiState.value.loadBalance
        val otherId = if (isA) {
            current.profileBId
        } else {
            current.profileAId
        }
        if (id == otherId) {
            _uiState.update {
                it.copy(
                    notice = "Profil yang sama tidak bisa " +
                        "jadi A dan B — konfig itu sudah " +
                        if (isA) "Profil B" else "Profil A"
                )
            }
            return
        }
        val next = if (isA) {
            current.copy(profileAId = id)
        } else {
            current.copy(profileBId = id)
        }
        LoadBalanceStore.save(getApplication(), next)
        refreshLoadBalance()
    }

    fun setLoadBalanceStrategy(
        strategy: LoadBalanceStrategy
    ) {
        val next = _uiState.value.loadBalance.copy(
            strategy = strategy
        )
        LoadBalanceStore.save(getApplication(), next)
        _uiState.update {
            it.copy(
                loadBalance = next,
                notice = "Strategi Load Balance: " +
                    strategy.label
            )
        }
    }

    // ------------------------------------ Bagikan Tunnel (0.2.28) ---

    fun toggleShareTunnel() {
        if (shareServer != null) {
            stopShareTunnel("Bagikan Tunnel dimatikan")
            return
        }
        val socks = tunnelSocks()
        if (socks == null) {
            _uiState.update {
                it.copy(
                    notice = "Bagikan Tunnel butuh tunnel " +
                        "CONNECTED dulu (mode OpenVPN tidak " +
                        "punya SOCKS sesi)"
                )
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val server = ShareTunnelServer(
                sessionPort = socks.port,
                sessionUser = socks.user,
                sessionPass = socks.pass
            )
            try {
                server.start()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        notice = "Bagikan Tunnel gagal: " +
                            (e.message
                                ?: e.javaClass.simpleName)
                    )
                }
                return@launch
            }
            shareServer = server
            val address = localLanAddress()
            _uiState.update {
                it.copy(
                    shareEnabled = true,
                    shareAddress = address,
                    sharePort = server.boundPort,
                    shareCode = server.accessCode,
                    notice = "Bagikan Tunnel aktif: " +
                        "${address ?: "IP lokal tidak " +
                        "terbaca"}:${server.boundPort} — " +
                        "kode akses tampil di bawah"
                )
            }
        }
    }

    private fun stopShareTunnel(notice: String) {
        runCatching { shareServer?.stop() }
        shareServer = null
        _uiState.update {
            it.copy(
                shareEnabled = false,
                shareAddress = null,
                sharePort = 0,
                shareCode = null,
                notice = notice
            )
        }
    }

    /** IP IPv4 antarmuka lokal pertama (Wi-Fi/hotspot),
     * bukan loopback dan bukan TUN VPN (10.x tunnel
     * disaring lewat nama antarmuka tun/ppp). */
    private fun localLanAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .filterNot {
                it.name.startsWith("tun") ||
                    it.name.startsWith("ppp")
            }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull {
                it is java.net.Inet4Address &&
                    !it.isLoopbackAddress
            }?.hostAddress
    }.getOrNull()

    // --------------------------------------- Diagnostik (0.2.28) ---

    /** Diagnostik satu layar: semua baris hasil cek nyata. */
    // ---------------- Ganti IP Terjadwal (0.2.29) ----------------

    fun refreshIpRenew() {
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                ipRenew = IpRenewStore.read(app),
                ipRenewAssistant =
                    IpRenewEngine.assistantStatus(app),
                ipRenewCellularIp =
                    IpRenewEngine.cellularIp(app),
                ipRenewStatus =
                    IpRenewEngine.statusLine(app)
            )
        }
    }

    /** Dropdown terjadwal: 0 = Mati, selain itu menit. */
    fun setIpRenewSchedule(minutes: Int) {
        val app = getApplication<Application>()
        val s = IpRenewStore.read(app)
            .copy(scheduleMinutes = minutes)
        IpRenewStore.save(app, s)
        val scheduled = IpRenewEngine.schedule(app)
        _uiState.update {
            it.copy(
                ipRenew = scheduled,
                ipRenewAssistant =
                    IpRenewEngine.assistantStatus(app),
                ipRenewCellularIp =
                    IpRenewEngine.cellularIp(app),
                ipRenewStatus =
                    IpRenewEngine.statusLine(app),
                notice = if (scheduled.scheduled) {
                    "Ganti IP terjadwal: percobaan tiap " +
                        "${scheduled.scheduleMinutes} menit " +
                        "(jadwal boleh bergeser demi baterai)."
                } else {
                    "Ganti IP terjadwal: Mati."
                }
            )
        }
    }

    /** Toggle otomatis per kelompok mode saat macet. */
    fun setIpRenewAuto(
        group: com.luwaklieuk.tunnel.core.tools.IpRenewGroup,
        enabled: Boolean
    ) {
        val app = getApplication<Application>()
        val current = IpRenewStore.read(app)
        val s = when (group) {
            com.luwaklieuk.tunnel.core.tools
                .IpRenewGroup.SLOW_DNS ->
                current.copy(autoSlowDns = enabled)
            com.luwaklieuk.tunnel.core.tools
                .IpRenewGroup.SSH ->
                current.copy(autoSsh = enabled)
            com.luwaklieuk.tunnel.core.tools
                .IpRenewGroup.XRAY ->
                current.copy(autoXray = enabled)
            com.luwaklieuk.tunnel.core.tools
                .IpRenewGroup.NONE -> current
        }
        IpRenewStore.save(app, s)
        _uiState.update { it.copy(ipRenew = s) }
    }

    @Volatile
    private var ipRenewCancelRequested = false

    /** Batal hanya sebelum Mode Pesawat menyala. */
    fun cancelIpRenew() {
        if (_uiState.value.ipRenewCanCancel) {
            ipRenewCancelRequested = true
        }
    }

    fun renewIpNow() {
        if (_uiState.value.ipRenewRunning) return
        ipRenewCancelRequested = false
        _uiState.update {
            it.copy(
                ipRenewRunning = true,
                ipRenewProgress = null,
                ipRenewCanCancel = true
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val result = IpRenewEngine.attempt(
                app,
                onProgress = { text, canCancel ->
                    _uiState.update {
                        it.copy(
                            ipRenewProgress = text,
                            ipRenewCanCancel = canCancel
                        )
                    }
                },
                isCancelled = { ipRenewCancelRequested }
            )
            val s = IpRenewStore.read(app)
                .copy(lastResult = result)
            IpRenewStore.save(app, s)
            _uiState.update {
                it.copy(
                    ipRenewRunning = false,
                    ipRenewProgress = null,
                    ipRenewCanCancel = false,
                    ipRenew = s,
                    ipRenewAssistant =
                        IpRenewEngine.assistantStatus(app),
                    ipRenewCellularIp =
                        IpRenewEngine.cellularIp(app),
                    ipRenewStatus =
                        IpRenewEngine.statusLine(app),
                    notice = result
                )
            }
        }
    }

    fun runDiagnostics() {
        if (_uiState.value.diagnosticsRunning) return
        _uiState.update {
            it.copy(
                diagnosticsRunning = true,
                diagnosticsLines = listOf("Menjalankan cek…")
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val lines = mutableListOf<String>()
            // Jaringan aktif + transport.
            val cm = app.getSystemService(
                Context.CONNECTIVITY_SERVICE
            ) as? ConnectivityManager
            val caps = cm?.activeNetwork?.let {
                cm.getNetworkCapabilities(it)
            }
            val transport = when {
                caps == null -> "tidak ada jaringan aktif"
                caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_VPN
                ) -> "VPN (tunnel Luwaklieuk)"
                caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                ) -> "Wi-Fi"
                caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_CELLULAR
                ) -> "Data seluler"
                caps.hasTransport(
                    NetworkCapabilities.TRANSPORT_ETHERNET
                ) -> "Ethernet"
                else -> "lainnya"
            }
            lines += "Jaringan aktif: $transport"
            lines += "Status tunnel: " +
                TunnelLogBus.connectionState.value.name
            lines += "Mode tunnel: " +
                (TunnelLogBus.currentMode.value?.label
                    ?: "—")
            // Counter trafik sesi (pilihan conk): angka
            // yang sama dengan kartu Trafik Beranda,
            // dari counter native sesi ini. Tidak
            // terhubung / statistik tidak tersedia =
            // dinyatakan apa adanya, bukan angka contoh.
            val stats = TunnelLogBus.stats.value
            if (stats == null) {
                lines += "Counter trafik sesi: belum " +
                    "tersedia (tunnel tidak terhubung)"
            } else {
                lines += "Counter upload sesi: " +
                    "${formatDiagBytes(stats.totalUploadBytes)}" +
                    " • ${formatDiagBytes(stats.uploadBytesPerSec)}/s"
                lines += "Counter download sesi: " +
                    "${formatDiagBytes(stats.totalDownloadBytes)}" +
                    " • ${formatDiagBytes(stats.downloadBytesPerSec)}/s"
            }
            // IP publik nyata (lewat tunnel bila CONNECTED).
            if (sessionMissing()) {
                lines += "IP publik: gagal — sesi SOCKS " +
                    "tunnel tidak tersedia"
            } else {
                val socks = tunnelSocks()
                val proxy = socks?.let {
                    Proxy(
                        Proxy.Type.SOCKS,
                        InetSocketAddress("127.0.0.1", it.port)
                    )
                }
                when (val result = PublicIpInfo.fetch(proxy)) {
                    is PublicIpInfo.Result.Ok -> lines +=
                        "IP publik: ${result.info.ip}" +
                            if (result.info.provider
                                    .isNotEmpty()
                            ) {
                                " · ${result.info.provider}"
                            } else {
                                ""
                            } +
                            if (socks != null) {
                                " (via tunnel)"
                            } else {
                                " (langsung)"
                            }
                    is PublicIpInfo.Result.Failed -> lines +=
                        "IP publik: gagal — ${result.reason}"
                }
            }
            // DNS nyata.
            val dnsServerValue = dnsServer ?: "1.1.1.1"
            val socksForDns = tunnelSocks()
            if (socksForDns != null) {
                val (ok, detail) = runCatching {
                    ConnectivityTest.dnsViaSocksUdp(
                        socksForDns.port, dnsServerValue,
                        socksForDns.user, socksForDns.pass
                    )
                }.getOrDefault(false to "DNS gagal")
                lines += "DNS $dnsServerValue: " +
                    if (ok) "$detail (via tunnel)"
                    else "gagal — $detail"
            } else {
                when (val result =
                    DnsClient.queryDns(dnsServerValue)) {
                    is DnsResult.Ok -> lines +=
                        "DNS $dnsServerValue: OK • " +
                            "${result.ms}ms"
                    is DnsResult.Failed -> lines +=
                        "DNS $dnsServerValue: gagal — " +
                            result.reason
                }
            }
            // DNS Aman (DoH) nyata via tunnel (0.2.68) +
            // hitungan channel ditolak sesi ini, tanpa
            // host/IP tujuan.
            val socksForDoh = tunnelSocks()
            if (socksForDoh != null) {
                val dohProxy = Proxy(
                    Proxy.Type.SOCKS,
                    InetSocketAddress(
                        "127.0.0.1", socksForDoh.port
                    )
                )
                lines += "DNS Aman (DoH) via tunnel: " +
                    DohTest.summary(DohTest.run(dohProxy))
            } else {
                lines += "DNS Aman (DoH): belum tersedia " +
                    "(tunnel tidak terhubung)"
            }
            lines += "Channel ditolak sesi ini: " +
                "${TunnelLogBus.channelRejectedCount.value}× " +
                "(sejak CONNECTED)"
            // 0.2.70: QUIC dibuang + HTTPS per host.
            lines += "UDP 443/QUIC dibuang sesi ini: " +
                "${TunnelLogBus.quicDroppedCount.value}× " +
                "(jalur SSH, sejak CONNECTED)"
            // 0.2.71: QUIC ditolak cepat + IPv6 + channel.
            lines += "UDP 443/QUIC ditolak cepat sesi ini: " +
                "${TunnelLogBus.quicRejectedCount.value}× " +
                "(sejak CONNECTED)"
            lines += "TCP IPv6 ditolak cepat sesi ini: " +
                "${TunnelLogBus.tcpIpv6RejectedCount.value}× " +
                "(jalur SSH memakai IPv4)"
            lines += "Channel aktif/puncak sesi ini: " +
                "${TunnelLogBus.channelActiveCount.value}/" +
                "${TunnelLogBus.channelPeakCount.value} • " +
                "gagal sesudah coba ulang: " +
                "${TunnelLogBus.channelFailedAfterRetryCount.value}×"
            val socksForHttps = tunnelSocks()
            if (socksForHttps != null) {
                val httpsProxy = Proxy(
                    Proxy.Type.SOCKS,
                    InetSocketAddress(
                        "127.0.0.1", socksForHttps.port
                    )
                )
                lines += "HTTPS via tunnel: " +
                    HttpsTunnelTest.summary(
                        HttpsTunnelTest.run(httpsProxy)
                    )
            } else {
                lines += "HTTPS via tunnel: belum " +
                    "tersedia (tunnel tidak terhubung)"
            }
            // Ping nyata.
            val (pingMs, pingError) = Ping.pingHost("1.1.1.1")
            lines += if (pingMs != null) {
                "Ping 1.1.1.1: ${pingMs}ms"
            } else {
                "Ping 1.1.1.1: gagal — $pingError"
            }
            // Izin notifikasi nyata.
            val notifOk = if (
                Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.TIRAMISU
            ) {
                ContextCompat.checkSelfPermission(
                    app,
                    android.Manifest.permission
                        .POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                (app.getSystemService(
                    Context.NOTIFICATION_SERVICE
                ) as? NotificationManager)
                    ?.areNotificationsEnabled() ?: false
            }
            lines += "Izin notifikasi: " +
                if (notifOk) "diberikan" else "belum diberikan"
            // Optimasi baterai nyata.
            val power = app.getSystemService(
                Context.POWER_SERVICE
            ) as? PowerManager
            val batteryExempt = power
                ?.isIgnoringBatteryOptimizations(
                    app.packageName
                ) ?: false
            lines += "Optimasi baterai: " +
                if (batteryExempt) {
                    "dikecualikan (tunnel aman dari " +
                        "pembunuhan baterai)"
                } else {
                    "aktif — HP bisa membunuh tunnel " +
                        "di latar"
                }
            // Versi aplikasi nyata.
            val version = runCatching {
                app.packageManager.getPackageInfo(
                    app.packageName, 0
                ).versionName
            }.getOrNull() ?: "?"
            lines += "Versi Luwaklieuk: $version"
            lines += "Android: ${Build.VERSION.RELEASE} " +
                "(API ${Build.VERSION.SDK_INT})"
            // Daftar server gagal dekripsi tidak boleh
            // tampil kosong tanpa peringatan di sini juga.
            ServerListStore.loadWarning?.let { warning ->
                lines += warning
            }
            val checkedAt = System.currentTimeMillis()
            val checkedText = java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss",
                java.util.Locale.getDefault()
            ).format(java.util.Date(checkedAt))
            _uiState.update {
                it.copy(
                    diagnosticsRunning = false,
                    diagnosticsLines =
                        listOf("Waktu cek: $checkedText") +
                            lines,
                    diagnosticsCheckedAtMs = checkedAt,
                    serverListWarning =
                        ServerListStore.loadWarning,
                    notice = "Diagnostik selesai — " +
                        "${lines.size} baris hasil cek nyata"
                )
            }
        }
    }

    /** Dipanggil layar saat pengguna menolak izin runtime hotspot. */
    fun onHotspotPermissionDenied() {
        _uiState.update { it.copy(notice = "Izin dibutuhkan untuk hotspot lokal — izinkan lalu coba lagi") }
    }

    override fun onCleared() {
        hotspotGeneration++
        runCatching { hotspotReservation?.close() }
        hotspotReservation = null
        super.onCleared()
    }

    fun clearNotice() { _uiState.update { it.copy(notice = null) } }
}

/** Format byte counter Diagnostik, sama gaya kartu Trafik. */
private fun formatDiagBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) {
        return String.format(java.util.Locale.US, "%.1f KB", kb)
    }
    val mb = kb / 1024.0
    if (mb < 1024) {
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }
    return String.format(
        java.util.Locale.US, "%.2f GB", mb / 1024.0
    )
}
