package com.luwaklieuk.tunnel.core.settings

import android.content.Context
import com.luwaklieuk.tunnel.core.safeBoolean
import com.luwaklieuk.tunnel.core.safeInt
import com.luwaklieuk.tunnel.core.safeLong
import com.luwaklieuk.tunnel.core.safeString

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
/**
 * Pengaturan Keamanan & Koneksi (0.1.47, mock disetujui
 * user): kill switch, sambung ulang otomatis, keep-alive.
 * Default ketiganya ON sesuai mock; user bisa mematikan
 * di drawer PENGATURAN > Keamanan & Koneksi. Service
 * membaca ulang tiap kejadian, jadi perubahan langsung
 * berlaku tanpa restart aplikasi.
 */
/**
 * Pengaturan Log (0.1.50, mock disetujui user): hapus log
 * otomatis menurut batas baris + umur jam, keduanya diisi
 * sendiri pembuat/pengguna. Toggle OFF = perilaku lama
 * (cap tetap 1000 baris, tanpa batas umur).
 */
data class LogSettings(
    val autoDelete: Boolean = true,
    val maxLines: Int = 500,
    val maxAgeHours: Int = 24
) {
    fun sanitized(): LogSettings = copy(
        maxLines = maxLines.coerceIn(10, 10000),
        maxAgeHours = maxAgeHours.coerceIn(1, 8760)
    )
}

data class ConnectionSettings(
    val killSwitch: Boolean = true,
    val autoReconnect: Boolean = true,
    // Tolak QUIC cepat 0.2.71: AUTO/ALWAYS/OFF,
    // default AUTO (hanya SSH tanpa UDPGW).
    val quicRejectMode: String = "AUTO",
    // Tolak TCP IPv6 cepat 0.2.72: default ON, hanya
    // jalur SSH/SlowDNS (blackhole IPv6).
    val ipv6TcpRejectEnabled: Boolean = true
)

object AppSettingsStore {
    const val PREFS_NAME = "luwaklieuk_prefs"
    const val KEY_CUSTOM_DNS_ENABLED = "custom_dns_enabled"
    // Suara notifikasi 0.2.21 default ON.
    private const val KEY_NOTIFICATION_SOUND_ENABLED =
        "notification_sound_enabled"
    private const val KEY_NOTIFICATION_VOICE =
        "notification_voice"
    private const val KEY_PRAYER_REMINDER_ENABLED =
        "prayer_reminder_enabled"
    const val KEY_LOG_PANEL_MINI_ENABLED = "log_panel_mini_enabled_v2"

    // Kunci ping otomatis 0.1.30 (toggle + interval) —
    // hanya dibaca sekali untuk migrasi ke Auto Ping
    // 0.1.31 di readAutoPingSettings, tidak ditulis lagi.
    private const val KEY_AUTO_PING_ENABLED_LEGACY = "auto_ping_enabled"
    private const val KEY_AUTO_PING_INTERVAL_SEC_LEGACY =
        "auto_ping_interval_sec"

    // Kunci Auto Ping 0.1.31 (lihat AutoPingSettings).
    private const val KEY_AUTO_PING_MODE = "auto_ping_mode"
    private const val KEY_AUTO_PING_METHOD = "auto_ping_method"
    private const val KEY_AUTO_PING_STUN_HOST = "auto_ping_stun_host"
    private const val KEY_AUTO_PING_STUN_PORT = "auto_ping_stun_port"
    private const val KEY_AUTO_PING_URL = "auto_ping_url"
    private const val KEY_AUTO_PING_INTERVAL_SEC = "auto_ping_interval_sec_v2"
    private const val KEY_AUTO_PING_TIMEOUT_SEC = "auto_ping_timeout_sec"
    private const val KEY_AUTO_PING_FAIL_THRESHOLD =
        "auto_ping_fail_threshold"
    private const val KEY_AUTO_PING_RETRY_DELAY_SEC =
        "auto_ping_retry_delay_sec"
    private const val KEY_AUTO_PING_SHOW_REPORT =
        "auto_ping_show_report_in_log"

    // Kunci Keamanan & Koneksi 0.1.47.
    private const val KEY_KILL_SWITCH = "kill_switch_enabled"
    private const val KEY_AUTO_RECONNECT = "auto_reconnect_enabled"
    private const val KEY_QUIC_REJECT_MODE = "quic_reject_mode"
    private const val KEY_IPV6_TCP_REJECT =
        "ipv6_tcp_reject_enabled"

