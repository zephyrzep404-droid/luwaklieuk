package com.luwaklieuk.tunnel.core.history

import android.content.Context
import com.luwaklieuk.tunnel.core.safeString
import org.json.JSONArray
import org.json.JSONObject

/**
 * Riwayat koneksi (0.1.47): satu entri per sesi yang
 * benar-benar CONNECTED — waktu mulai/selesai, nama
 * konfig, mode, trafik naik/turun, alasan berakhir.
 * Maks [MAX_ENTRIES] terbaru di SharedPreferences.
 * Tidak menyimpan kredensial/host — hanya label yang
 * sudah terlihat user di Home.
 */
data class ConnectionHistoryEntry(
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val configName: String,
    val modeLabel: String,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val endReason: String
) {
    val durationMillis: Long
        get() = (endedAtMillis - startedAtMillis).coerceAtLeast(0)
}

object ConnectionHistoryStore {

    private const val PREFS_NAME = "luwaklieuk_history"
    private const val KEY_ENTRIES = "entries"
    private const val MAX_ENTRIES = 50

    fun load(context: Context): List<ConnectionHistoryEntry> =
        runCatching {
            val raw = context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .safeString(KEY_ENTRIES, "") ?: ""
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        ConnectionHistoryEntry(
                            startedAtMillis = obj.optLong("started_at"),
                            endedAtMillis = obj.optLong("ended_at"),
                            configName = obj.optString("config_name"),
                            modeLabel = obj.optString("mode_label"),
                            uploadBytes = obj.optLong("upload_bytes"),
                            downloadBytes = obj.optLong("download_bytes"),
                            endReason = obj.optString("end_reason")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

    /** Tambah entri terbaru di depan; kegagalan diam saja. */
    fun add(context: Context, entry: ConnectionHistoryEntry) {
        runCatching {
            val entries = (listOf(entry) + load(context))
                .take(MAX_ENTRIES)
            val array = JSONArray()
            for (item in entries) {
                array.put(
                    JSONObject()
                        .put("started_at", item.startedAtMillis)
                        .put("ended_at", item.endedAtMillis)
                        .put("config_name", item.configName)
                        .put("mode_label", item.modeLabel)
                        .put("upload_bytes", item.uploadBytes)
                        .put("download_bytes", item.downloadBytes)
                        .put("end_reason", item.endReason)
                )
            }
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ENTRIES, array.toString())
                .apply()
        }
    }

    fun clear(context: Context) {
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_ENTRIES)
                .apply()
        }
    }
}
