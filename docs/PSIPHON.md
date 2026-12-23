# Psiphon — arsip sejarah: riset lisensi/channel + fondasi 0.1.21–0.1.22

> **SEJARAH — mode Psiphon sudah dihapus dari Luwaklieuk.**
> Tidak ada lagi chip, editor, impor, atau engine Psiphon
> di app (sekarang 10 mode, semuanya ber-engine nyata),
> dan config lama bermode Psiphon ditolak jujur saat
> impor. Dokumen ini dipertahankan hanya sebagai catatan
> riset lama kenapa engine-nya tidak pernah dibuat —
> bukan fitur yang tersedia dan bukan rencana aktif.
>
> Status saat itu: **engine Psiphon tidak pernah jalan.**
> 0.1.21 menambah model/editor/impor region + server entry
> kustom + metode Payload/TLS/SlowDNS; CONNECT gagal
> presisi. Ini bukan nasihat hukum.

## Dua gerbang terpisah

1. **Lisensi kode.** psiphon-tunnel-core berlisensi
   **GPL-3.0-or-later** (header sumber resmi; pengecualian
   CC0 hanya sample apps MobileLibrary). Link AAR/JNI =
   combined work menurut interpretasi FSF: app yang
   didistribusikan ikut GPL + corresponding source.
   Subprocess binary terpisah (ConsoleClient + SOCKS/HTTP
   localhost) memberi argumen aggregate yang lebih kuat,
   tapi bukan jaminan hukum; binary GPL tetap wajib
   lisensi + source/offer.
2. **Hak jaringan Psiphon Inc.** `PropagationChannelId`
   dan `SponsorId` wajib, dipasok Psiphon Network.
   Dokumentasi integrator resmi (Outline SDK) menyatakan
   pemakaian jaringan Psiphon perlu menghubungi tim
   Psiphon dan mungkin kontrak; jalur komersialnya
   Psiphon Forge (harga custom, sponsor@psiphon.ca).
   Kode open-source saja tidak memberi hak jaringan,
   dan memakai channel/sponsor/server entry milik app
   lain bukan jalur sah. Luwaklieuk tidak menanam
   entry/channel pihak lain.

## Fakta teknis

- MobileLibrary Android (gomobile `psi`, AAR
  `ca.psiphon:psiphontunnel`) + ClientLibrary +
  ConsoleClient + Server (psiphond) tersedia resmi.
  minSdk/ABI/ukuran AAR per-ABI belum diukur — jangan
  klaim sebelum diukur dari AAR resmi.
- Server entry mendeskripsikan satu server (alamat, SSH
  public key, obfuscation). `psiphond generate`
  menghasilkan `server-entry.dat` untuk server sendiri;
  dimasukkan ke `TargetServerEntry`. Entry kustom milik
  user didukung desain resminya; perlakukan seperti
  kredensial (tidak pernah di-log app).
- `EgressRegion` = kode ISO alpha-2; kosong = server
  terbaik di negara mana pun. Region yang tersedia
  tergantung channel/entry sah — app tidak menjanjikan
  daftar negara tertentu.

## Yang dulu masuk 0.1.21–0.1.22 (sejarah, sudah dihapus)

- Field `psiphonRegion`, `psiphonServerEntry` (.dat),
  `psiphonServerEntryJson`, `psiphonUsePayload/Tls/SlowDns`
  end-to-end: model, store, ekspor/impor `.lwk`, editor
  (region, entry, JSON entry tervalidasi, toggle metode
  + field payload/proxy/SNI/DNSTT), ringkasan Home
  Region/Metode, impor JSON flat
  (`egressRegion`/`serverEntry`/`targetServerEntry`/…),
  saver draft editor.
- `PsiphonEngine` me-log region/entry-ada/metode (isi
  entry tidak di-log) lalu gagal presisi menyebut GPL +
  channel.

## Keputusan yang dulu dibutuhkan user (sejarah)

- **(a) Channel sendiri** via sponsor@psiphon.ca / Forge
  (+ lisensi khusus bila tetap closed-source), atau
- **(b) open-source GPL** seluruh app + tetap channel
  sendiri untuk jaringan Psiphon, atau
- **(c) server sendiri**: mode Psiphon hanya ke psiphond
  milik user (entry kustom), label jujur, kewajiban GPL
  sesuai integrasi.

Sumber: README psiphon-tunnel-core, pkg.go.dev config
Psiphon, Outline SDK mobile integration, forge.psiphon.ca,
psiphon.ca/terms.html (diakses 2026-12-14).