    // Kunci Pengaturan Log 0.1.50.
    private const val KEY_LOG_AUTO_DELETE = "log_auto_delete_enabled"
    private const val KEY_LOG_MAX_LINES = "log_max_lines"
    private const val KEY_LOG_MAX_AGE_HOURS = "log_max_age_hours"

    // Kunci bahasa UI 0.1.51 (SYSTEM/INDONESIA/ENGLISH).
    private const val KEY_APP_LANGUAGE = "app_language"
    private const val KEY_APP_THEME = "app_theme"

    // Kunci panel log mini 0.1.105: jumlah baris tampil
    // (25/50/75/100) + saklar utama Auto Ping di panel.
    private const val KEY_LOG_PANEL_MINI_COUNT =
        "log_panel_mini_count"
    private const val KEY_AUTO_PING_MASTER_ENABLED =
        "auto_ping_master_enabled"

    // Kunci buka-tutup kolom Home 0.1.54 (Trafik/CONNECTED).
    private const val KEY_HOME_TRAFFIC_EXPANDED =
        "home_traffic_expanded"
    private const val KEY_HOME_STATUS_EXPANDED =
        "home_status_expanded"
    private const val KEY_HOME_BANNER_EXPANDED =
        "home_banner_expanded"
    private const val KEY_HOME_LOG_EXPANDED =
        "home_log_expanded"
    // Cek update otomatis 0.2.18, diubah 0.2.20:
    // cek tiap aplikasi dibuka (tanpa jam cek
    // terakhir/batas harian); yang disimpan hanya
    // versionCode yang sudah diberitahukan lewat
    // dialog (Download/Nanti, versi itu saja).
    private const val KEY_UPDATE_DISMISSED_VERSION_CODE =
        "update_dismissed_version_code"

    private const val KEY_HOME_CARD_ORDER = "home_card_order"
    private const val KEY_HOME_CARDS_HIDDEN = "home_cards_hidden"

