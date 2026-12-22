package com.luwaklieuk.tunnel.ui.home

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.TunnelStats

/**
 * State Home — satu sumber kebenaran. Semua tombol di Home
 * mengubah state ini lewat HomeViewModel, dan hasilnya langsung
 * terlihat (status, log, chip, pill, notice).
 *
 * Status koneksi adalah [connectionState] (enum, audit
 * 0.1.12), dicerminkan HomeViewModel dari
 * TunnelLogBus.connectionState. [isConnected] hanya turunan
 * supaya pemanggil lama (header, tombol) tetap
 * jalan — CONNECTING bukan terhubung.
 */
data class HomeUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val selectedMode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val v2rayProtocol: V2RayProtocol = V2RayProtocol.VMESS,
    val v2rayTransport: V2RayTransport = V2RayTransport.WEBSOCKET,
    val tlsEnabled: Boolean = true,
    val realityEnabled: Boolean = false,
    /** Opsi V2Ray Home di atas beda dari konfig aktif
     * tersimpan (audit ulang nomor 8): pilihan itu
     * SEMENTARA — diterapkan ke salinan efektif saat
     * CONNECT, tidak ditulis ke konfig tersimpan.
     * Jalur Terpilih dihitung dari salinan efektif yang
     * sama supaya tidak bertentangan dengan chip/toggle,
     * dan label Home menyebut status sementaranya.
     * False juga saat konfig aktif Raw JSON (opsi
     * diabaikan engine) atau bukan mode V2Ray. */
    val v2rayOptionsPending: Boolean = false,
    /** Konfig aktif V2Ray memakai Raw JSON: engine
     * menjalankan JSON itu utuh, opsi protokol/
     * transport/TLS/REALITY di Home diabaikan saat
     * CONNECT — label Home wajib mengatakannya, bukan
     * menampilkan chip seolah berlaku. */
    val activeConfigRawV2rayJson: Boolean = false,
    /** Config impor — NULL sampai user mengimpor config beneran.
     * Dulu default-nya config contoh SG-VIP-LUWAK dari gambar
     * referensi; sekarang Home mulai kosong sampai impor/isi
     * manual (ringkasan config tampil "—"). */
    val config: TunnelConfig? = null,
    val logs: List<LogLine> = emptyList(),
    val autoScrollEnabled: Boolean = true,
    val customDnsEnabled: Boolean = false,
    val logOverlayEnabled: Boolean = true,
    /** Urutan kartu Home (0.2.16, tekan tahan seret tukar
     * posisi, tersimpan) + kartu yang disembunyikan lewat
     * geser samping/toggle drawer. LOG sinkron dengan
     * logOverlayEnabled. */
    val homeCardOrder: List<String> =
        listOf("JALUR", "TRAFIK", "BANNER", "LOG"),
    val homeCardsHidden: Set<String> = emptySet(),
    /** Statistik traffic live dari LuwakVpnService; null =
     * tidak terhubung / statistik tidak tersedia -> UI "—". */
    val stats: TunnelStats? = null,
    /** Kartu status Home 0.1.49: awal sesi, ping terakhir
     * (-1 = gagal), IP tunnel ("" = cek gagal). */
    val sessionStartedAtMs: Long? = null,
    val lastPingMs: Long? = null,
    val tunnelIp: String? = null,
    val tunnelProvider: String? = null,
    /** Alasan cek IP tunnel terakhir gagal (0.1.68). */
    val tunnelIpError: String? = null,
    /** Jam IP tunnel terakhir terbukti + tanda basi
     * (0.1.112): ganti jaringan fisik saat CONNECTED
     * menandai IP lama basi selama cek ulang, tidak
     * dikosongkan dan tidak tampil seolah masih baru. */
    val tunnelIpCheckedAtMs: Long? = null,
    val tunnelIpStale: Boolean = false,
    /** Cek IP provider kartu aktif sedang berjalan
     * (0.1.112, terpisah dari cek IP tunnel). */
    val providerIpRefreshing: Boolean = false,
    /** IP + provider jaringan sendiri sebelum connect
     * (0.1.54, cek nyata tanpa tunnel; "" = gagal). */
    val localIp: String? = null,
    val localProvider: String? = null,
    /** Sumber jaringan fisik aktif IP provider (0.2.16):
     * "Wi-Fi" / "Data seluler" / "Ethernet", label jujur
     * supaya IP kartu vs Wi-Fi tidak ambigu. */
    val localIpSource: String? = null,
    /** Alasan cek IP provider terakhir gagal (0.1.68). */
    val localIpError: String? = null,
    /** Jam IP provider terakhir terbukti (0.1.110):
     * selama cek ulang, IP terakhir tetap tampil ditandai
     * "terakhir HH:mm" — bukan dikosongkan. */
    val localIpCheckedAtMs: Long? = null,
    val localIpStale: Boolean = false,
    /** Cek IP (provider/tunnel) sedang berjalan — tombol
     * refresh menampilkan "mengecek…" dan tidak dobel. */
    val ipRefreshing: Boolean = false,
    val notice: String? = null,
    /** Dialog peringatan insecure (0.1.83, gerbang tunggal
     * 0.1.100) + alasan persisnya untuk dirinci di dialog. */
    val insecureConfirmPending: Boolean = false,
    val insecureReasons: List<String> = emptyList(),
    /** Bukti internet sesi (0.1.100): CONNECTED belum tentu
     * internet terbukti — status dibedakan di UI. */
    val internetProof: com.luwaklieuk.tunnel.core.mode.InternetProof =
        com.luwaklieuk.tunnel.core.mode.InternetProof.CHECKING
) {
    /** Turunan: true hanya saat engine benar-benar terhubung. */
    val isConnected: Boolean
        get() = connectionState == ConnectionState.CONNECTED

    /** Engine sedang menghubungkan — tombol jadi pembatal. */
    val isConnecting: Boolean
        get() = connectionState == ConnectionState.CONNECTING

    /** Sedang menghubungkan atau memutuskan — chip terkunci,
     * CONNECT baru tidak boleh mulai. */
    val isBusy: Boolean
        get() = connectionState == ConnectionState.CONNECTING ||
            connectionState == ConnectionState.DISCONNECTING

    val statusText: String
        get() = when (connectionState) {
            // 0.1.76: titik status digambar sebagai lingkaran
            // berwarna di baris status, bukan karakter
            // ● sewarna teks — kata status tetap penanda utama.
            // 0.2.18: "CONNECTED ?" diganti keterangan
            // jelas (conk kira bug). Titik emas selama
            // belum VERIFIED, hijau hanya sesudah
            // internet terbukti — kejujuran sama,
            // kata-katanya yang diperjelas.
            // 0.2.19 (mock conk): teks selalu CONNECTED
            // saja, tanpa keterangan berkedip. Bukti
            // internet tetap jujur lewat warna titik:
            // emas belum terbukti, hijau VERIFIED,
            // alasan gagal di Panel Log.
            ConnectionState.CONNECTED -> "CONNECTED"
            ConnectionState.CONNECTING -> "CONNECTING"
            ConnectionState.DISCONNECTING -> "DISCONNECTING"
            ConnectionState.DISCONNECTED -> "DISCONNECTED"
        }
    val connectButtonText: String
        get() = when (connectionState) {
            ConnectionState.CONNECTED -> "DISCONNECT"
            ConnectionState.CONNECTING -> "MENGHUBUNGKAN..."
            ConnectionState.DISCONNECTING -> "MEMUTUS..."
            ConnectionState.DISCONNECTED -> "CONNECT"
        }

    /** Subteks tombol CONNECT. Saat CONNECTING tombol TETAP
     * bisa diketuk dan ketukan itu membatalkan koneksi —
     * subteksnya harus bilang begitu, bukan "connect" lagi. */
    val connectButtonSubText: String
        get() = when (connectionState) {
            ConnectionState.CONNECTED -> "Ketuk untuk putuskan"
            ConnectionState.CONNECTING -> "Ketuk untuk membatalkan"
            ConnectionState.DISCONNECTING -> "Memutus koneksi..."
            ConnectionState.DISCONNECTED -> "Ketuk untuk connect"
        }
    val liveText: String
        get() = if (autoScrollEnabled) "● LIVE • AUTO-SCROLL" else "○ PAUSED"

    /** Port yang ditampilkan: port config impor kalau ada,
     * kalau belum ada — port default mode yang dipilih. */
    val displayPort: Int
        get() = config?.serverPort ?: selectedMode.defaultPort
}
