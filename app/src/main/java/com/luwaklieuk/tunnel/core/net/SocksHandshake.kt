package com.luwaklieuk.tunnel.core.net

import java.io.DataInputStream
import java.io.OutputStream

/**
 * Greeting SOCKS5 klien lokal (0.1.83): menawarkan
 * username/password bila kredensial sesi diisi, no-auth
 * bila kosong. Dipakai ConnectivityTest + AutoPingEngine
 * supaya keduanya tidak beda perilaku terhadap SOCKS
 * lokal ber-auth per sesi.
 */
object SocksHandshake {
    fun greet(
        out: OutputStream,
        input: DataInputStream,
        user: String,
        pass: String
    ): Boolean {
        if (user.isEmpty()) {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greeting = ByteArray(2)
            input.readFully(greeting)
            return greeting[0] == 0x05.toByte() &&
                greeting[1] == 0x00.toByte()
        }
        out.write(byteArrayOf(0x05, 0x01, 0x02))
        out.flush()
        val greeting = ByteArray(2)
        input.readFully(greeting)
        if (greeting[0] != 0x05.toByte() ||
            greeting[1] != 0x02.toByte()
        ) {
            return false
        }
        val u = user.toByteArray(Charsets.UTF_8)
        val p = pass.toByteArray(Charsets.UTF_8)
        out.write(byteArrayOf(0x01, u.size.toByte()))
        out.write(u)
        out.write(byteArrayOf(p.size.toByte()))
        out.write(p)
        out.flush()
        val auth = ByteArray(2)
        input.readFully(auth)
        return auth[0] == 0x01.toByte() && auth[1] == 0x00.toByte()
    }
}
