package com.luwaklieuk.tunnel

import android.app.Application
import com.luwaklieuk.tunnel.core.CrashLog
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.sound.PrayerReminder
import com.luwaklieuk.tunnel.ui.i18n.AppLanguage
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n

/**
 * Application Luwaklieuk (0.1.34) — sengaja seminimal
 * mungkin: hanya memasang pencatat crash (CrashLog) sedini
 * mungkin, sebelum MainActivity/service apa pun jalan,
 * supaya crash startup berikutnya tercatat dan bisa
 * ditampilkan ke user pada pembukaan sesudahnya. Inisialisasi
 * lain tetap di MainActivity.onCreate seperti sebelumnya;
 * tidak ada perilaku baru selain pencatatan crash.
 */
class LuwakApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { CrashLog.install(this) }
        runCatching { PrayerReminder.schedule(this) }
        // Batch 4 point 28: bahasa tersimpan dimuat
        // sedini Application supaya widget/tile/service
        // yang mulai tanpa MainActivity tetap menghormati
        // pilihan English/Indonesia user.
        runCatching {
            LuwakI18n.language = runCatching {
                AppLanguage.valueOf(
                    AppSettingsStore.readAppLanguage(this)
                )
            }.getOrDefault(AppLanguage.SYSTEM)
        }
    }
}
