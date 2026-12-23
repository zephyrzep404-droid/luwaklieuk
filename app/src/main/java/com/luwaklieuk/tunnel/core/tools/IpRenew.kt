package com.luwaklieuk.tunnel.core.tools

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Poin 7 (0.2.29): Ganti IP Terjadwal.
 *
 * Jujur soal mekanismenya: Android TIDAK mengizinkan
 * aplikasi biasa mengubah mode pesawat — menulis
 * Settings.Global.AIRPLANE_MODE_ON butuh izin sistem.
 * Fitur ini meminta peran asisten digital (role
 * assistant, Android 10+), lalu MENCOBA menyalakan mode
 * pesawat sesaat dan mematikannya lagi supaya IP
 * seluler berganti. Hasilnya diverifikasi dari nilai
 * sistem sesudah percobaan: kalau HP menolak (nilai
 * tidak berubah / SecurityException), hasilnya disebut
 * GAGAL apa adanya dan pengguna diarahkan membuka
 * pengaturan mode pesawat sendiri. Tidak ada klaim
 * berhasil tanpa bukti nilai sistem berubah, dan IP
 * baru tidak dijamin berbeda (tergantung operator).
 */
data class IpRenewSettings(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 28,
    val nextAtMs: Long = 0L,
    val lastResult: String? = null
)

object IpRenewLogic {
    val intervals = listOf(15, 28, 30, 60)

    fun normalizeInterval(minutes: Int): Int =
        if (minutes in intervals) minutes else 28

    fun nextAt(nowMs: Long, intervalMinutes: Int): Long =
        nowMs + normalizeInterval(intervalMinutes) * 60_000L
}

object IpRenewStore {
    private const val PREFS = "ip_renew"

    fun read(context: Context): IpRenewSettings {
        val p = context.getSharedPreferences(
            PREFS, Context.MODE_PRIVATE
        )
        return IpRenewSettings(
            enabled = p.getBoolean("enabled", false),
            intervalMinutes = IpRenewLogic.normalizeInterval(
                p.getInt("interval", 28)
            ),
            nextAtMs = p.getLong("next_at", 0L),
            lastResult = p.getString("last_result", null)
        )
    }

    fun save(context: Context, s: IpRenewSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("enabled", s.enabled)
            .putInt(
                "interval",
                IpRenewLogic.normalizeInterval(s.intervalMinutes)
            )
            .putLong("next_at", s.nextAtMs)
            .putString("last_result", s.lastResult)
            .apply()
    }
}

object IpRenewEngine {
    private const val REQUEST_CODE = 2907
    const val ACTION_RENEW =
        "com.luwaklieuk.tunnel.action.IP_RENEW"

