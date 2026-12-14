package com.luwaklieuk.tunnel.core.tools

import android.content.Context
import com.luwaklieuk.tunnel.core.safeBoolean
import com.luwaklieuk.tunnel.core.safeStringSet

/**
 * Penyimpanan pilihan Per-app VPN di SharedPreferences.
 *
 * Dipakai Tools (AppPickerScreen) untuk menyimpan pilihan pengguna,
 * dan dibaca LuwakVpnService saat connect untuk memutuskan aplikasi
 * mana saja yang lewat VPN. Satu sumber konstanta supaya kunci
 * tidak tercerai-berai di dua tempat.
 */
object PerAppVpnStore {
    const val PREFS_NAME = "luwaklieuk_prefs"
    const val KEY_SELECTED_PACKAGES = "per_app_vpn_pkgs"
    const val KEY_PER_APP_VPN_ENABLED = "per_app_vpn_enabled"

    /** Status ON/OFF toggle Per-app VPN (default OFF). */
    fun readEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .safeBoolean(KEY_PER_APP_VPN_ENABLED, false)

    fun saveEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PER_APP_VPN_ENABLED, enabled)
            .apply()
    }

    /** Package name aplikasi yang dipilih. Kosong = semua aplikasi lewat VPN. */
    fun readSelectedPackages(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .safeStringSet(KEY_SELECTED_PACKAGES, emptySet())

    fun saveSelectedPackages(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SELECTED_PACKAGES, packages)
            .apply()
    }
}
