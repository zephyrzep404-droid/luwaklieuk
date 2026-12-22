package com.luwaklieuk.tunnel.core.tools

import android.content.Context
import com.luwaklieuk.tunnel.core.safeBoolean
import com.luwaklieuk.tunnel.core.safeString
import com.luwaklieuk.tunnel.core.safeStringSet

/** Mode split tunneling Per-app VPN (0.2.26, poin 4). */
enum class SplitMode {
    /** Semua aplikasi lewat VPN, daftar diabaikan. */
    ALL,
    /** Hanya aplikasi terpilih lewat VPN. */
    ONLY_SELECTED,
    /** Semua lewat VPN kecuali aplikasi terpilih. */
    EXCLUDE_SELECTED
}

/**
 * Snapshot pilihan split tunneling satu sesi CONNECT.
 * Dibaca sekali saat CONNECT dimulai; perubahan sesudahnya
 * berlaku CONNECT berikutnya, reconnect sesi yang sama
 * tetap memakai snapshot ini.
 */
data class SplitSelection(
    val mode: SplitMode = SplitMode.ALL,
    val packages: List<String> = emptyList()
) {
    /**
     * Daftar efektif buat VpnService.Builder: tepat satu dari
     * allowed/disallowed yang terisi (Android tidak mencampur
     * keduanya). Aplikasi sendiri selalu di luar TUN
     * (anti-loop core native): di ONLY ia cukup tidak masuk
     * allowed, di ALL/EXCLUDE ia masuk disallowed.
     * Mode terpilih dengan daftar kosong efektif = ALL,
     * disebut jujur di UI/log, tidak pura-pura.
     */
    fun builderLists(ownPackage: String): Pair<List<String>, List<String>> {
        val selected = packages.filter { it.isNotBlank() && it != ownPackage }
            .distinct()
        return when {
            mode == SplitMode.ONLY_SELECTED && selected.isNotEmpty() ->
                selected to emptyList()
            mode == SplitMode.EXCLUDE_SELECTED && selected.isNotEmpty() ->
                emptyList<String>() to (listOf(ownPackage) + selected)
            else -> emptyList<String>() to listOf(ownPackage)
        }
    }

    /** True bila mode terpilih tapi daftar kosong (efektif ALL). */
    val emptySelectionFallsBackToAll: Boolean
        get() = mode != SplitMode.ALL && packages.none { it.isNotBlank() }
}

/**
 * Penyimpanan pilihan Per-app VPN di SharedPreferences.
 *
 * Dipakai Tools (AppPickerScreen) untuk menyimpan pilihan pengguna,
 * dan dibaca saat CONNECT untuk memutuskan aplikasi mana saja
 * yang lewat VPN. Satu sumber konstanta supaya kunci tidak
 * tercerai-berai.
 *
 * Migrasi 0.2.26: toggle lama ON -> ONLY_SELECTED, OFF -> ALL;
 * daftar centang lama tetap tersimpan apa adanya.
 */
object PerAppVpnStore {
    const val PREFS_NAME = "luwaklieuk_prefs"
    const val KEY_SELECTED_PACKAGES = "per_app_vpn_pkgs"
    const val KEY_PER_APP_VPN_ENABLED = "per_app_vpn_enabled"
    const val KEY_SPLIT_MODE = "per_app_vpn_mode"

    fun readMode(context: Context): SplitMode {
        val prefs = context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
        val raw = prefs.safeString(KEY_SPLIT_MODE, null)
        if (raw != null) {
            return runCatching { SplitMode.valueOf(raw) }
                .getOrDefault(SplitMode.ALL)
        }
        // Belum pernah disimpan mode baru: migrasikan toggle lama.
        return if (prefs.safeBoolean(KEY_PER_APP_VPN_ENABLED, false)) {
            SplitMode.ONLY_SELECTED
        } else {
            SplitMode.ALL
        }
    }

    fun saveMode(context: Context, mode: SplitMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SPLIT_MODE, mode.name)
            // Kunci lama diselaraskan supaya pembaca lama
            // (kalau ada) tidak melihat status basi.
            .putBoolean(
                KEY_PER_APP_VPN_ENABLED,
                mode != SplitMode.ALL
            )
            .apply()
    }

    /** Package name aplikasi yang dipilih. */
    fun readSelectedPackages(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .safeStringSet(KEY_SELECTED_PACKAGES, emptySet())

    fun saveSelectedPackages(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SELECTED_PACKAGES, packages)
            .apply()
    }

    /** Snapshot mode + daftar buat satu CONNECT. */
    fun readSelection(context: Context): SplitSelection = SplitSelection(
        mode = readMode(context),
        packages = readSelectedPackages(context).sorted()
    )
}
