package com.luwaklieuk.tunnel.core.notifications

// File ini SENGAJA dikosongkan di 0.1.67.
//
// Dulu berisi NotificationStore + AppNotification: daftar
// notifikasi dalam aplikasi yang halamannya sudah tidak
// terjangkau, tapi datanya masih ditulis (koneksi
// gagal/terhubung/terputus, impor, crash). Keputusan user
// 2026-12-16: hapus total — semua penulisnya dicabut,
// unread + badge ikut hilang, laporan crash diarahkan ke
// LOG Home. Data lama di SharedPreferences dibiarkan
// begitu saja (tidak dibaca lagi, tidak mengganggu).
//
// File tidak dihapus dari repo karena snapshot-push tidak
// bisa menghapus file di GitHub; isinya tinggal komentar
// ini supaya tidak ada store mati yang ikut ter-compile.
