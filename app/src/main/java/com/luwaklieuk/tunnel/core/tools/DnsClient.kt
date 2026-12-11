package com.luwaklieuk.tunnel.core.tools

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import kotlin.random.Random

/**
 * Klien DNS UDP minimal — membangun paket query sendiri, mengirim
 * ke server DNS lewat DatagramSocket, dan memeriksa responsnya.
 * Dipakai Tools untuk Test DNS yang benar-benar mengukur jaringan,
 * bukan angka contoh. Dijalankan dari Dispatchers.IO oleh pemanggil.
 */
sealed class DnsResult {
    /** Query dijawab: [ms] round-trip, [answerCount] = ANCOUNT respons. */
    data class Ok(val ms: Long, val answerCount: Int) : DnsResult()

    /** Gagal: [reason] mis. "timeout", "RCODE=3", atau pesan I/O. */
    data class Failed(val reason: String) : DnsResult()
}

object DnsClient {

    /**
     * Query A untuk [host] (default google.com) ke [server] port 53.
     * [timeoutMs] batas tunggu respons. Tidak memakai resolver sistem,
     * jadi hasilnya benar-benar menguji server DNS yang dipilih.
     */
    fun queryDns(server: String, host: String = "google.com", timeoutMs: Int = 2000): DnsResult {
        val id = Random.nextInt(0, 65536)
        val query = buildQuery(id, host)
        val socket = try {
            DatagramSocket()
        } catch (e: IOException) {
            return DnsResult.Failed(e.message ?: "tidak bisa membuka socket UDP")
        }
        return try {
            socket.soTimeout = timeoutMs
            // getByName dengan IP literal tidak melakukan lookup DNS.
            val address = InetAddress.getByName(server)
            val start = System.nanoTime()
            socket.send(DatagramPacket(query, query.size, address, 53))
            val buffer = ByteArray(512)
            val packet = DatagramPacket(buffer, buffer.size)
            socket.receive(packet)
            val ms = (System.nanoTime() - start) / 1_000_000
            parseResponse(packet.data, packet.length, id, ms)
        } catch (e: SocketTimeoutException) {
            DnsResult.Failed("timeout")
        } catch (e: IOException) {
            DnsResult.Failed(e.message ?: "I/O error")
        } finally {
            socket.close()
        }
    }

    /** Header: ID acak, flags 0x0100 (RD), QDCOUNT=1. Question: [host] type A, class IN. */
    private fun buildQuery(id: Int, host: String): ByteArray {
        val labels = host.split(".")
        // 12 byte header + label (1 panjang + isi per label) + 1 byte nol + 4 byte QTYPE/QCLASS.
        val size = 12 + labels.sumOf { it.length + 1 } + 1 + 4
        val out = ByteArray(size)
        out[0] = (id ushr 8).toByte()
        out[1] = id.toByte()
        out[2] = 0x01 // flags: RD
        out[3] = 0x00
        out[4] = 0x00
        out[5] = 0x01 // QDCOUNT = 1
        var pos = 12
        for (label in labels) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out[pos++] = bytes.size.toByte()
            bytes.copyInto(out, pos)
            pos += bytes.size
        }
        out[pos++] = 0x00 // akhir QNAME
        out[pos++] = 0x00
        out[pos++] = 0x01 // QTYPE = A
        out[pos++] = 0x00
        out[pos] = 0x01 // QCLASS = IN
        return out
    }

    private fun parseResponse(data: ByteArray, length: Int, expectedId: Int, ms: Long): DnsResult {
        if (length < 12) return DnsResult.Failed("respons terlalu pendek")
        val responseId = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
        if (responseId != expectedId) return DnsResult.Failed("ID tidak cocok")
        val rcode = data[3].toInt() and 0x0F
        if (rcode != 0) return DnsResult.Failed("RCODE=$rcode")
        val anCount = ((data[6].toInt() and 0xFF) shl 8) or (data[7].toInt() and 0xFF)
        if (anCount <= 0) return DnsResult.Failed("tidak ada jawaban")
        return DnsResult.Ok(ms, anCount)
    }
}
