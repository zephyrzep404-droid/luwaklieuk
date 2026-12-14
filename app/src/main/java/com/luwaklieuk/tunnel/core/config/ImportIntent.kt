package com.luwaklieuk.tunnel.core.config

import android.content.Intent
import android.net.Uri

/**
 * Jembatan intent file-manager/share -> import config.
 *
 * Manifest mendaftarkan MainActivity sebagai handler VIEW
 * untuk file .dark, .hc, .lwk, .ovpn (content/file). UI memanggil
 * [uriFrom] di onCreate/onNewIntent; kalau hasilnya tidak
 * null, baca bytes dari Uri itu (ContentResolver) lalu
 * serahkan ke ConfigDetector.import(namaFile, bytes).
 * Nama file diambil UI dari OpenableColumns.DISPLAY_NAME
 * atau segmen terakhir path Uri.
 */
object ImportIntent {

    /**
     * Uri config dari intent VIEW/SEND, atau null kalau
     * intent ini bukan intent buka/share file config
     * (mis. intent launcher biasa).
     */
    fun uriFrom(intent: Intent): Uri? {
        val action = intent.action ?: return null
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) {
            return null
        }
        return intent.data
    }
}
