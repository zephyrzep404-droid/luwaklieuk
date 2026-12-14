package com.luwaklieuk.tunnel.core.notifications

import android.content.Context
import android.content.SharedPreferences
import com.luwaklieuk.tunnel.core.safeLong
import com.luwaklieuk.tunnel.core.safeString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Penyimpan notifikasi di dalam aplikasi — BUKAN notice sementara.
 *
 * - Daftar tersimpan di SharedPreferences (maks 50 terbaru) supaya
 *   tidak hilang saat aplikasi ditutup.
 * - Satu string, pemisah record \u001E dan pemisah field \u001F;
 *   kedua pemisah + backslash di-escape di teks supaya judul/pesan
 *   apa pun aman disimpan.
 * - unreadCount = notifikasi dengan timestamp > terakhir kali
 *   markAllRead() dipanggil (disimpan juga di SharedPreferences).
 *
 * init(context) dipanggil MainActivity.onCreate. Kalau belum
 * di-init, add() tetap jalan (hanya di memori) supaya ViewModel
 * yang merekam event tidak crash — persistensi menyusul setelah
 * init.
 */
data class AppNotification(
    val title: String,
    val message: String,
    val timestampMillis: Long
)

object NotificationStore {

    private const val PREFS_NAME = "luwaklieuk_notifications"
    private const val KEY_ITEMS = "items"
    private const val KEY_LAST_READ = "last_read_millis"
    private const val MAX_ITEMS = 50

    private const val RECORD_SEP = '\u001E'
    private const val FIELD_SEP = '\u001F'

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private var prefs: SharedPreferences? = null
    private var lastReadMillis: Long = 0L

    fun init(context: Context) {
        // Pertahanan 0.1.34: init di jalur startup tidak
        // boleh melempar (prefs rusak/tipe asing) — daftar
        // kosong lebih baik daripada aplikasi mental keluar.
        runCatching {
            prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            lastReadMillis = prefs?.safeLong(KEY_LAST_READ, 0L) ?: 0L
            _notifications.value =
                decode(prefs?.safeString(KEY_ITEMS, "") ?: "")
            refreshUnread()
        }
    }

    /** Rekam satu event. Terbaru di atas. */
    fun add(title: String, message: String) {
        val item = AppNotification(title, message, System.currentTimeMillis())
        val updated = (listOf(item) + _notifications.value).take(MAX_ITEMS)
        _notifications.value = updated
        refreshUnread()
        persist()
    }

    /** Dipanggil saat layar notifikasi dibuka: semua jadi terbaca. */
    fun markAllRead() {
        lastReadMillis = System.currentTimeMillis()
        _unreadCount.value = 0
        prefs?.edit()?.putLong(KEY_LAST_READ, lastReadMillis)?.apply()
    }

    private fun refreshUnread() {
        _unreadCount.value = _notifications.value.count { it.timestampMillis > lastReadMillis }
    }

    private fun persist() {
        prefs?.edit()?.putString(KEY_ITEMS, encode(_notifications.value))?.apply()
    }

    private fun encode(items: List<AppNotification>): String =
        items.joinToString(RECORD_SEP.toString()) { item ->
            listOf(item.title, item.message, item.timestampMillis.toString())
                .joinToString(FIELD_SEP.toString()) { escape(it) }
        }

    private fun decode(raw: String): List<AppNotification> {
        if (raw.isEmpty()) return emptyList()
        val items = mutableListOf<AppNotification>()
        for (record in raw.split(RECORD_SEP)) {
            val fields = record.split(FIELD_SEP)
            if (fields.size != 3) continue
            val timestamp = fields[2].toLongOrNull() ?: continue
            items.add(AppNotification(unescape(fields[0]), unescape(fields[1]), timestamp))
        }
        return items.sortedByDescending { it.timestampMillis }.take(MAX_ITEMS)
    }

    /** Escape backslash dulu, baru kedua pemisah. */
    private fun escape(text: String): String {
        val out = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '\\' -> out.append("\\\\")
                RECORD_SEP -> out.append("\\e")
                FIELD_SEP -> out.append("\\f")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    private fun unescape(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    '\\' -> out.append('\\')
                    'e' -> out.append(RECORD_SEP)
                    'f' -> out.append(FIELD_SEP)
                    else -> {
                        out.append('\\')
                        out.append(text[i + 1])
                    }
                }
                i += 2
            } else {
                out.append(ch)
                i += 1
            }
        }
        return out.toString()
    }
}
