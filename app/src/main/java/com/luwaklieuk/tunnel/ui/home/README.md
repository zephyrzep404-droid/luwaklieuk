# Pondasi Menu Awal — Home

Fokus tahap ini: **menu awal saja**. Halaman lain (Config / Logs / Tools)
tidak disentuh, dan belum ada koneksi VPN.

## Alur yang jelas

```
MainActivity
  └─ HomeViewModel  (pemilik state, satu-satunya yang boleh mengubah state)
       └─ HomeUiState  (satu sumber kebenaran: status, mode, config, log, opsi)
            └─ HomeScreen  (stateless: hanya menyusun komponen)
                 ├─ HomeHeader
                 ├─ ActiveConfigCard
                 ├─ TunnelModeCard
                 ├─ LogPanel
                 ├─ ConnectButton
                 └─ HomeOptions
```

## File & tugas masing-masing

| File | Tugas — hanya ini |
|---|---|
| `HomeUiState.kt` | Data state Home. Tidak ada logika. |
| `HomeViewModel.kt` | Ubah state: `toggleConnection`, `selectMode`, `toggleCustomDns`, `toggleLogOverlay`. |
| `HomeScreen.kt` | Susun komponen dari atas ke bawah, sesuai referensi. |
| `components/HomeHeader.kt` | Nama app + status DISCONNECTED / CONNECTED. |
| `components/ActiveConfigCard.kt` | Kartu `SG-VIP-LUWAK.lwk`, SSH + WS, Expired 12d. |
| `components/TunnelModeCard.kt` | Pilihan mode dari `TunnelMode` enum. |
| `components/LogPanel.kt` | Tampilkan list log dari state. |
| `components/ConnectButton.kt` | Tombol CONNECT gradient cyan → pink. |
| `components/HomeOptions.kt` | Checkbox DNS / Log Overlay + info mode. |
| `components/SectionCard.kt` | Kartu standar: semua kartu Home pakai ini. |
| `ui/theme/LuwakTokens.kt` | Semua warna, gradient, dan ukuran Home. |

## Aturan pondasi (jangan dilanggar)

1. **UI tidak menyimpan state sendiri.** Semua state di `HomeUiState`.
2. **UI tidak memanggil VPN.** Tombol CONNECT hanya membalik `isConnected` di ViewModel.
3. **Komponen tidak hardcode warna/ukuran.** Ambil dari `LuwakTokens`.
4. **Satu komponen, satu tugas.** Kalau mau tambah fitur Home, tambah komponen baru, jangan menumpuk di `HomeScreen.kt`.
5. **Data contoh hanya dari `core/TunnelConfig.kt`.** Jangan tulis kredensial asli di UI.

## Urutan tampil di Home (sesuai referensi)

1. Header
2. Active Configuration
3. Mode Tunneling
4. Log Aktivitas VPN
5. Tombol CONNECT
6. Opsi DNS / Log + Current Tunnel Mode

Kalau urutan ini berubah, itu keputusan desain — ubah di `HomeScreen.kt` saja.
