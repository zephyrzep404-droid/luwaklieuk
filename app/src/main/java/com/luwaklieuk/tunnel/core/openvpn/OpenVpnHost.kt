package com.luwaklieuk.tunnel.core.openvpn

import com.luwaklieuk.tunnel.core.LogLine

/**
 * Callback core OpenVPN3 ke Kotlin — kontrak JNI persis
 * (nama + signature dicari openvpn_jni.cpp saat nativeCreate;
 * mengubah salah satunya tanpa mengubah C++ membuat sesi
 * gagal dibuat, bukan diam-diam jalan).
 *
 * Semua string adalah ByteArray UTF-8. Semua method dipanggil
 * dari thread connect native core (bukan main thread) —
 * implementasi tidak boleh menyentuh UI langsung; log/status
 * lewat TunnelLogBus. Exception dari implementasi dibersihkan
 * di sisi native dan core menerima default jujur
 * (false/-1/null).
 */
interface OpenVpnHost {
    /** Event core: CONNECTED, RECONNECTING, AUTH_FAILED, dst. */
    fun onEvent(error: Boolean, fatal: Boolean, name: ByteArray, info: ByteArray)

    /** Baris log core (bisa multi-baris). */
    fun onLog(text: ByteArray)

    /** App custom control message dari server. */
    fun onAccEvent(protocol: ByteArray, payload: ByteArray)

    /**
     * Permintaan sertifikat External PKI. Return PEM sebagai
     * ByteArray, atau null = gagal jujur (Luwaklieuk belum
     * mendukung cert/key Android Keystore).
     */
    fun onExternalPkiCertRequest(alias: ByteArray): ByteArray?

    /** Permintaan tanda tangan External PKI; null = gagal jujur. */
    fun onExternalPkiSignRequest(
        alias: ByteArray,
        algorithm: ByteArray,
        hashAlg: ByteArray,
        saltLen: ByteArray
    ): ByteArray?

    /**
     * connect() core selesai (berhenti normal / gagal /
     * dibatalkan). Dipanggil sekali dari thread native sesudah
     * connect() return.
     */
    fun onConnectFinished(error: Boolean, status: ByteArray, message: ByteArray)

    /**
     * WAJIB: teruskan ke VpnService.protect(fd) supaya socket
     * core ke server tidak masuk TUN sendiri. False membuat
     * core berhenti jujur.
     */
    fun socketProtect(fd: Int, remote: ByteArray, ipv6: Boolean): Boolean

    // --- TunBuilderBase: kumpulkan state, bangun Builder
    // saat tunEstablish. Urutan core: tunNew -> setter* ->
    // tunEstablish (terakhir), tunTeardown saat dibongkar. ---
    fun tunNew(): Boolean
    fun tunSetLayer(layer: Int): Boolean
    fun tunSetRemoteAddress(address: ByteArray, ipv6: Boolean): Boolean
    fun tunAddAddress(
        address: ByteArray,
        prefixLength: Int,
        gateway: ByteArray,
        ipv6: Boolean,
        net30: Boolean
    ): Boolean

    fun tunSetRouteMetricDefault(metric: Int): Boolean

    /**
     * Reroute default gateway. flags bit 16
     * (RGWFlags.EmulateExcludeRoutes) = core menghitung route
     * include-only sendiri dan mengirimnya lewat tunAddRoute;
     * host TIDAK boleh menambah 0.0.0.0/0 atau ::/0 sendiri.
     */
    fun tunRerouteGw(ipv4: Boolean, ipv6: Boolean, flags: Int): Boolean
    fun tunAddRoute(
        address: ByteArray,
        prefixLength: Int,
        metric: Int,
        ipv6: Boolean
    ): Boolean

    fun tunExcludeRoute(
        address: ByteArray,
        prefixLength: Int,
        metric: Int,
        ipv6: Boolean
    ): Boolean

    /**
     * DNS push server/profil: [servers] alamat IP, [ports]
     * port sejajar (0/53 = standar; VpnService.Builder hanya
     * menerima alamat, port lain dicatat di log), dan
     * [searchDomains].
     */
    fun tunSetDnsOptions(
        servers: Array<ByteArray>,
        ports: IntArray,
        searchDomains: Array<ByteArray>
    ): Boolean

    fun tunSetMtu(mtu: Int): Boolean
    fun tunSetSessionName(name: ByteArray): Boolean
    fun tunAddProxyBypass(host: ByteArray): Boolean
    fun tunSetProxyAutoConfigUrl(url: ByteArray): Boolean
    fun tunSetProxyHttp(host: ByteArray, port: Int): Boolean
    fun tunSetProxyHttps(host: ByteArray, port: Int): Boolean
    fun tunAddWinsServer(address: ByteArray): Boolean