    /** True bila Luwaklieuk pemegang peran asisten digital. */
    fun isAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false
        }
        val rm = context.getSystemService(RoleManager::class.java)
            ?: return false
        return runCatching {
            rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        }.getOrDefault(false)
    }

    fun assistantStatus(context: Context): String = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ->
            "Asisten digital: Android 10+ diperlukan, " +
                "HP ini tidak mendukung peran itu."
        isAssistant(context) ->
            "Asisten digital: Luwaklieuk aktif sebagai asisten."
        else ->
            "Asisten digital: belum aktif — ketuk " +
                "Aktifkan Asisten Digital."
    }

    /** Intent meminta peran asisten; null bila tidak didukung. */
    fun requestAssistantIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        val rm = context.getSystemService(RoleManager::class.java)
            ?: return null
        if (!rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            return null
        }
        return rm.createRequestRoleIntent(
            RoleManager.ROLE_ASSISTANT
        )
    }

    fun airplaneSettingsIntent(): Intent =
        Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun airplaneOn(context: Context): Boolean =
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON, 0
        ) != 0

    private fun setAirplane(context: Context, on: Boolean) {
        Settings.Global.putInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            if (on) 1 else 0
        )
        context.sendBroadcast(
            Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED)
                .putExtra("state", on)
        )
    }

    /**
     * Satu percobaan ganti IP. Memanggil thread harus
     * background (menunggu 3 detik mode pesawat menyala).
     * Mengembalikan kalimat hasil jujur untuk UI/log.
     */
    fun attempt(context: Context): String {
        if (!isAssistant(context)) {
            return "Gagal: peran asisten digital belum " +
                "aktif, mode pesawat tidak dicoba diubah. " +
                "Aktifkan dulu atau ganti manual di pengaturan."
        }
        if (airplaneOn(context)) {
            return "Dilewati: mode pesawat sedang menyala, " +
                "tidak diubah."
        }
        return try {
            setAirplane(context, true)
            if (!airplaneOn(context)) {
                "Gagal: HP menolak mengubah mode pesawat " +
                    "dari aplikasi (nilai sistem tidak " +
                    "berubah). Ganti manual lewat pengaturan."
            } else {
                Thread.sleep(3_000)
                setAirplane(context, false)
                if (airplaneOn(context)) {
                    "Mode pesawat menyala tapi gagal " +
                        "dimatikan dari aplikasi — matikan " +
                        "manual di pengaturan sekarang."
                } else {
                    "Mode pesawat dinyalakan 3 detik lalu " +
                        "dimatikan. IP seluler mungkin " +
                        "berganti, tidak dijamin berbeda."
                }
            }
        } catch (e: SecurityException) {
            "Gagal: HP menolak izin mengubah mode pesawat " +
                "(${e.message ?: "SecurityException"}). " +
                "Ganti manual lewat pengaturan."
        } catch (e: Exception) {
            "Gagal: ${e.message ?: e.javaClass.simpleName}. " +
                "Mode pesawat tidak berubah."
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, IpRenewReceiver::class.java)
            .setAction(ACTION_RENEW)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Pasang alarm berikutnya sesuai pengaturan tersimpan. */
    fun schedule(context: Context): IpRenewSettings {
        val current = IpRenewStore.read(context)
        val am = context.getSystemService(AlarmManager::class.java)
        if (!current.enabled || am == null) {
            am?.cancel(pendingIntent(context))
            val off = current.copy(nextAtMs = 0L)
            IpRenewStore.save(context, off)
            return off
        }
        val next = IpRenewLogic.nextAt(
            System.currentTimeMillis(), current.intervalMinutes
        )
        // Inexact dengan sengaja: tidak meminta izin alarm
        // persis; jadwal boleh bergeser beberapa menit
        // demi baterai, dan itu disebut di UI.
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next, pendingIntent(context)
        )
        val updated = current.copy(nextAtMs = next)
        IpRenewStore.save(context, updated)
        return updated
    }

    /**
     * Pasang ulang alarm sesudah HP restart / aplikasi
     * diperbarui (batch 5 kelompok C): AlarmManager
     * menghapus semua alarm saat reboot, jadi tanpa ini
     * switch ON tetap tampil ON tetapi percobaan tidak
     * pernah jalan lagi. Hanya bila switch memang ON.
     * Jadwal lama yang masih di masa depan dipertahankan
     * persis; yang sudah lewat selama HP mati digeser
     * 1 menit sesudah boot (bukan langsung menembak mode
     * pesawat saat sistem baru menyala, dan bukan
     * menunggu satu interval penuh lagi).
     */
    fun rescheduleAfterBoot(context: Context) {
        val current = IpRenewStore.read(context)
        val am = context.getSystemService(AlarmManager::class.java)
            ?: return
        if (!current.enabled) {
            am.cancel(pendingIntent(context))
            if (current.nextAtMs != 0L) {
                IpRenewStore.save(
                    context, current.copy(nextAtMs = 0L)
                )
            }
            return
        }
        val now = System.currentTimeMillis()
        val next = if (current.nextAtMs > now) {
            current.nextAtMs
        } else {
            now + 60_000L
        }
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next,
            pendingIntent(context)
        )
        IpRenewStore.save(
            context, current.copy(nextAtMs = next)
        )
    }

    fun notifyResult(context: Context, result: String) {
        runCatching {
            val nm = context.getSystemService(
                NotificationManager::class.java
            ) ?: return
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.O
            ) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        "ip_renew", tr("Ganti IP Terjadwal"),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val open = PendingIntent.getActivity(
                context, REQUEST_CODE,
                Intent(
                    context,
                    com.luwaklieuk.tunnel.MainActivity::class.java
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
            nm.notify(
                2907,
                NotificationCompat.Builder(context, "ip_renew")
                    .setSmallIcon(
                        android.R.drawable.stat_sys_warning
                    )
                    .setContentTitle(tr("Ganti IP Terjadwal"))
                    .setContentText(tr(result))
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .bigText(tr(result))
                    )
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
            )
        }
    }
}

/** Penerima alarm ganti IP; jalan di background thread. */
class IpRenewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        Thread {
            try {
                val result = IpRenewEngine.attempt(context)
                val s = IpRenewStore.read(context)
                IpRenewStore.save(
                    context, s.copy(lastResult = result)
                )
                IpRenewEngine.notifyResult(context, result)
                // Jadwalkan putaran berikutnya bila masih ON.
                IpRenewEngine.schedule(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
