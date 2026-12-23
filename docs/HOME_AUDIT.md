# Audit Home vs Gambar Referensi Awal

> **ARSIP (audit tahap awal, terakhir diperbarui catatannya
> 2026-12-14 untuk 0.1.12):** dokumen ini catatan historis,
> bukan deskripsi Home sekarang. Keadaan sekarang sudah jauh
> berubah: config contoh sudah dihapus (Home mulai kosong),
> ada drawer, splash, Daftar Server, statistik, dan Auto Ping.
> Pembaruan sesudah arsip ini: mode skeleton UDP Custom
> dan Psiphon sudah dihapus — sekarang **10 mode**,
> semuanya ber-engine nyata; sebutan 12 mode/chip dan
> mode kerangka di bawah adalah keadaan saat audit itu.
>
> **Status 0.1.12 (2026-12-14):** 8 mode ber-engine nyata —
> SSH Direct, SSH + Websocket, SSH + SSL/TLS, SSH + Payload,
> V2Ray, Shadowsocks, WireGuard (tiga terakhir outbound
> Xray-core libv2ray), Hysteria2 (biner resmi subprocess,
> SOCKS5 lokal), dan SlowDNS (SSH over DNSTT, 0.1.13).
> 3 mode masih kerangka dan CONNECT-nya gagal jujur:
> UDP Custom, OpenVPN, Psiphon. Belum ada
> CONNECT engine nyata yang terkonfirmasi jalan di perangkat
> user dengan server asli — "engine nyata" berarti kodenya
> benar-benar menghubungkan socket/core, bukan sudah terbukti
> di HP. Status rilis terkini: `BUILD_STATUS.md`.

Gambar referensi: `IMG-20261211-WA1549.jpg` — Luwaklieuk, DISCONNECTED,
`SG-VIP-LUWAK.lwk`, SSH + Websocket, log, CONNECT gradient cyan-pink,
bottom nav Home / Config / Logs / Tools.

## Temuan & perbaikan (audit kedua)

| # | Bagian referensi | Yang kurang di skeleton sebelumnya | Perbaikan |
|---|---|---|---|
| 1 | Header: logo, subtitle pill, 3 ikon kanan | Hanya judul + status, tanpa logo/ikon | Logo placeholder kotak + huruf L, subtitle jadi pill, ikon Share / Notifications / Tune |
| 2 | Active Config: inner card + tombol Edit/Import | Edit/Import hanya teks cyan | Inner card + ikon file + `OutlinedButton` Edit/Import |
| 3 | Mode: baris Custom IP + checkbox + gear | Hanya teks Custom IP, tanpa checkbox/gear | Checkbox tercentang + teks IP + gear/dropdown, sesuai referensi |
| 4 | Mode: chip bisa diklik, aktif cyan, lain pink | Mode tampil sebagai list teks ▣/▢, tidak bisa diklik | `FlowRow` chip `OutlinedButton`, border cyan saat aktif, pink saat tidak, `onClick` ke ViewModel |
| 5 | Log: header terminal + pill LIVE • AUTO-SCROLL | Judul saja, tanpa pill | Header row + pill LIVE • AUTO-SCROLL |
| 6 | Log: urutan & warna baris | Urutan kronologis, 8 baris, 1 baris pink | 10 baris persis referensi (termasuk latency + TLS/Route setelahnya), baris 1-2 putih, sisanya cyan, terakhir pink |
| 7 | CONNECT di dalam kartu Log yang sama | Tombol di luar kartu Log, tanpa ikon power | `LogPanel` sekarang berisi log box + divider + `ConnectButton` |
| 8 | CONNECT: ikon power di kiri teks | Tanpa ikon | Ikon ⏻ + CONNECT + Tap to Tunnel dalam Row |
| 9 | Bawah: opsi X di tengah + pill Current Tunnel Mode | Checkbox kiri + teks polos | Opsi ☒/☑ di tengah (bisa diklik), pill ber-border untuk Current Tunnel Mode |
| 10 | Bottom nav: ikon Home/Config/Logs/Tools | Semua ikon hanya "•" | Ikon Material: Home, Description, List, Build |

## Yang masih belum persis (diketahui, bukan bug tersembunyi)

- **Logo luwak:** masih kotak placeholder huruf L. Aset gambar luwak belum ada di repo, jadi belum bisa dipakai sebagai drawable.
- **Nebula cyan/pink di bawah:** belum dibuat sebagai background. Background masih navy polos dari `LuwakTokens.Background`.
- **Status bar HP (9:16, sinyal, baterai):** bukan bagian app, tidak dibuat.
- **Tombol Edit/Import, ikon Share/Bell/Tune, gear:** tampil, tapi aksinya masih placeholder (belum navigasi).
- **Koneksi VPN:** tetap belum ada. Tombol CONNECT hanya membalik `isConnected` di UI state.

## Cara cek ulang

