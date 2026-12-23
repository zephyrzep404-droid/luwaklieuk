package com.luwaklieuk.tunnel.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Buka tautan eksternal (Download update, Telegram,
 * GitHub Lisensi) lewat aplikasi lain di HP.
 *
 * Batch 2 point 11 (audit ulang v0.2.38 nomor 20, 21):
 * dulu tiap pemanggil membungkus startActivity dengan
 * runCatching sendiri dan kegagalannya diam saja —
 * pengguna mengetuk, tidak terjadi apa-apa, tanpa tahu
 * sebabnya. Sekarang semua pemanggil lewat helper ini:
 * gagal membuka = Toast terlihat, tidak pernah diam.
 *
 * Mengembalikan true bila tautan berhasil dibuka.
 */
fun openExternalLink(
    context: Context,
    url: String
): Boolean {
    val opened = runCatching {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse(url)
            )
        )
    }.isSuccess
    if (!opened) {
        runCatching {
            Toast.makeText(
                context,
                tr(
                    "Gagal membuka tautan. Periksa " +
                        "browser bawaan HP, lalu coba lagi."
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }
    return opened
}
