package com.luwaklieuk.tunnel.core.sound

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.luwaklieuk.tunnel.MainActivity
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.*

/** Pengingat shalat offline 0.3.27. Jadwal dihitung di HP
 * metode Indonesia (Kemenag: Subuh 20°, Isya 18°,
 * Ashar bayangan 1x, ihtiyath +2 menit), koordinat
 * Jakarta, zona waktu mengikuti HP. Tanpa internet dan
 * tanpa izin lokasi. */
enum class Prayer(
    val label: String, val firstRes: Int,
    val secondOpeningRes: Int,
    val secondClosingPool: List<Int>
) {
    // Urutan gender perintah conk 2026-12-30:
    // Subuh cewek15 cowok10, Dzuhur cowok15 cewek10,
    // Ashar cewek15 cowok10, Magrib cowok15 cewek10,
    // Isya cewek15 cowok10.
    SUBUH("Subuh", R.raw.shalat_cewek15_subuh,
        R.raw.shalat10_subuh, MALE_CLOSINGS),
    DZUHUR("Dzuhur", R.raw.shalat_zuhur,
        R.raw.shalat_cewek10_dzuhur, FEMALE_CLOSINGS),
    ASHAR("Ashar", R.raw.shalat_cewek15_ashar,
        R.raw.shalat10_asar, MALE_CLOSINGS),
    MAGRIB("Magrib", R.raw.shalat_magrib,
        R.raw.shalat_cewek10_magrib, FEMALE_CLOSINGS),
    ISYA("Isya", R.raw.shalat_cewek15_isya,
        R.raw.shalat10_isya, MALE_CLOSINGS);

    /** Kalimat penutup acak pengingat kedua. Kolamnya
     * gender lawan bunyi pertama, jadi kalimatnya
     * selalu beda dari bunyi pertama waktu ini. */
    fun randomClosingRes(): Int = secondClosingPool.random()
}

private val MALE_CLOSINGS = listOf(
    R.raw.shalat_penutup_1, R.raw.shalat_penutup_2,
    R.raw.shalat_penutup_3, R.raw.shalat_penutup_4,
    R.raw.shalat_penutup_5
)
private val FEMALE_CLOSINGS = listOf(
    R.raw.shalat_cewek_penutup_1,
    R.raw.shalat_cewek_penutup_2,
    R.raw.shalat_cewek_penutup_3,
    R.raw.shalat_cewek_penutup_4,
    R.raw.shalat_cewek_penutup_5
)

object PrayerTimes {
    private const val LAT = -6.2088
    private const val LNG = 106.8456

    /** Menit dari tengah malam lokal untuk tanggal [cal]. */
    fun minutes(cal: Calendar): Map<Prayer, Int> {
        val tzHours = cal.timeZone.getOffset(cal.timeInMillis) / 3600000.0
        val jd = julian(cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)) - LNG / (15.0 * 24.0)
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(rad(g)) +
            0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * d
        var ra = deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0
        ra = fixHour(ra)
        val decl = deg(asin(sin(rad(e)) * sin(rad(l))))
        val eqt = q / 15.0 - ra
        val noon = fixHour(12.0 + tzHours - LNG / 15.0 - eqt)
        fun hourAngle(angle: Double): Double {
            val c = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(LAT))) /
                (cos(rad(decl)) * cos(rad(LAT)))
            return deg(acos(c.coerceIn(-1.0, 1.0))) / 15.0
        }
        val asrAngle = -deg(atan(1.0 / (1.0 + tan(rad(abs(LAT - decl))))))
        fun min(hour: Double) = ((fixHour(hour) * 60.0) + 2.0).roundToInt()
        return mapOf(
            Prayer.SUBUH to min(noon - hourAngle(20.0)),
            Prayer.DZUHUR to min(noon),
            Prayer.ASHAR to min(noon + hourAngle(asrAngle)),
            Prayer.MAGRIB to min(noon + hourAngle(0.833)),
            Prayer.ISYA to min(noon + hourAngle(18.0))
        )
    }

    /** Alarm berikutnya: dua kali per waktu shalat,
     * 15 lalu 10 menit sebelumnya. */
    fun next(nowMs: Long, zone: TimeZone = TimeZone.getDefault()):
        Triple<Prayer, Long, Int> {
        var best: Triple<Prayer, Long, Int>? = null
        for (add in 0..1) {
            val cal = Calendar.getInstance(zone).apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, add)
            }
            for ((prayer, minute) in minutes(cal)) {
                for (before in intArrayOf(15, 10)) {
                    val at = Calendar.getInstance(zone).apply {
                        timeInMillis = cal.timeInMillis
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                        add(Calendar.MINUTE, minute - before)
                    }.timeInMillis
                    if (at > nowMs &&
                        (best == null || at < best.second)) {
                        best = Triple(prayer, at, before)
                    }
                }
            }
        }
        return best ?: error("jadwal shalat tidak ditemukan")
    }

    private fun julian(y: Int, m: Int, d: Int): Double {
        var yy = y; var mm = m
        if (mm <= 2) { yy--; mm += 12 }
        val a = yy / 100
        val b = 2 - a + a / 4
        return (365.25 * (yy + 4716)).toInt() +
            (30.6001 * (mm + 1)).toInt() + d + b - 1524.5
    }
    private fun rad(x: Double) = Math.toRadians(x)
    private fun deg(x: Double) = Math.toDegrees(x)
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)
}

