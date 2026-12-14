package com.luwaklieuk.tunnel.core

import android.content.SharedPreferences

/**
 * Baca SharedPreferences yang TIDAK PERNAH melempar (0.1.34,
 * pertahanan crash startup sesudah install-over).
 *
 * getBoolean/getInt/getString/getLong/getStringSet bawaan
 * Android melempar ClassCastException bila tipe nilai yang
 * tersimpan beda dari yang diminta — mis. kunci yang ditulis
 * versi lama dengan tipe lain, atau file prefs rusak. Di
 * jalur startup (MainActivity.onCreate, komposisi pertama,
 * init ViewModel) satu lemparan seperti itu = aplikasi
 * mental keluar saat dibuka, tanpa log yang bisa dilihat
 * user. Helper di sini membaca lewat [SharedPreferences.all]
 * + cek tipe manual: tipe cocok dipakai, angka beda lebar
 * (Int/Long/Float) dikonversi, tipe asing/rusak jatuh ke
 * default. Nilai tersimpan tidak dihapus/diubah — hanya
 * dibaca aman.
 */
fun SharedPreferences.safeBoolean(key: String, default: Boolean): Boolean =
    runCatching { all[key] as? Boolean ?: default }.getOrDefault(default)

fun SharedPreferences.safeInt(key: String, default: Int): Int =
    runCatching { (all[key] as? Number)?.toInt() ?: default }
        .getOrDefault(default)

fun SharedPreferences.safeLong(key: String, default: Long): Long =
    runCatching { (all[key] as? Number)?.toLong() ?: default }
        .getOrDefault(default)

fun SharedPreferences.safeString(key: String, default: String?): String? =
    runCatching { all[key] as? String ?: default }.getOrDefault(default)

fun SharedPreferences.safeStringSet(
    key: String,
    default: Set<String>
): Set<String> = runCatching {
    (all[key] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: default
}.getOrDefault(default)