    fun readUpdateDismissedVersionCode(
        context: Context
    ): Int = runCatching {
        context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        ).safeInt(KEY_UPDATE_DISMISSED_VERSION_CODE, 0)
    }.getOrDefault(0)

    fun saveUpdateDismissedVersionCode(
        context: Context,
        versionCode: Int
    ) {
        context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        ).edit()
            .putInt(
                KEY_UPDATE_DISMISSED_VERSION_CODE,
                versionCode
            )
            .apply()
    }

    /** Id kartu Home yang bisa ditukar urutan/sembunyi (0.2.16). */
    val HOME_CARD_IDS = listOf("JALUR", "TRAFIK", "BANNER", "LOG")

    /** Parse urutan tersimpan: id asing/duplikat dibuang,
     * yang hilang ditambah di akhir urutan asal. */
    fun parseHomeCardOrder(stored: String?): List<String> {
        val parsed = stored?.split(",")?.map { it.trim() }
            ?.filter { it in HOME_CARD_IDS }?.distinct()
            .orEmpty()
        return parsed + HOME_CARD_IDS.filter { it !in parsed }
    }

    fun readHomeCardOrder(context: Context): List<String> =
        runCatching {
            parseHomeCardOrder(
                context.getSharedPreferences(
                    PREFS_NAME, Context.MODE_PRIVATE
                ).safeString(KEY_HOME_CARD_ORDER, null)
            )
        }.getOrDefault(HOME_CARD_IDS)

    fun saveHomeCardOrder(context: Context, order: List<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(
                KEY_HOME_CARD_ORDER,
                parseHomeCardOrder(order.joinToString(","))
                    .joinToString(",")
            )
            .apply()
    }

    fun readHomeCardsHidden(context: Context): Set<String> =
        runCatching {
            context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            ).safeString(KEY_HOME_CARDS_HIDDEN, null)
                ?.split(",")?.map { it.trim() }
                ?.filter { it in HOME_CARD_IDS }?.toSet()
                .orEmpty()
        }.getOrDefault(emptySet())

    fun saveHomeCardsHidden(
        context: Context,
        hidden: Set<String>
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(
                KEY_HOME_CARDS_HIDDEN,
                hidden.filter { it in HOME_CARD_IDS }
                    .joinToString(",")
            )
            .apply()
    }

    // Posisi logo MODE melayang 0.2.1: permil (0-1000)
    // dari lebar/tinggi Home, -1 = belum pernah digeser
    // (posisi awal kanan atas bekas pil Status OK).
    private const val KEY_MODE_FLOAT_X = "mode_float_x_permille"
    private const val KEY_MODE_FLOAT_Y = "mode_float_y_permille"

    /** Posisi logo MODE melayang tersimpan (permil),
     * null bila belum pernah digeser user. */
    fun readModeFloatPos(context: Context): Pair<Int, Int>? {
        val prefs = context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
        val x = prefs.safeInt(KEY_MODE_FLOAT_X, -1)
        val y = prefs.safeInt(KEY_MODE_FLOAT_Y, -1)
        return if (x in 0..1000 && y in 0..1000) x to y else null
    }

    fun saveModeFloatPos(context: Context, xPermille: Int, yPermille: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MODE_FLOAT_X, xPermille.coerceIn(0, 1000))
            .putInt(KEY_MODE_FLOAT_Y, yPermille.coerceIn(0, 1000))
            .apply()
    }

    /** Toggle DNS Cloudflare 1.1.1.1 tersimpan (default OFF). */
    fun readCustomDnsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .safeBoolean(KEY_CUSTOM_DNS_ENABLED, false)

    fun saveCustomDnsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CUSTOM_DNS_ENABLED, enabled)
            .apply()
    }

    /** Suara notifikasi CONNECTED/DISCONNECTED (0.2.21,
     * default ON, toggle drawer PENGATURAN). */
    fun readNotificationSoundEnabled(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeBoolean(KEY_NOTIFICATION_SOUND_ENABLED, true)
        }.getOrDefault(true)

    fun saveNotificationSoundEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_NOTIFICATION_SOUND_ENABLED, enabled)
            .apply()
    }

    /** Pilihan suara koneksi 0.3.27: FEMALE/MALE. */
    fun readNotificationVoice(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeString(KEY_NOTIFICATION_VOICE, "FEMALE")
        }.getOrDefault("FEMALE") ?: "FEMALE"

    fun saveNotificationVoice(context: Context, voice: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_NOTIFICATION_VOICE, voice).apply()
    }

    /** Pengingat shalat 0.3.27, default ON pilihan conk. */
    fun readPrayerReminderEnabled(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeBoolean(KEY_PRAYER_REMINDER_ENABLED, true)
        }.getOrDefault(true)

    fun savePrayerReminderEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PRAYER_REMINDER_ENABLED, enabled)
            .apply()
    }

    /** Toggle Panel Log Mini tersimpan (0.1.89 default ON,
     * kunci v2 supaya nilai OFF lama tidak menimpa default
     * baru; toggle drawer tetap bisa mematikan). */
    fun readLogPanelMiniEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .safeBoolean(KEY_LOG_PANEL_MINI_ENABLED, true)

    fun saveLogPanelMiniEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOG_PANEL_MINI_ENABLED, enabled)
            .apply()
    }

    /**
     * Pengaturan Auto Ping 0.1.31 tersimpan. Service
     * membaca ini tiap siklus, jadi perubahan di layar
     * Pengaturan saat terhubung langsung berlaku tanpa
     * reconnect.
     *
     * Migrasi dari ping otomatis 0.1.30: bila kunci mode
     * baru belum pernah ditulis, toggle lama ON (default)
     * menjadi Keep-alive + metode HTTP (perilaku lama
     * paling dekat) dengan interval lama; toggle OFF
     * menjadi Nonaktif. Nilai asing/rusak jatuh ke
     * default, tidak pernah membuat service crash.
     */
    fun readAutoPingSettings(context: Context): AutoPingSettings =
        // Pertahanan 0.1.34: dibaca saat komposisi pertama
        // (label drawer) + tiap siklus service — kegagalan
        // baca apa pun jatuh ke default, tidak pernah crash.
        runCatching { readAutoPingSettingsUnsafe(context) }
            .getOrDefault(AutoPingSettings())

    private fun readAutoPingSettingsUnsafe(
        context: Context
    ): AutoPingSettings {
        val prefs = context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
        val defaults = AutoPingSettings()
        val storedMode = prefs.safeString(KEY_AUTO_PING_MODE, null)
        if (storedMode == null) {
            val legacyEnabled = prefs.safeBoolean(
                KEY_AUTO_PING_ENABLED_LEGACY, true
            )
            val legacyInterval = prefs.safeInt(
                KEY_AUTO_PING_INTERVAL_SEC_LEGACY,
                AutoPingSettings.DEFAULT_INTERVAL_SEC
            )
            return defaults.copy(
                mode = if (legacyEnabled) {
                    AutoPingMode.KEEP_ALIVE
                } else {
                    AutoPingMode.OFF
                },
                intervalSec = legacyInterval
            ).sanitized()
        }
        return AutoPingSettings(
            mode = AutoPingMode.entries.firstOrNull {
                it.name == storedMode
            } ?: defaults.mode,
            method = AutoPingMethod.entries.firstOrNull {
                it.name == prefs.safeString(KEY_AUTO_PING_METHOD, null)
            } ?: defaults.method,
            stunHost = prefs.safeString(
                KEY_AUTO_PING_STUN_HOST, defaults.stunHost
            ) ?: defaults.stunHost,
            stunPort = prefs.safeInt(
                KEY_AUTO_PING_STUN_PORT, defaults.stunPort
            ),
            url = prefs.safeString(KEY_AUTO_PING_URL, defaults.url)
                ?: defaults.url,
            intervalSec = prefs.safeInt(
                KEY_AUTO_PING_INTERVAL_SEC, defaults.intervalSec
            ),
            timeoutSec = prefs.safeInt(
                KEY_AUTO_PING_TIMEOUT_SEC, defaults.timeoutSec
            ),
            failThreshold = prefs.safeInt(
                KEY_AUTO_PING_FAIL_THRESHOLD, defaults.failThreshold
            ),
            retryDelaySec = prefs.safeInt(
                KEY_AUTO_PING_RETRY_DELAY_SEC, defaults.retryDelaySec
            ),
            showReportInLog = prefs.safeBoolean(
                KEY_AUTO_PING_SHOW_REPORT, true
            )
        ).sanitized()
    }

    /** Simpan Auto Ping (dirapikan dulu ke rentang aman). */
    fun saveAutoPingSettings(
        context: Context,
        settings: AutoPingSettings
    ) {
        val safe = settings.sanitized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AUTO_PING_MODE, safe.mode.name)
            .putString(KEY_AUTO_PING_METHOD, safe.method.name)
            .putString(KEY_AUTO_PING_STUN_HOST, safe.stunHost)
            .putInt(KEY_AUTO_PING_STUN_PORT, safe.stunPort)
            .putString(KEY_AUTO_PING_URL, safe.url)
            .putInt(KEY_AUTO_PING_INTERVAL_SEC, safe.intervalSec)
            .putInt(KEY_AUTO_PING_TIMEOUT_SEC, safe.timeoutSec)
            .putInt(KEY_AUTO_PING_FAIL_THRESHOLD, safe.failThreshold)
            .putInt(KEY_AUTO_PING_RETRY_DELAY_SEC, safe.retryDelaySec)
            .putBoolean(KEY_AUTO_PING_SHOW_REPORT, safe.showReportInLog)
            .apply()
    }

    /** Pengaturan Keamanan & Koneksi tersimpan (default ON). */
    fun readConnectionSettings(context: Context): ConnectionSettings =
        runCatching {
            val prefs = context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            )
            ConnectionSettings(
                killSwitch = prefs.safeBoolean(KEY_KILL_SWITCH, true),
                autoReconnect = prefs.safeBoolean(
                    KEY_AUTO_RECONNECT, true
                ),
                quicRejectMode =
                    com.luwaklieuk.tunnel.core.net
                        .QuicRejectPolicy.sanitized(
                            prefs.safeString(
                                KEY_QUIC_REJECT_MODE, "AUTO"
                            )
                        ),
                ipv6TcpRejectEnabled = prefs.safeBoolean(
                    KEY_IPV6_TCP_REJECT, true
                )
            )
        }.getOrDefault(ConnectionSettings())

    /** Pengaturan Log tersimpan (default ON, 500 baris, 24 jam). */
    fun readLogSettings(context: Context): LogSettings =
        runCatching {
            val prefs = context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            )
            LogSettings(
                autoDelete = prefs.safeBoolean(KEY_LOG_AUTO_DELETE, true),
                maxLines = prefs.safeInt(KEY_LOG_MAX_LINES, 500),
                maxAgeHours = prefs.safeInt(KEY_LOG_MAX_AGE_HOURS, 24)
            ).sanitized()
        }.getOrDefault(LogSettings())

    fun saveLogSettings(context: Context, settings: LogSettings) {
        val safe = settings.sanitized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOG_AUTO_DELETE, safe.autoDelete)
            .putInt(KEY_LOG_MAX_LINES, safe.maxLines)
            .putInt(KEY_LOG_MAX_AGE_HOURS, safe.maxAgeHours)
            .apply()
    }

    /** Bahasa UI tersimpan (default SYSTEM = ikut HP). */
    fun readAppLanguage(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeString(KEY_APP_LANGUAGE, "SYSTEM") ?: "SYSTEM"
        }.getOrDefault("SYSTEM")

    /** Kolom Trafik Home terbuka (default true, 0.1.54). */
    fun readHomeTrafficExpanded(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeBoolean(KEY_HOME_TRAFFIC_EXPANDED, true)
        }.getOrDefault(true)

    fun saveHomeTrafficExpanded(context: Context, expanded: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HOME_TRAFFIC_EXPANDED, expanded)
            .apply()
    }

    /** Kolom CONNECTED Home terbuka (default true, 0.1.54). */
    fun readHomeStatusExpanded(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeBoolean(KEY_HOME_STATUS_EXPANDED, true)
        }.getOrDefault(true)

    fun saveHomeStatusExpanded(context: Context, expanded: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HOME_STATUS_EXPANDED, expanded)
            .apply()
    }

    /** Kolom Banner Promosi Home terbuka (default true, 0.1.89). */
    fun readHomeBannerExpanded(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeBoolean(KEY_HOME_BANNER_EXPANDED, true)
        }.getOrDefault(true)

    fun saveHomeBannerExpanded(context: Context, expanded: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HOME_BANNER_EXPANDED, expanded)
            .apply()
    }

    /** Panel Log Mini Home terbuka (default true, 0.1.111). */
    fun readHomeLogExpanded(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeBoolean(KEY_HOME_LOG_EXPANDED, true)
        }.getOrDefault(true)

    fun saveHomeLogExpanded(context: Context, expanded: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HOME_LOG_EXPANDED, expanded)
            .apply()
    }

    /** Jumlah baris Panel Log Mini tampil (0.1.105,
     * pilihan 25/50/75/100, default 25 seperti sebelumnya). */
    fun readLogPanelMiniCount(context: Context): Int =
        runCatching {
            val stored = context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            ).safeInt(KEY_LOG_PANEL_MINI_COUNT, 25)
            if (stored in setOf(25, 50, 75, 100)) stored else 25
        }.getOrDefault(25)

    fun saveLogPanelMiniCount(context: Context, count: Int) {
        val safe = if (count in setOf(25, 50, 75, 100)) count else 25
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_LOG_PANEL_MINI_COUNT, safe)
            .apply()
    }

    /** Saklar utama Auto Ping di Panel Log Mini (0.1.105,
     * default ON). OFF = ping otomatis berhenti sungguhan:
     * service mengecek ini SEBELUM timpaan toggle
     * Keep-alive/Sambung ulang Keamanan & Koneksi, jadi
     * tidak ada ping yang tetap jalan diam-diam. */
    fun readAutoPingMasterEnabled(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            ).safeBoolean(KEY_AUTO_PING_MASTER_ENABLED, true)
        }.getOrDefault(true)

    fun saveAutoPingMasterEnabled(
        context: Context,
        enabled: Boolean
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_PING_MASTER_ENABLED, enabled)
            .apply()
    }

    fun saveAppLanguage(context: Context, language: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_APP_LANGUAGE, language).apply()
    }

    /** Tema UI tersimpan (default DARK = Gelap bawaan utama, 0.2.15). */
    fun readAppTheme(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeString(KEY_APP_THEME, "DARK") ?: "DARK"
        }.getOrDefault("SYSTEM")

    fun saveAppTheme(context: Context, theme: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_APP_THEME, theme).apply()
    }

    fun saveConnectionSettings(
        context: Context,
        settings: ConnectionSettings
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_KILL_SWITCH, settings.killSwitch)
            .putBoolean(KEY_AUTO_RECONNECT, settings.autoReconnect)
            .putString(
                KEY_QUIC_REJECT_MODE,
                com.luwaklieuk.tunnel.core.net
                    .QuicRejectPolicy.sanitized(
                        settings.quicRejectMode
                    )
            )
            .putBoolean(
                KEY_IPV6_TCP_REJECT,
                settings.ipv6TcpRejectEnabled
            )
            .apply()
    }
}
