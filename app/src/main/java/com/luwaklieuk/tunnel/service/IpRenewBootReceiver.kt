package com.luwaklieuk.tunnel.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.luwaklieuk.tunnel.core.tools.IpRenewEngine

/**
 * Penerima boot Ganti IP Terjadwal (batch 5 kelompok C).
 *
 * AlarmManager menghapus alarm saat HP restart dan saat
 * aplikasi diperbarui, jadi jadwal Ganti IP hilang
 * diam-diam padahal switch-nya tetap ON. Receiver ini
 * memasang ulang alarm HANYA bila switch memang ON
 * (IpRenewEngine.rescheduleAfterBoot memeriksa sendiri).
 *
 * Manifest: exported=false — broadcast sistem
 * BOOT_COMPLETED / MY_PACKAGE_REPLACED tetap sampai
 * (pengirimnya sistem), aplikasi lain tidak bisa
 * memicu receiver ini. Receiver tidak menjalankan
 * percobaan mode pesawat sendiri; ia hanya memasang
 * alarm berikutnya.
 *
 * Batas jujur: bila user force-stop aplikasi, Android
 * tidak mengirim BOOT_COMPLETED sampai aplikasi dibuka
 * lagi — jadwal baru dipasang ulang sesudah itu.
 */
class IpRenewBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED ->
                runCatching {
                    IpRenewEngine.rescheduleAfterBoot(context)
                }
            else -> Unit
        }
    }
}
