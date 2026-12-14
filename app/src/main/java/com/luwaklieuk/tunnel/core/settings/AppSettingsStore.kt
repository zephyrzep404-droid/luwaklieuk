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
}
