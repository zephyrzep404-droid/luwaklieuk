package com.luwaklieuk.tunnel.core

import android.content.Context
import java.io.File

/**
 * File YAML sesi yang berisi kredensial sementara
 * (point 9 audit v0.2.44): Hysteria2 auth/obfs dan
 * SOCKS sesi hev. Stop normal menghapusnya, tetapi
 * crash/kill bisa meninggalkan sisa plaintext di
 * filesDir. Karena itu sisa dibersihkan saat aplikasi
 * atau service mulai — sebelum sesi baru menulis file
 * yang sama — dan file yang ditulis dibatasi hanya
 * pemilik aplikasi.
 */
object SessionSecretFiles {

    const val HYSTERIA_YAML = "hysteria-client.yaml"
    const val HEV_YAML = "hev-socks5-tunnel.yaml"

    private val NAMES = listOf(HYSTERIA_YAML, HEV_YAML)

    /** Hapus sisa file sesi lama; aman dipanggil berulang. */
    fun cleanupStale(context: Context) {
        for (name in NAMES) {
            runCatching { File(context.filesDir, name).delete() }
        }
    }

    /**
     * Tulis file sesi lalu batasi izinnya ke pemilik saja
     * (0600 sejauh API File mengizinkan). Isi tidak pernah
     * di-log di sini.
     */
    fun writeOwnerOnly(file: File, text: String) {
        file.writeText(text)
        runCatching {
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setExecutable(false, false)
            file.setReadable(true, true)
            file.setWritable(true, true)
        }
    }
}
