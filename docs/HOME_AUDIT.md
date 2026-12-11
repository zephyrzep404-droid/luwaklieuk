# Audit Home vs Gambar Referensi Awal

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
