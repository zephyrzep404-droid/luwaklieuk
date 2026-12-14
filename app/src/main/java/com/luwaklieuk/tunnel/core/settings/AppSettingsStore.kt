package com.luwaklieuk.tunnel.core.settings

import android.content.Context

/**
 * Penyimpanan toggle drawer PENGATURAN di SharedPreferences
 * (0.1.12): DNS Cloudflare 1.1.1.1 + Panel Log Mini.
 *
 * State toggle yang tampil tetap milik HomeViewModel
 * (customDnsEnabled / logOverlayEnabled, default OFF);
 * store ini hanya persistensinya. MainActivity membaca
 * nilai tersimpan saat aplikasi dibuka dan menyinkronkan
 * ViewModel ke nilai itu, lalu menulis balik setiap
 * perubahan toggle. Default keduanya OFF — sama seperti
 * HomeUiState, tidak ada perubahan perilaku untuk user
 * yang belum pernah menyalakan toggle-nya.
 *
 * File prefs yang sama dengan PerAppVpnStore
 * ("luwaklieuk_prefs") supaya tidak ada file prefs baru
 * yang tercerai; kuncinya sendiri-sendiri.
 */
object AppSettingsStore {
    const val PREFS_NAME = "luwaklieuk_prefs"
    const val KEY_CUSTOM_DNS_ENABLED = "custom_dns_enabled"
    const val KEY_LOG_PANEL_MINI_ENABLED = "log_panel_mini_enabled"
    const val KEY_AUTO_PING_ENABLED = "auto_ping_enabled"
    const val KEY_AUTO_PING_INTERVAL_SEC = "auto_ping_interval_sec"

    /** Pilihan interval ping otomatis (detik) di Pengaturan. */
    val AUTO_PING_INTERVALS_SEC = listOf(5, 10, 30, 60)
    const val AUTO_PING_DEFAULT_INTERVAL_SEC = 10

    /** Toggle DNS Cloudflare 1.1.1.1 tersimpan (default OFF). */
    fun readCustomDnsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CUSTOM_DNS_ENABLED, false)

    fun saveCustomDnsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CUSTOM_DNS_ENABLED, enabled)
            .apply()
    }

    /** Toggle Panel Log Mini tersimpan (default OFF). */
    fun readLogPanelMiniEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LOG_PANEL_MINI_ENABLED, false)

    fun saveLogPanelMiniEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOG_PANEL_MINI_ENABLED, enabled)
            .apply()
    }

    /**
     * Ping otomatis ke log saat Connected (0.1.30, mandat
     * user): default ON supaya langsung berjalan; bisa
     * dimatikan di drawer PENGATURAN. Service membaca nilai
     * ini tiap siklus, jadi perubahan saat terhubung
     * langsung berlaku tanpa reconnect.
     */
    fun readAutoPingEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_PING_ENABLED, true)

    fun saveAutoPingEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_PING_ENABLED, enabled)
            .apply()
    }

    /** Interval ping otomatis tersimpan (detik, salah satu
     * [AUTO_PING_INTERVALS_SEC]; nilai asing -> default). */
    fun readAutoPingIntervalSec(context: Context): Int {
        val stored = context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_AUTO_PING_INTERVAL_SEC, AUTO_PING_DEFAULT_INTERVAL_SEC)
        return if (stored in AUTO_PING_INTERVALS_SEC) {
            stored
        } else {
            AUTO_PING_DEFAULT_INTERVAL_SEC
        }
    }

    fun saveAutoPingIntervalSec(context: Context, intervalSec: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AUTO_PING_INTERVAL_SEC, intervalSec)
            .apply()
    }
}
