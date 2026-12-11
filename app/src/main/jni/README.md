# Native tun2socks (hev-socks5-tunnel)

`hev-socks5-tunnel/` adalah source C hev-socks5-tunnel (heiher),
di-vendor ke repo ini supaya build jalan dari clone biasa dan
snapshot GitHub (text-only) tetap membawa source-nya.

- Upstream: https://github.com/heiher/hev-socks5-tunnel
- Versi: 2.21.0, commit `74a76b9eca60f34b72f333f8664d353a0c9adf20`
- Lisensi: MIT (lihat `hev-socks5-tunnel/LICENSE`, copyright hev)
- Yang di-vendor: `src/`, `third-part/yaml`, `third-part/lwip`,
  `third-part/hev-task-system`, `Android.mk`, `Application.mk`,
  `build.mk`, `LICENSE`, `conf/main.yml` (referensi format config).
  TIDAK di-vendor: `tests/`, `docker/`, `.github/`,
  `third-part/wintun/` (Windows saja, tidak dipakai di Android).

Build: Gradle `externalNativeBuild { ndkBuild { ... } }` di
`app/build.gradle.kts` memanggil `Android.mk` di folder ini,
yang include `hev-socks5-tunnel/Android.mk`. Hasilnya
`libhev-socks5-tunnel.so` per ABI, dimuat Kotlin lewat
`System.loadLibrary("hev-socks5-tunnel")`.

Butuh Android NDK (lihat `docs/TUN2SOCKS.md`). Tanpa NDK,
Gradle build gagal di native — app tidak bisa di-build sama
sekali sampai NDK terpasang, jadi jangan hapus folder ini
tanpa mengganti `externalNativeBuild` di Gradle.
