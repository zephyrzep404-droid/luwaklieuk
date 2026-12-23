# Urutan Release Luwaklieuk

Dokumen ini mengunci urutan release supaya dialog update
tidak pernah menunjuk file yang belum ada atau file yang
sudah dihapus. Ditulis Batch 5 release (0.2.49, point
30-37, 40, 41).

## Keadaan sekarang (jujur)

- Kode kandidat: **v0.2.59 (versionCode 259)**, Batch H1
  hapus mati aman. Belum rilis publik, belum terbukti
  di HP. (Dokumen diperbarui H1 point 25; sebelumnya
  basi di v0.2.49.)
- Release publik + `update.json`: masih **v0.2.30
  (versionCode 230)**, file arm64 (64-bit) di Sfile.
  Ini BENAR selama file release baru belum diupload:
  `update.json` tidak boleh di-bump sebelum file ada,
  dan file v0.2.30 tidak boleh dihapus sebelum manifest
  berpindah ke file baru.
- Ukuran release kandidat **belum terukur**. Angka yang
  ada baru debug arm64 v0.2.58 = 41.011.606 byte (CI run
  290). Ukuran release terukur dari log task
  `verifyReleaseArtifacts` saat workflow manual jalan
  (tiap file dicetak ukuran + SHA256-nya), bukan dari
  angka debug.

## Urutan release (tidak boleh dilompat)

1. Tes HP versi kandidat terakhir (gabungan batch yang
   menumpuk). Cadangkan Semua dulu bila pindah tanda
   tangan debug/release.
2. Pemilik repo menjalankan manual **Actions > Build APK
   > Run workflow**. Push ke `main` hanya membangun
   debug + unit test + lint; job release hanya pada Run
   workflow manual, dengan empat secret `LUWAK_*`
   (panduan `docs/SIGNING_RILIS.md`). Build release
   tanpa secret lengkap gagal keras di awal, termasuk
   lewat singkatan task Gradle lokal.
3. Artefak `luwaklieuk-release-apk` berisi file bernama
   jelas versi + ABI, contoh:
   `Luwaklieuk-v0.2.59-arm64-v8a-release.apk`,
   `Luwaklieuk-v0.2.59-armeabi-v7a-release.apk`,
   `Luwaklieuk-v0.2.59-universal-release.apk`.
   Tidak ada lagi duplikat universal bernama lama.
   Sebelum artefak diupload, task
   `verifyReleaseArtifacts` sudah memeriksa tiap APK
   release: `apksigner verify` lolos, sertifikat bukan
   debug, `zipalign` lolos, versionCode/Name cocok,
   tidak debuggable, ABI + ukuran + SHA256 tercetak di
   log. Gagal satu saja = run merah.
4. Upload file arm64 (dan armeabi-v7a bila diputuskan)
   ke Sfile. Label 64-bit dan 32-bit tidak boleh
   tertukar; catat ukuran + SHA256 tiap file dari log
   verifikasi.
5. Sesudah link Sfile terbukti bisa dibuka, baru bump
   `update.json` (skema di bawah), hitung notes maksimal
   500 karakter sebelum commit — parser app sekarang
   menolak notes kepanjangan, tidak memotong diam-diam.
6. Verifikasi `update.json` mentah (raw GitHub, lalu
   cermin jsDelivr bila perlu) sudah menyajikan nilai
   baru; cache publik bisa tertinggal beberapa menit.
7. Uji dialog update di HP versi lama: muncul sekali,
   tombol persis **Download**, file yang diunduh sesuai
   ABI HP itu. HP 32-bit tidak boleh menerima file
   64-bit dari dialog.
8. Baru sesudah manifest menunjuk file baru dan dialog
   terbukti, file Sfile lama boleh dihapus. File lama
   yang sengaja dibagikan untuk strategi dialog update
   tidak dihapus selama strategi itu jalan.

## Skema update.json (sejak 0.2.49)

Field lama tetap wajib supaya versi app lama tetap bisa
membaca manifest:

```json
{
  "versionCode": 259,
  "versionName": "0.2.59",
  "downloadUrl": "https://sfile.co/<file-arm64>",
  "downloadUrlArm64": "https://sfile.co/<file-arm64>",
  "downloadUrlArmeabiV7a": "https://sfile.co/<file-armeabi-v7a>",
  "sha256Arm64": "<64 hex SHA256 file arm64>",
  "sha256ArmeabiV7a": "<64 hex SHA256 file armeabi-v7a>",
  "sizeArm64": 33000000,
  "sizeArmeabiV7a": 34000000,
  "notes": "Catatan rilis, maksimal 500 karakter."
}
```

Aturan parser app (0.2.49+):

- `downloadUrl` lama = file 64-bit; app lama hanya
  membaca field itu. App baru memilih
  `downloadUrlArm64` / `downloadUrlArmeabiV7a` mengikuti
  ABI HP. HP 32-bit yang menerima manifest lama tanpa
  field per-ABI melihat peringatan dan tombol Download
  dimatikan, bukan mengunduh file 64-bit.
- Host unduhan allowlist: hanya `sfile.co`. Host lain
  membuat manifest ditolak. Pindah host unduhan kelak
  butuh update app dulu — itu harga allowlist, disebut
  apa adanya.
- `sha256*` harus 64 hex dan `size*` angka positif bila
  ada; bentuk salah = manifest ditolak. Hash/ukuran
  ditampilkan di dialog update untuk dicek manual
  sesudah unduh. App membuka tautan di browser, jadi
  app tidak mengklaim memverifikasi file hasil unduhan.
- Tidak ada pemotongan diam-diam: notes > 500 karakter,
  versionName > 32 karakter, atau URL > 512 karakter =
  manifest ditolak.

## CI: test dan lint (point 41)

Workflow `.github/workflows/build-apk.yml` (lokal dan
remote sama, terbukti dari run hijau terakhir): push ke
`main` menjalankan `testDebugUnitTest` lalu
`assembleDebug`; Run workflow manual menambah job
release `assembleRelease`. Sejak 0.2.49 `lintDebug`
diikat ke `testDebugUnitTest` dari `app/build.gradle.kts`
supaya lint ikut jalan di CI tanpa edit workflow.
Lint masih baseline laporan (`abortOnError = false`):
temuan lama tidak memblokir batch, tapi laporannya
dihasilkan. Menjadikan lint gerbang merah adalah
keputusan terpisah sesudah baseline dibaca.