1. Buka `ui/home/README.md` — urutan komponen harus sama dengan tabel di atas.
2. `HomeScreen.kt` harus stateless, tanpa `mutableStateOf`.
3. Semua warna/ukuran harus dari `LuwakTokens.kt`, bukan hardcode di komponen.
4. `sampleLogs` di `core/TunnelConfig.kt` harus 10 baris, sesuai referensi.

## Audit ulang 2026-12-11 (cek lagi, lanjut)

Dibandingkan lagi satu-satu dengan gambar referensi, setelah
12 mode + semua tombol bekerja. Temuan baru & perbaikan:

| # | Temuan | Perbaikan |
|---|---|---|
| 11 | Nebula cyan/pink bawah masih navy polos | `NebulaBackground` baru: glow cyan kiri bawah + pink kanan bawah (radial gradient) di belakang Scaffold di `MainActivity`, jadi glow tetap di tempat saat Home di-scroll. Token di `LuwakTokens.NebulaCyan/NebulaPink` |
| 12 | Pill "Current Tunnel Mode" selalu "SSH Over Websocket • Port: 443" meski mode diganti | `HomeOptions` sekarang pakai `selectedMode.engineName` + `config.serverPort`; `TunnelConfig.currentTunnelModeText` juga dinamis dari `mode`/`serverPort` |
| 13 | Bottom nav pakai warna default Material3, bukan cyan aktif / muted non-aktif seperti referensi | `NavigationBar` container navy, `NavigationBarItemDefaults.colors`: aktif cyan, non-aktif muted, indicator `InnerCard` |
| 14 | Ikon file di Active Config pakai emoji 🗎 | Diganti `Icons.Filled.Description` |
| 15 | Logo masih placeholder L, tapi tanpa aksen | Border logo jadi gradient cyan→pink (tetap placeholder, aset luwak belum ada) |
| 16 | Komentar `ConnectButton` bilang "hanya membalik UI state" | Diperbarui: CONNECT menjalankan engine mode yang dipilih (skeleton log) |

Catatan soal chip mode: referensi menampilkan 6 chip dalam
satu baris, Luwaklieuk sekarang 12 chip (FlowRow, membungkus
ke baris berikut). Itu sengaja, sesuai permintaan user:
semua 12 mode Luwaklieuk masuk, bukan regresi audit.

## Yang masih belum persis (diketahui)

- **Logo luwak:** masih kotak placeholder huruf L. Perlu aset
  gambar luwak dari user untuk jadi drawable.
- **Status bar HP (9:16, sinyal, baterai):** bukan bagian app.
- **Koneksi VPN:** engine masih skeleton log, belum ada
  socket / TUN / routing paket.

## Logo luwak asli — dipasang 2026-12-11

User mengirim logo LUWAKLIEUK (`IMG-20261205-WA3859.jpg`,
1600x1600, kepala luwak geometris cyan/pink + tulisan
"LUWAKLIEUK / GAMING • CREATOR • DIGITAL").

- Emblem dilokalisasi (bbox 268-732, 188-668) lalu dipotong
  persegi 260-740 / 180-660, jadi `drawable/luwak_logo.png`
  (512x512) — kepala luwak utuh, tanpa tulisan.
- Logo utuh disimpan sebagai `drawable/luwak_logo_full.png`
  (1024x1024) untuk splash / About di kemudian hari.
- `HomeHeader` sekarang pakai logo asli (emblem kepala luwak).
  Placeholder huruf L sudah dihapus.
- Launcher icon: `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/
  ic_launcher.png` + `ic_launcher_round.png` dari emblem,
  plus adaptive icon `mipmap-anydpi-v26/ic_launcher.xml`
  (foreground emblem, background navy `#0A1628`).
  Manifest sudah menunjuk `@mipmap/ic_launcher`.

## Logo di GitHub — kenapa Base64 + vektor

Push GitHub di Muse hanya bisa mengirim file teks (UTF-8);
file biner seperti PNG ditolak snapshot push. Supaya logo
tetap sampai ke GitHub:

- Header: logo asli (emblem 512x512) disimpan sebagai Base64
  di `core/logo/LuwakLogoData.kt` dan di-decode saat aplikasi
  jalan. Sudah diverifikasi: decode Base64 = byte-identik
  dengan `luwak_logo.png`.
- Launcher: `drawable/ic_luwak_launcher.xml` (vektor, teks)
  sebagai foreground adaptive icon.
- PNG asli tetap di repo lokal (`res/drawable/luwak_logo.png`,
  `luwak_logo_full.png`, `res/mipmap/*/ic_launcher*.png`)
  sebagai aset kanonis — file-file PNG ini TIDAK ikut snapshot
  push ke GitHub karena batasan connector, bukan karena lupa.
  Kalau suatu saat push dilakukan lewat git biasa, PNG itu
  ikut ter-push seperti file lain.