object PrayerReminder {
    private const val ACTION = "com.luwaklieuk.tunnel.action.PRAYER"
    private const val CHANNEL = "pengingat_shalat"
    private const val REQUEST = 32701

    fun exactAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = context.getSystemService(Context.ALARM_SERVICE)
            as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun schedule(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE)
            as? AlarmManager ?: return
        val pending = pendingIntent(context, null, 15)
        if (!AppSettingsStore.readPrayerReminderEnabled(context)) {
            am.cancel(pending); return
        }
        val (prayer, at, before) =
            PrayerTimes.next(System.currentTimeMillis())
        val pi = pendingIntent(context, prayer, before)
        runCatching {
            if (exactAllowed(context)) {
                am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                // Jujur: tanpa izin alarm tepat Android 12+,
                // alarm bisa bergeser beberapa menit.
                am.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    private fun pendingIntent(
        context: Context, prayer: Prayer?, before: Int
    ): PendingIntent {
        val intent = Intent(context, PrayerReceiver::class.java)
            .setAction(ACTION)
            .putExtra("prayer", prayer?.name)
            .putExtra("before", before)
        return PendingIntent.getBroadcast(
            context, REQUEST, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
    }

    fun notify(context: Context, prayer: Prayer, before: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(
                CHANNEL, "Pengingat shalat",
                NotificationManager.IMPORTANCE_HIGH).apply {
                description = "15 dan 10 menit sebelum waktu shalat"
                setSound(null, null)
            })
        }
        val open = PendingIntent.getActivity(
            context, REQUEST,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE)
        val text = "$before menit lagi masuk waktu sholat ${prayer.label}."
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pengingat shalat")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(REQUEST, notification) }
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED ->
                PrayerReminder.schedule(context)
            else -> {
                val prayer = runCatching {
                    Prayer.valueOf(
                        intent?.getStringExtra("prayer") ?: "")
                }.getOrNull()
                val before = intent?.getIntExtra("before", 15) ?: 15
                PrayerReminder.schedule(context)
                if (prayer != null &&
                    AppSettingsStore.readPrayerReminderEnabled(context)) {
                    PrayerReminder.notify(context, prayer, before)
                    // goAsync + wake lock: tanpa ini proses bisa
                    // dibunuh sistem sesudah onReceive kembali,
                    // teng-tong bunyi tapi suara cowok kepotong
                    // dan bunyi kedua hilang (bukti HP 0.3.34).
                    val pending = goAsync()
                    val wake = runCatching {
                        (context.getSystemService(
                            Context.POWER_SERVICE) as PowerManager)
                            .newWakeLock(
                                PowerManager.PARTIAL_WAKE_LOCK,
                                "luwaklieuk:pengingat-shalat")
                            .apply {
                                setReferenceCounted(false)
                                acquire(40_000L)
                            }
                    }.getOrNull()
                    var finished = false
                    val done = {
                        if (!finished) {
                            finished = true
                            runCatching { wake?.release() }
                            runCatching { pending.finish() }
                        }
                    }
                    if (before == 10) {
                        NotificationSound.playPrayerSequence(
                            context, prayer.secondOpeningRes,
                            prayer.randomClosingRes(), done)
                    } else {
                        NotificationSound.playPrayer(
                            context, prayer.firstRes, done)
                    }
                }
            }
        }
    }
}
