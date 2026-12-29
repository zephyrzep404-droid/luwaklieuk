# OpenVPN native — OpenVPN3 (MPL-2.0) + JNI sendiri

> **Status 0.1.20 (2026-12-14):** engine OpenVPN native
> terpasang dan jalurnya tersambung penuh di kode (mode
> ke-10 ber-engine nyata; saat itu kerangka tersisa UDP
> Custom + Psiphon — keduanya sekarang sudah dihapus,
> jadi totalnya tetap 10 mode dan semuanya nyata).
> Native `libopenvpn3.so` terbukti compile +
> link lokal kedua ABI (arm64-v8a, armeabi-v7a, API 24,
> c++_static, MinSizeRel, 0 warning; hanya 8 simbol JNI
> terekspos; strip 2,28 MB arm64 / 1,43 MB armv7, gzip
> ±0,89/0,76 MB). **Belum terverifikasi:** build CI,
> connect ke server OpenVPN asli, dan perilaku di HP user
> (Helio/Snapdragon). "Engine nyata" = kode benar-benar
> menghubungkan core/TUN, bukan sudah terbukti di perangkat.
> Status rilis terkini: `BUILD_STATUS.md`.

## Pilihan lisensi + pin source

OpenVPN3 dual-license **AGPL-3.0-only OR MPL-2.0** (dengan
openssl-exception). Luwaklieuk memilih **MPL-2.0**: file
OpenVPN3 tidak dimodifikasi; glue JNI tulisan sendiri di
`app/src/main/cpp-openvpn/` + `core/openvpn/`. Kode
ics-openvpn (GPL) tidak dipakai dan tidak disalin.

Empat tarball diunduh task Gradle `buildOpenVpn3` saat
build dengan pin URL + ukuran + SHA256 penuh (pola
`downloadHysteria`/`buildDnstt`); mismatch = build gagal
jujur. Biner dan source hasil unduhan tidak di-commit.

| Komponen | Versi/pin | Lisensi dipilih | Ukuran | SHA256 |
|---|---|---|---|---|
| OpenVPN3 | release/3.11.8, commit `4f3bdef73245d4ee9e8216c5d65baccc9568f6ef` | MPL-2.0 | 2.329.444 B | `ae9849055aabf9ac70885097c14aa7abbe00e80fc7703944fb0f7f0c5bfe425f` |
| Asio | 1.32.0 | Boost-1.0 | 2.857.719 B | `f1b94b80eeb00bb63a3c8cef5047d4e409df4d8a3fe502305976965827d95672` |
| OpenSSL | 3.5.10 LTS | Apache-2.0 | 53.337.293 B | `809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03` |
| LZ4 | 1.11.1 | BSD-2-Clause (lib) | 553.363 B | `683fed08a844ad012196381e40badf80c0bbe4962959761416d41c9e67d77ec7` |

Catatan: arsip codeload GitHub (OpenVPN3/Asio) hash-nya
tidak dijamin stabil selamanya; commit/tag pin adalah
jangkar. Hash mismatch berarti berhenti dan update pin
secara sadar, bukan mengabaikan verifikasi. Sejak 0.3.22
backend TLS OpenSSL statis per ABI (Configure
android-arm64/android-arm, API 24, no-shared/no-legacy),
menggantikan mbedTLS 3.6.8: profil VPN Gate yang sama
stabil di aplikasi resmi (OpenSSL) tetapi TUN masuk
berhenti 56 B di Luwaklieuk mbedTLS (bukti HP
2026-12-29). Belum terbukti sembuh sebelum tes HP.

**Kewajiban corresponding source (MPL-2.0):** source
OpenVPN3 yang dipakai adalah tarball terpin di atas tanpa
modifikasi; glue Luwaklieuk ada di repo
(`app/src/main/cpp-openvpn/`, `core/openvpn/`). Bila kelak
file OpenVPN3 dimodifikasi, modifikasi itu wajib
disediakan sebagai corresponding source dan dicatat di
sini + halaman Lisensi & Tentang di app (drawer >
TENTANG). Atribusi deps juga ada di halaman itu.

## Build

`buildOpenVpn3` di `app/build.gradle.kts`: unduh + ekstrak
ke `app/build/openvpn-work/`, CMake per ABI memakai NDK
yang sama dengan `findNdkClang` (toolchain diturunkan dari
path clang), `-DCMAKE_POLICY_VERSION_MINIMUM=3.5` sebagai
pengaman CMake 4.x runner, hasil `libopenvpn3.so` ke
`build/generated/openvpnJniLibs/<abi>/` (jniLibs srcDir,
`preBuild` + `merge*JniLibFolders` dependsOn, inputs pin +
file glue, outputs kedua .so). `libopenvpn3.so` sengaja
**tidak** masuk `keepDebugSymbols` — AGP men-strip-nya
otomatis (beda dengan biner subprocess Hysteria/dnstt yang
byte-nya harus persis). CMake/make harus ada di PATH mesin
build (runner ubuntu-latest menyediakannya); tidak ada =
gagal jujur. Estimasi APK: ±+1,65 MB unduhan kedua ABI
(gzip), ±+3,7 MB terekstrak sesudah install
(useLegacyPackaging).

