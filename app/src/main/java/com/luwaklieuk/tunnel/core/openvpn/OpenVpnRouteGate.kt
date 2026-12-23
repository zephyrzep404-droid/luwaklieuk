package com.luwaklieuk.tunnel.core.openvpn

/**
 * Gerbang route nol OpenVPN (batch 42 point 6).
 *
 * Profil/server yang tidak memberi route apa pun (tidak ada
 * route push, tidak ada reroute gateway, atau semua route
 * gagal ditambah ke TUN) membuat trafik aplikasi TIDAK
 * masuk tunnel sama sekali. Dulu keadaan itu hanya di-log
 * dan sesi tetap CONNECTED — CONNECTED palsu.
 *
 * Keputusan murni (tanpa Android) supaya bisa di-unit-test:
 * [routeCount] = jumlah route yang benar-benar berhasil
 * ditambah ke VpnService.Builder saat tunEstablish
 * (route push + default route reroute sesudah exclude).
 * Nol (atau negatif, tidak mungkin dari penghitung) =
 * alasan gagal jujur; pemanggil WAJIB membatalkan establish
 * (return -1 ke core) supaya event CONNECTED tidak pernah
 * tercapai. Profil split-tunnel yang memang hanya memberi
 * sebagian route tetap lolos selama minimal satu route
 * nyata masuk TUN.
 */
object OpenVpnRouteGate {

    /** Alasan gagal bila route nol, null bila boleh lanjut. */
    fun failureReason(routeCount: Int): String? =
        if (routeCount <= 0) {
            "OpenVPN tersambung ke server tapi profil tidak " +
                "memberi rute (route TUN nol: server tidak " +
                "push route/reroute) — trafik aplikasi tidak " +
                "masuk tunnel. CONNECT dibatalkan agar tidak " +
                "tampil CONNECTED palsu."
        } else {
            null
        }
}
