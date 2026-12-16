package com.luwaklieuk.tunnel.core.logo

// File ini SENGAJA dikosongkan di 0.1.67.
//
// Dulu berisi LuwakLogoData: PNG logo 512x512 yang sama
// persis (sha256 identik, terverifikasi) disimpan dua
// kali — Base64 di dex lewat file ini DAN drawable
// luwak_logo dari app/src/main/logo-b64 (di-decode Gradle
// saat build, dipakai adaptive launcher icon). Salinan
// dex dibuang: splash/Home/header/drawer sekarang memakai
// painterResource(R.drawable.luwak_logo), gambar yang
// sama persis, APK lebih kecil ±384 KB sebelum kompresi.
//
// File tidak dihapus dari repo karena snapshot-push tidak
// bisa menghapus file di GitHub; isinya tinggal komentar
// ini supaya tidak ada data mati yang ikut ter-compile.