Wrapper CMake (`cpp-openvpn/CMakeLists.txt`) merakit target
static `ovpncli` dari `client/ovpncli.cpp` +
`openvpn/crypto/data_epoch.cpp` karena upstream tidak
menyediakan target static Android. Defines:
`ASIO_STANDALONE USE_ASIO HAVE_LZ4 USE_OPENSSL`.
`-fvisibility=hidden` + version script: hanya simbol JNI
`OpenVpnNative` yang terekspos.

## Arsitektur runtime

Jalur OpenVPN **tidak** lewat establishTun + hev + SOCKS.
Core OpenVPN3 memegang TUN sendiri:

```
Home CONNECT
 -> LuwakVpnService (cabang OPEN_VPN, non-hev)
 -> OpenVpnEngine.start (thread background service)
    preflight -> sanitize -> host TUN dari service
    -> eval_config -> provide_creds -> connect() core
       di thread native (blocking di sana)
    -> Started HANYA sesudah event CONNECTED
       (latch + timeout 90 dtk + stop flag)
 -> callback core (thread native):
    event/log -> log UI + status service
    socket_protect(fd) -> VpnService.protect(fd) WAJIB
    tun_builder_* -> kumpulkan state -> Builder.establish()
                     .detachFd() diserahkan ke core
 -> statistik native core dipolling service (format sama
    dengan hev: tx=upload, rx=download)
 -> RECONNECTING/CONNECTED lagi/sesi berakhir sesudah
    CONNECTED diteruskan ke service (status jujur)
 -> stop: core berhenti, destroy sesi native di thread
    latar (teardown service asinkron, tanpa ANR)
```

Semua string menyeberang JNI sebagai `ByteArray` UTF-8.
Callback Kotlin yang melempar exception dibersihkan di
sisi native; core menerima default jujur (false/-1/null).

### TUN Builder dari push server

Host service mengumpulkan: alamat v4/v6, route eksplisit,
reroute gateway (termasuk flag emulasi exclude-route core:
route include-only dari core dipakai apa adanya, host tidak
menambah default route sendiri), exclude route (default
route dikurangi prefix terlarang lewat prefix splitting
generik v4+v6), DNS push + search domain, MTU (di-clamp
576–9000 dengan log), session name, allowedApps per-app
VPN, allowFamily, proxy push (PAC/HTTP diterapkan API 29+,
HTTPS/WINS dicatat tidak diterapkan). TUN tidak di-persist
antar reconnect (`tunPersist=false`): reconnect membangun
Builder ulang dari push terbaru.

Keputusan DNS (selalu di-log): toggle Cloudflare ON = DNS
push diganti 1.1.1.1/1.0.0.1; OFF = DNS push server; tanpa
push = DNS config; terakhir fallback 1.1.1.1.

### Config core

`compressionMode=asym` (LZ4 downlink saja), cipher
non-preferred diizinkan (AES-CBC profil penyedia jalan),
legacy algorithms (BF/DES/RC2) tidak diaktifkan,
`googleDnsFallback=false` (tidak ada DNS diam-diam),
`retryOnAuthFailed=false`, `connTimeout=0` (core retry;
connect pertama dibatasi latch engine 90 detik, sesudah
CONNECTED reconnect dikelola core).

## Batas jujur / ditolak presisi

Preflight engine menolak sebelum core disentuh: profil
kosong, `dev tap`, referensi file eksternal
(ca/cert/key/pkcs12/tls-auth/tls-crypt/dll — pakai inline),
`comp-lzo`/`compress lzo` (LZO tidak dibangun: lzo2
GPL-2.0 konflik jalur MPL), cipher BF-CBC/CAST5/RC2 (tidak
tidak dibangun tanpa legacy provider). Sesudah eval core menolak jujur: profil
tidak valid (pesan core apa adanya), External PKI
(cert/key Android Keystore belum didukung), static
challenge dan dynamic challenge (UI challenge belum ada),
private key berpassword (field belum ada), username/
password auth-user-pass kosong.

Lainnya: proxy host di config Luwaklieuk tidak diterapkan
ke OpenVPN (proxy hanya dari direktif `http-proxy` profil;
kredensial proxy diteruskan). Payload/SNI/Custom IP tidak
dipakai mode ini (di-log). DCO mati (butuh kernel module,
normal di Android). `allowLocalLanAccess` mati: jaringan
lokal tidak dikecualikan dari VPN.

## Yang masih harus dibuktikan

1. Build CI hijau (Gradle task + compile Kotlin pertama).
2. APK terpasang, `libopenvpn3.so` termuat kedua ABI.
3. CONNECT ke server OpenVPN asli (UDP + TCP, auth-user-pass
   + cert) di HP user: TUN naik, trafik mengalir, DNS
   sesuai keputusan, statistik bergerak arah benar.
4. Batal saat CONNECTING, disconnect saat CONNECTED,
   reconnect server (RECONNECTING -> CONNECTED), izin VPN
   dicabut, per-app VPN, toggle Cloudflare ON/OFF.
