# Signing Rilis Luwaklieuk (rahasia, jangan commit)

APK debug yang beredar sekarang ditandatangani keystore debug
publik di repo. Itu aman untuk tes sendiri, tapi siapa pun bisa
membuat APK lain yang dianggap update sah. Sebelum APK dibagikan
ke orang lain / Play Store, pakai keystore rilis rahasia milik
pemilik repo.

## Yang TIDAK boleh dilakukan

- Jangan commit file `.jks`/`.keystore` atau password-nya ke repo
  (`.gitignore` sudah memblokir `*.jks`/`*.keystore`).
- Jangan kirim keystore/password lewat chat.
- Jangan sampai hilang: keystore rilis yang hilang = tidak bisa
  update aplikasi yang sama selamanya (Play Store pun menolak).

## Langkah pemilik (sekali saja)

1. Buat keystore di komputer sendiri:

   ```
   keytool -genkeypair -v -keystore luwaklieuk-release.jks \
     -alias luwaklieuk -keyalg RSA -keysize 2048 \
     -validity 10000
   ```

   Isi password kuat, catat di tempat aman (password manager),
   backup file `.jks` di dua tempat terpisah.

2. Ubah file jadi Base64 (satu baris):

   - Linux/macOS: `base64 -w0 luwaklieuk-release.jks`
   - Windows PowerShell:
     `[Convert]::ToBase64String([IO.File]::ReadAllBytes("luwaklieuk-release.jks"))`

3. Di GitHub repo: **Settings → Secrets and variables → Actions →
   New repository secret**, buat empat secret ini:

   | Nama secret | Isi |
   |---|---|
   | `LUWAK_KEYSTORE_B64` | hasil Base64 langkah 2 |
   | `LUWAK_KEYSTORE_PASSWORD` | password keystore |
   | `LUWAK_KEY_ALIAS` | `luwaklieuk` |
   | `LUWAK_KEY_PASSWORD` | password key (boleh sama) |

4. `app/build.gradle.kts` membaca secret itu saat build release
   di CI. Sejak 0.2.42 build yang memaketkan/menandatangani
   release (`assembleRelease`, `bundleRelease`, `assemble`,
   `build`) **gagal keras di awal** bila satu saja dari empat
   secret kosong, dengan pesan menyebut nama secret yang
   kosong (bukan nilainya) — tidak ada lagi APK release
   unsigned yang lolos senyap. Build debug (`assembleDebug`)
   tidak terpengaruh dan tidak butuh secret.

Catatan jujur: push ke `main` hanya membangun debug APK;
job release jalan saat workflow dijalankan manual
(`workflow_dispatch`) dengan keempat secret di atas.
APK rilis tidak bisa install-over APK debug (tanda tangan beda):
pengguna harus uninstall dulu, konfig di HP ikut terhapus —
umumkan itu sebelum rilis pertama.
