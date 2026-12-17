package com.luwaklieuk.tunnel.service

import android.content.Context
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine

/**
 * Pilih forwarder: hev dulu; kalau library native tidak ada,
 * NoOp yang start()-nya false sehingga CONNECT digagalkan
 * jujur (0.1.100), bukan CONNECTED tanpa forwarding.
 * LuwakVpnService memakai factory ini, bukan NoOp langsung.
 */
object TunForwarderFactory {
    fun create(context: Context, onLog: (LogLine) -> Unit): TunForwarder {
        return try {
            // Memuat library di sini supaya UnsatisfiedLinkError
            // tertangkap sebelum service mengandalkannya.
            System.loadLibrary("hev-socks5-tunnel")
            onLog(LogLine("tun2socks: hev-socks5-tunnel native tersedia", LogKind.CYAN))
            HevTunForwarder(context)
        } catch (e: UnsatisfiedLinkError) {
            onLog(LogLine("tun2socks: native belum ter-build (${e.message}) — pakai NoOp", LogKind.PINK))
            NoOpTunForwarder()
        }
    }
}
