package com.luwaklieuk.tunnel

import android.app.Application
import com.luwaklieuk.tunnel.core.CrashLog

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
    }
}
