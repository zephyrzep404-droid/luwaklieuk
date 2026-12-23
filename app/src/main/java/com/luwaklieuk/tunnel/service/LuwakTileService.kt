package com.luwaklieuk.tunnel.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.luwaklieuk.tunnel.MainActivity
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Quick Settings Tile Luwaklieuk (0.1.12, minSdk 24 =
 * API TileService pertama ada).
 *
 * JUJUR soal fungsi: ketuk tile HANYA membuka aplikasi,
 * BUKAN toggle CONNECT/DISCONNECT. Alasannya nyata:
 * CONNECT butuh izin VpnService (dialog sistem hanya bisa
 * diminta dari Activity) dan pilihan konfig/mode ada di
 * UI — toggle dari tile tanpa dua hal itu akan jadi
 * tombol pura-pura. Yang tile lakukan sungguhan:
 * - Status tile mengikuti koneksi nyata
 *   (TunnelLogBus.connected, sumber yang sama dengan
 *   status Home): aktif = terhubung, tidak aktif =
 *   terputus. Diperbarui tiap panel QS dibuka
 *   (onStartListening) dan MainActivity meminta refresh
 *   (requestListeningState) saat status berubah.
 * - Subtitle (API 29+) menulis apa adanya: terhubung /
 *   terputus + "ketuk untuk buka app".
 * - Ketuk membuka MainActivity (singleTop, jadi instance
 *   yang sudah jalan dipakai ulang).
 *
 * Tile tidak ditambah otomatis ke panel QS user — user
 * menambahkannya sendiri lewat edit panel QS (perilaku
 * standar Android untuk tile aplikasi pihak ketiga).
 */
class LuwakTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            // Tile diklik dari panel QS (di luar task app):
            // NEW_TASK wajib; CLEAR_TOP + singleTop
            // MainActivity = kembali ke instance yang ada.
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // API 34+: startActivityAndCollapse(Intent)
            // deprecated, wajib bentuk PendingIntent.
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    /** Status tile = status koneksi nyata saat ini. */
    private fun refreshTile() {
        val tile = qsTile ?: return
        val connected = TunnelLogBus.connected.value
        tile.state = if (connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Luwaklieuk"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (connected) {
                tr("Terhubung — ketuk untuk buka app")
            } else {
                tr("Terputus — ketuk untuk buka app")
            }
        }
        tile.updateTile()
    }
}
