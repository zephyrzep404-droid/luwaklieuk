# Pondasi Menu Awal — Home

Home adalah layar utama Luwaklieuk. Halaman lain (Config / Logs /
Tools / Notifikasi) punya ViewModel dan state-nya sendiri.

## Alur yang jelas

```
MainActivity
  └─ HomeViewModel  (pemilik state, satu-satunya yang boleh mengubah state)
       └─ HomeUiState  (satu sumber kebenaran: status, mode, config, log, opsi)
            └─ HomeScreen  (stateless: hanya menyusun komponen)
                 ├─ SplashScreen (saat app dibuka, ±0,9 detik)
                 ├─ LuwakDrawer (menu samping: 12 mode + utilitas)
                 ├─ HomeHeader
                 ├─ ActiveConfigCard
                 ├─ TunnelModeCard
                 ├─ StatsCard
                 ├─ LogPanel
                 ├─ ConnectButton
                 └─ HomeOptions
```

CONNECT/DISCONNECT tidak menjalankan engine dari UI: ViewModel
meng-emit request, MainActivity meminta izin `VpnService.prepare`
lalu menjalankan `LuwakVpnService`. Log, status koneksi, dan
statistik kembali lewat `TunnelLogBus`.

## File & tugas masing-masing

| File | Tugas — hanya ini |
|---|---|
| `HomeUiState.kt` | Data state Home. Tidak ada logika. Config `null` sampai user impor config beneran. |
| `HomeViewModel.kt` | Ubah state: `toggleConnection`, `selectMode`, toggle opsi, kumpulkan log/status/statistik dari `TunnelLogBus`. |
| `HomeScreen.kt` | Susun komponen dari atas ke bawah, sesuai referensi. |
| `components/SplashScreen.kt` | Splash hitam, logo asli, teks LUWAK/LIEUK melingkar. |
| `components/LuwakDrawer.kt` | Drawer: header logo + versi BuildConfig, Koneksi (SSH 4 sub-mode + 8 mode), Utilitas. |
| `components/HomeHeader.kt` | Nama app, status DISCONNECTED / CONNECTED, Share/Bell/Tune. |
| `components/ActiveConfigCard.kt` | Config aktif dari impor, atau keadaan kosong jujur + tombol Import. |
| `components/TunnelModeCard.kt` | Mode aktif + port, Custom IP, Server/SNI/Payload config aktif. |
| `components/StatsCard.kt` | Kecepatan download/upload + total sesi; "—" kalau belum terhubung. |
| `components/LogPanel.kt` | Tampilkan list log dari state. |
| `components/ConnectButton.kt` | Tombol CONNECT gradient cyan → pink. |
| `components/HomeOptions.kt` | Checkbox DNS / Log Overlay + info mode. |
| `components/SectionCard.kt` | Kartu standar: semua kartu Home pakai ini. |
| `ui/theme/LuwakTokens.kt` | Semua warna, gradient, dan ukuran Home. |

## Aturan pondasi (jangan dilanggar)

1. **UI tidak menyimpan state sendiri.** Semua state di `HomeUiState`.
2. **UI tidak memanggil VPN langsung.** CONNECT hanya emit request
   ke MainActivity; service yang menjalankan engine.
3. **Komponen tidak hardcode warna/ukuran.** Ambil dari `LuwakTokens`.
4. **Satu komponen, satu tugas.** Kalau mau tambah fitur Home, tambah
   komponen baru, jangan menumpuk di `HomeScreen.kt`.
5. **Tidak ada data contoh di UI.** Tanpa config impor, Home tampil
   kosong dan jujur ("Belum ada config", statistik "—"). Jangan
   tulis kredensial asli di UI/kode.

## Urutan tampil di Home

1. Header
2. Active Configuration
3. Mode Tunneling
4. Statistik Data
5. Log Aktivitas VPN + CONNECT
6. Opsi DNS / Log + Current Tunnel Mode

Kalau urutan ini berubah, itu keputusan desain — ubah di
`HomeScreen.kt` saja.