    /** af = AF_INET (2) / AF_INET6 (10); allow = keluarga boleh bypass VPN. */
    fun tunSetAllowFamily(af: Int, allow: Boolean): Boolean
    fun tunSetAllowLocalDns(allow: Boolean): Boolean

    /** False = TUN tidak di-persist antar reconnect. */
    fun tunPersist(): Boolean

    /** Jaringan lokal CIDR untuk dikecualikan; kosong = tidak ada. */
    fun tunGetLocalNetworks(ipv6: Boolean): Array<ByteArray>
    fun tunEstablishLite()

    /**
     * Bangun VpnService.Builder dari state terkumpul dan
     * return fd TUN hasil detachFd() (kepemilikan pindah ke
     * core), atau -1 bila gagal (izin VPN dicabut, alamat/
     * route tidak valid, dst).
     */
    fun tunEstablish(): Int

    fun tunTeardown(disconnect: Boolean)
}

/**
 * Sisi TUN/protect yang hanya bisa disediakan VpnService
 * (Builder + protect + allowedApps + keputusan DNS).
 * Diimplementasikan LuwakVpnService; engine membungkusnya
 * menjadi [OpenVpnHost] bersama penanganan event/log sesi.
 * String di sini String Kotlin biasa (sudah di-decode UTF-8
 * oleh adapter engine).
 */
interface OpenVpnTunHost {
    fun socketProtect(fd: Int, remote: String, ipv6: Boolean): Boolean
    fun tunNew(): Boolean
    fun tunSetLayer(layer: Int): Boolean
    fun tunSetRemoteAddress(address: String, ipv6: Boolean): Boolean
    fun tunAddAddress(
        address: String,
        prefixLength: Int,
        gateway: String,
        ipv6: Boolean,
        net30: Boolean
    ): Boolean

    fun tunSetRouteMetricDefault(metric: Int): Boolean
    fun tunRerouteGw(ipv4: Boolean, ipv6: Boolean, flags: Int): Boolean
    fun tunAddRoute(
        address: String,
        prefixLength: Int,
        metric: Int,
        ipv6: Boolean
    ): Boolean

    fun tunExcludeRoute(
        address: String,
        prefixLength: Int,
        metric: Int,
        ipv6: Boolean
    ): Boolean

    fun tunSetDnsOptions(
        servers: List<String>,
        ports: List<Int>,
        searchDomains: List<String>
    ): Boolean

    fun tunSetMtu(mtu: Int): Boolean
    fun tunSetSessionName(name: String): Boolean
    fun tunAddProxyBypass(host: String): Boolean
    fun tunSetProxyAutoConfigUrl(url: String): Boolean
    fun tunSetProxyHttp(host: String, port: Int): Boolean
    fun tunSetProxyHttps(host: String, port: Int): Boolean
    fun tunAddWinsServer(address: String): Boolean
    fun tunSetAllowFamily(af: Int, allow: Boolean): Boolean
    fun tunSetAllowLocalDns(allow: Boolean): Boolean
    fun tunPersist(): Boolean
    fun tunGetLocalNetworks(ipv6: Boolean): List<String>
    fun tunEstablishLite()
    fun tunEstablish(): Int
    fun tunTeardown(disconnect: Boolean)
}

/**
 * Penyedia host TUN + penerima kabar sesi pasca-connect.
 * Diimplementasikan LuwakVpnService; engine mendapatkannya
 * dari Context service di init() (pola yang sama dengan
 * engine subprocess yang mengambil nativeLibraryDir).
 */
interface OpenVpnHostProvider {
    /**
     * Buat host TUN untuk satu sesi connect. [customDnsEnabled]
     * = toggle DNS Cloudflare drawer: ON berarti DNS push
     * server diganti 1.1.1.1/1.0.0.1 (di-log), OFF berarti DNS
     * push dipakai dan [fallbackDns] hanya bila server tidak
     * push DNS. allowedApps per-app VPN dibaca service dari
     * Intent connect yang sedang berjalan.
     */
    fun createOpenVpnTunHost(
        customDnsEnabled: Boolean,
        fallbackDns: List<String>,
        onLog: (LogLine) -> Unit
    ): OpenVpnTunHost

    /** Core masuk RECONNECTING sesudah pernah CONNECTED. */
    fun onOpenVpnReconnecting()

    /** Core CONNECTED lagi sesudah RECONNECTING. */
    fun onOpenVpnReconnected()

    /**
     * Sesi berakhir sesudah CONNECTED (fatal/disconnect/
     * connect() return): service membongkar status + TUN +
     * foreground, bukan membiarkan UI tetap CONNECTED.
     */
    fun onOpenVpnSessionEnded(reason: String)
}
