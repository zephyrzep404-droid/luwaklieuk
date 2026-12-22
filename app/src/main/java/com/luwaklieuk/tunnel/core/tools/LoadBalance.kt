package com.luwaklieuk.tunnel.core.tools

import android.content.Context
import com.luwaklieuk.tunnel.core.safeBoolean
import com.luwaklieuk.tunnel.core.safeString

/**
 * Load Balance dua profil (0.2.28, poin 8).
 *
 * JUJUR soal cara kerja: engine Luwaklieuk satu sesi tunnel,
 * jadi dua profil TIDAK jalan bersamaan dan bandwidth tidak
 * digabung. Yang nyata: CONNECT memilih profil utama menurut
 * strategi, dan bila profil utama gagal menghubungkan,
 * profil kedua dicoba sekali otomatis (failover) dengan
 * catatan di log. Nama strategi menyebut persis itu.
 */
enum class LoadBalanceStrategy(val label: String) {
    /** Profil A dulu, gagal -> profil B sekali. */
    FAILOVER("Failover A→B"),

    /** Ping terakhir lebih kecil dulu; yang belum ada ping
     * dianggap paling lambat. Gagal -> yang lain sekali. */
    FASTEST("Tercepat dulu"),

    /** Gantian tiap CONNECT: A, B, A, B... Gagal -> yang
     * lain sekali. */
    ALTERNATE("Bergantian")
}

data class LoadBalanceSettings(
    val enabled: Boolean = false,
    val profileAId: String? = null,
    val profileBId: String? = null,
    val strategy: LoadBalanceStrategy =
        LoadBalanceStrategy.FAILOVER,
    /** Giliran berikutnya untuk strategi Bergantian. */
    val alternateNextIsB: Boolean = false
) {
    /** Siap dipakai: aktif + dua profil berbeda terpilih. */
    val ready: Boolean
        get() = enabled && profileAId != null &&
            profileBId != null && profileAId != profileBId
}

/**
 * Pilihan murni profil utama (true = A utama).
 * Ping null = belum terukur, dianggap tak terbatas.
 */
fun loadBalancePrimaryIsA(
    strategy: LoadBalanceStrategy,
    pingAMs: Int?,
    pingBMs: Int?,
    alternateNextIsB: Boolean
): Boolean = when (strategy) {
    LoadBalanceStrategy.FAILOVER -> true
    LoadBalanceStrategy.ALTERNATE -> !alternateNextIsB
    LoadBalanceStrategy.FASTEST -> {
        val a = pingAMs ?: Int.MAX_VALUE
        val b = pingBMs ?: Int.MAX_VALUE
        a <= b
    }
}

object LoadBalanceStore {
    private const val PREFS = "luwaklieuk_load_balance"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_A = "profile_a"
    private const val KEY_B = "profile_b"
    private const val KEY_STRATEGY = "strategy"
    private const val KEY_ALT_NEXT_B = "alternate_next_b"

    fun read(context: Context): LoadBalanceSettings =
        runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            LoadBalanceSettings(
                enabled = prefs.safeBoolean(KEY_ENABLED, false),
                profileAId = prefs.safeString(KEY_A, null)
                    ?.takeIf { it.isNotBlank() },
                profileBId = prefs.safeString(KEY_B, null)
                    ?.takeIf { it.isNotBlank() },
                strategy = runCatching {
                    LoadBalanceStrategy.valueOf(
                        prefs.safeString(KEY_STRATEGY, null)
                            ?: LoadBalanceStrategy.FAILOVER.name
                    )
                }.getOrDefault(LoadBalanceStrategy.FAILOVER),
                alternateNextIsB = prefs.safeBoolean(
                    KEY_ALT_NEXT_B, false
                )
            )
        }.getOrDefault(LoadBalanceSettings())

    fun save(context: Context, settings: LoadBalanceSettings) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, settings.enabled)
                .putString(KEY_A, settings.profileAId)
                .putString(KEY_B, settings.profileBId)
                .putString(KEY_STRATEGY, settings.strategy.name)
                .putBoolean(
                    KEY_ALT_NEXT_B, settings.alternateNextIsB
                )
                .apply()
        }
    }
}
