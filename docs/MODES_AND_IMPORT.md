# Cara Kerja Mode & Impor File — Gaya Luwaklieuk, Mesin ala HTTP Custom

Keputusan user: **tampilan dan nama tetap gaya Luwaklieuk** (sesuai
gambar referensi awal), **cara kerja semua mode mengikuti HTTP Custom**,
dan config dari app lain masuk lewat **bentuk terbukanya**:
ekspor JSON, link URI, tempel teks/akun, dan .dark
semi-terbaca. File native tersegel HTTP Custom/HTTP
Injector/DarkTunnel tidak terbaca isinya.

## 1. Prinsipnya — satu pintu masuk

```
Ekspor terbuka JSON / link URI / tempel teks / .lwk / .ovpn / .dark semi-terbaca
  -> ConfigDetector.import()
  -> LuwakConfig (satu model internal)
  -> TunnelEngineManager.start(config)
  -> Engine mode yang dipilih
  -> Log ke Home
```

Tidak ada mode yang membaca format aslinya langsung saat connect.
Semua harus jadi `LuwakConfig` dulu.

## 2. SEMUA mode HTTP Custom — 12 mode di Home

Sumber daftar mode: HTTP Custom di Play Store
(`xyz.easypro.httpcustom`, dicek 2026-12-11):

- **SSH** — direct, over SSL/TLS, atau dengan custom HTTP payload
- **V2Ray** — VLESS, Trojan, Shadowsocks, WireGuard, Hysteria2,
  VMess, SOCKS5, HTTP proxy; transport RAW, WebSocket, gRPC,
  HTTP Upgrade, XHTTP, mKCP; plus TLS dan REALITY
- **OpenVPN** — import profil `.ovpn` sendiri
- **UDP Custom** — high-throughput UDP tunnelling
- **Psiphon dan SlowDNS**

Dimasukkan ke Luwaklieuk sebagai 12 chip di Home:

| # | Mode di Home | Engine | Port default |
|---|---|---|---|
| 1 | SSH Direct | `SshDirectEngine` | 22 |
| 2 | SSH + Websocket | `SshWebsocketEngine` | 443 |
| 3 | SSH + SSL/TLS | `SshSslEngine` | 443 |
| 4 | SSH + Payload | `SshPayloadEngine` | 80 |
| 5 | V2Ray | `V2RayEngine` — **REAL** (Xray-core libv2ray, lihat `docs/V2RAY_CORE.md`) | 443 |
| 6 | UDP Custom | `UdpCustomEngine` | 443 |
| 7 | SlowDNS | `SlowDnsEngine` — **REAL** (SSH over DNSTT, UDP/DoH/DoT) | 53 (fallback impor; port SSH info akun) |
| 8 | OpenVPN | `OpenVpnEngine` — **REAL native** (OpenVPN3 3.11.8 MPL-2.0 + JNI sendiri, lihat `docs/OPENVPN_CORE.md`) | 1194 |
| 9 | Psiphon | `PsiphonEngine` — fondasi region/entry/metode 0.1.21, engine belum jalan (GPL+channel, `docs/PSIPHON.md`) | 443 |
| 10 | Shadowsocks | `ShadowsocksEngine` | 8388 |
| 11 | WireGuard | `WireGuardEngine` | 51820 |
| 12 | Hysteria2 | `Hysteria2Engine` — standalone (QUIC), bukan outbound Xray | 443 |

Mode V2Ray punya sub-pilihan di Home (bukan chip terpisah):
protokol VMess / VLESS / Trojan / Shadowsocks / WireGuard /
SOCKS5 / HTTP, transport RAW / WebSocket / gRPC /
HTTP Upgrade / XHTTP / mKCP, toggle TLS dan REALITY.
Hysteria2 **bukan** sub-protokol V2Ray yang bisa dipilih —
Xray-core tidak punya outbound hysteria2; pakai mode
Hysteria2 standalone (chip 12). Config impor lama
berprotokol Hysteria2 di dalam mode V2Ray tetap gagal jujur
saat CONNECT.

Semua engine lewat alur log yang sama:
Core initialized → Payload loaded → Ready to connect →
Handshake → TLS handshake completed → Route established →
Status Connected / Idle.

**Penting / jujur:** yang BENERAN jalan sekarang: **4 mode SSH**
(Direct, Websocket, SSL/TLS, Payload — JSch + SOCKS, lihat
`docs/SSH_WEBSOCKET_CORE.md`), **V2Ray**, sejak 0.1.7
**Shadowsocks + WireGuard standalone** (outbound Xray-core
libv2ray yang sama — lihat `docs/V2RAY_CORE.md`; plugin
Shadowsocks tidak didukung), **Hysteria2 standalone**
(engine QUIC terpisah, field config di §3.1), dan sejak
0.1.13 **SlowDNS** (SSH over DNSTT: dnstt-client CC0
dibangun dari source terpin saat build, subprocess +
SSH JSch ke listener lokalnya; resolver UDP/DoH/DoT, tujuan
SSH ditentukan server DNSTT), dan sejak 0.1.20
**OpenVPN native** (OpenVPN3 MPL-2.0, jalur non-hev).
2 mode lain (UDP Custom, Psiphon) masih skeleton dan
gagal jujur saat CONNECT. UDP Custom sejak 0.1.14 punya persiapan jujur
(field `udpPortRange`, editor akun + range port, impor
akun `host:1-65535@username:password`, ringkasan/log
presisi) tapi engine-nya belum bisa dibuat: client
resmi tertutup (fork Hysteria v1 ePro, obfs/sertifikat
hard-coded, login diubah) — butuh source/izin ePro atau
akun/server uji dari user. OpenVPN sejak 0.1.15 punya
fondasi config (field `rawOvpnConfig`, importer `.ovpn`,
editor paste/edit, ringkasan Server/Proto — §3.3) dan
sejak 0.1.20 engine native-nya: OpenVPN3 dual-license
AGPLv3/MPL-2.0, jalur bersih closed-source memilih
MPL-2.0 (source terpin + JNI sendiri, tanpa kode
ics-openvpn/GPL). `LuwakVpnService` sudah membuat TUN + routing
paket (hev-socks5-tunnel), tapi belum pernah teruji di
perangkat nyata — begitu juga V2Ray core, engine
Hysteria2, dan SlowDNS-nya. Jangan mengira semua mode
sudah bisa connect.

## 3. Impor config (bentuk terbuka)

| Format | Ekstensi | Cara impor | Batasan |
|---|---|---|---|
| HTTP Custom | file teks `.hc` / ekspor JSON terbuka | Isi terbuka `.hc` (JSON/Base64-JSON/YAML sederhana/link), ekspor JSON | File native `.hc` tersegel tidak terbaca isinya; gagal dengan pesan jelas |
| HTTP Injector | ekspor JSON/URI terbuka | JSON flat / link URI dari menu ekspor app asalnya | File native `.ehi` dkk tersegel **tidak bisa dibaca langsung**; pakai ekspor terbuka atau isi manual |
| DarkTunnel | `.dark` semi-terbaca | Bagian yang terbaca di-parse lenient + akun gabungan | Bagian tersegel/terkunci (`encryptedLockedConfig`) tidak bisa dibaca di luar DarkTunnel — gagal dengan pesan spesifik itu |
| Luwaklieuk (asli) | `.lwk` | JSON terbuka, schema di `LuwakImporter.kt` | — |
| OpenVPN | `.ovpn` | Teks profil: remote pertama + proto terbaca, CA inline `<ca>` wajib, direktif berbahaya dibuang + dicatat | `dev tap` ditolak (Android hanya TUN); CA/file eksternal tidak ikut; engine OpenVPN3 MPL-2.0 sejak 0.1.20, comp-lzo/BF-CBC ditolak jujur |
| Link URI / akun teks | file teks / tempel di app / subscription Base64 | SEMUA baris kandidat: `vmess://`, `vless://`, `trojan://`, `ss://`, `ssh://`, `hysteria2://` / `hy2://`, `darktunnel://`, akun UDP polos `host:1-65535@username:password` — boleh campur dalam satu teks (`UriImporter.kt` multi, 0.1.17) | Semua masuk Daftar Server, pertama aktif, dedup host+port+mode, banner menyebut jumlah berhasil/gagal; auth kosong tetap diimpor dengan catatan, lengkapi manual |
| JSON flat generik | file/tempel `.json`/`.txt` | Alias umum toleran huruf besar/underscore (`FlatJsonMapper.kt`, 0.1.19); protokol eksplisit menang, sinyal kuat (UUID/cipher SS/key WG/auth+obfs Hysteria2/ns+pubkey DNSTT) ditebak + dicatat; link URI hanya dari key `link/url/uri/configLink` | Trojan/SOCKS/HTTP tidak ditebak dari password+SNI; bentuk `slowDnsSettings` tak dikenal tetap catatan, bukan karangan; fixture `docs/IMPORT_FIXTURES.md` |
| JSON Xray mentah | file/tempel JSON ber-`outbounds`, DarkTunnel V2Ray Custom, skema C `V2RayConfig.EncryptedConfig` polos | `rawV2rayJson` mode V2Ray; engine mengumpan JSON utuh ke core Xray (`RawV2rayJson.kt`, 0.1.17) | Inbound asli JSON diganti SOCKS lokal 127.0.0.1 (api/stats/policy/reverse/observatory + sockopt mark/interface/tproxy dibuang, rule ber-tag tak dikenal dibuang + dicatat); chip/field V2Ray diabaikan selama raw terisi; outbound tak dikenal/kredensial kosong gagal presisi |

**Format resmi final (0.1.24):** `.lwk` (format resmi
Luwaklieuk) dan file teks `.hc`/`.ehi`/`.dark`, ditambah
bentuk teks terbuka yang benar-benar didukung: ekspor
terbuka JSON (termasuk JSON Xray mentah), link URI,
tempel teks/akun, dan profil `.ovpn`. Hanya itu yang
disebut di penjelasan app/repo. File native tersegel
HTTP Custom/HTTP Injector/DarkTunnel tidak terbaca
isinya — yang diimpor hanya bentuk terbukanya (isi
JSON/link/akun yang memang terbuka, `.dark`
semi-terbaca).

Bentuk contoh nyata yang kini terbaca (0.1.24, fixture
`docs/IMPORT_FIXTURES.md` 17-26): SuryaVPN
`profiles[].unlocked` (bagian `_locked` diabaikan, tidak
dibobol; mode dari toggle), `.dark` inject
DNSTT/PROXY/PROXY_SNI/DIRECT_SNI + `Encrypted*` bernilai
polos bersarang, HC `config[]` lama
(`connectionMode` 0/1/3, `sshField`, proxy tanpa port =
default 80/443), HC app_version (`options.outbounds`
sederhana, `selectedMethods`, `slowDnsNs/PubKey/Dns`
`auto://`, `payloadSni*`), 1FTunnel `config.xray` +
`slowdns` (metadata AES hanya catatan), dan teks bebas
multi-URI (link di tengah baris/banyak per baris semua
tertangkap; dedup halus transport/TLS) termasuk vmess
JSON `slowdns/slowdnskey`, SNI `onering:` (host tengah
dipakai + catatan), `allowInsecure`/`alpn` (alpn nyata
ke `tlsSettings.alpn` Xray). Setting SlowDNS
sessions/kcpWindow/qnameLimit/ednsLimit/loginMode/
autoCalibrate tidak didukung dnstt-client terpin
(hanya -udp/-dot/-doh/-pubkey) — dicatat jujur.

### 3.1 Hysteria2 — editor, URI, JSON

Editor manual mode Hysteria2: Auth/Password (wajib), SNI,
toggle **Insecure** (lewati verifikasi sertifikat TLS —
tidak aman, hanya untuk sertifikat self-signed), Obfs type
(kosong / `salamander` / `gecko`) + Obfs password (wajib
bila type dipilih), Bandwidth up/down Mbps (0/kosong =
otomatis BBR), Port hopping range (mis. `20000-30000`,
kosong = port tunggal; port server disamakan ke awal range
saat simpan), Pin SHA256 sertifikat (opsional).

Link URI:

```
hysteria2://auth@host:port/?sni=&insecure=1&obfs=salamander&obfs-password=&pinSHA256=&upmbps=&downmbps=#nama
hy2://user:pass@host:20000-30000/#nama   <- auth "user:pass", port hopping
```

Port range di authority disimpan sebagai `serverPort` =
awal range + `hysteriaPortRange` = `"20000-30000"`. Auth
bisa `user:pass` (digabung apa adanya), semua bagian
di-percent-decode (`+` tidak diubah jadi spasi).

JSON terbuka ber-`protocol: "hysteria2"` / `"hysteria"`
(export HTTP Custom, JSON flat, lenient `.hc`) masuk mode
HYSTERIA2, bukan V2Ray. Key yang dipetakan
(`V2RayImportKeys.kt`): `auth`/`password` (username+password
terpisah digabung `username:password`), `obfs` +
`obfs-password`/`obfsPassword`, `sni`,
`insecure`/`allowInsecure`, `upmbps`/`downmbps` (juga
`up`/`down`, string `"100 mbps"` diterima),
`ports`/`portRange`, `pinSHA256`.

Kunci `.lwk` Hysteria2 (snake_case, ditulis ConfigExporter
supaya ekspor→impor utuh): `hysteria_auth`,
`hysteria_obfs_type`, `hysteria_obfs_password`,
`hysteria_insecure`, `hysteria_up_mbps`,
`hysteria_down_mbps`, `hysteria_port_range`,
`hysteria_pin_sha256` (SNI tetap kunci `sni`).

Ringkasan Home mode Hysteria2 menampilkan Server, SNI, dan
Obfs bila config memakainya.

### 3.3 OpenVPN — fondasi config 0.1.15, engine native 0.1.20

Keputusan lisensi: OpenVPN3 dual-license AGPLv3 ATAU
MPL-2.0 sejak Sep 2024; Luwaklieuk memilih MPL-2.0
(source terpin + JNI sendiri, tanpa kode ics-openvpn
yang GPL). Engine native 0.1.20: OpenVPN3 3.11.8 +
Asio/mbedTLS/LZ4 terpin dibangun Gradle, jalur non-hev
(core memegang TUN lewat tun_builder, protect(),
DNS push vs Cloudflare, statistik native, Started hanya
event CONNECTED). Detail + batas jujur:
`docs/OPENVPN_CORE.md`.

Sudah jalan di 0.1.15: field `rawOvpnConfig` (model,
daftar server, `.lwk` key `raw_ovpn_config`, Intent
extras service); importer `.ovpn` (ekstensi, ketuk file,
sniffing isi) — remote pertama jadi host/port, proto
udp/tcp (kosong = default udp), CA inline `<ca>` wajib,
`dev tap` ditolak jujur, direktif berbahaya
(script-security/up/down/plugin/management dst) dibuang
+ dicatat dan tidak dieksekusi, `auth-user-pass <file>`
jadi polos (username/password diisi di editor);
DarkTunnel OPENVPN menyimpan teks .ovpn utuh (direktif
berbahaya ditandai, sanitasi dijalankan engine sebelum
profil ke core); editor paste/edit profil + akun + info
parse + peringatan; ringkasan Home Server + Proto.
Validasi profil penuh oleh OpenVPN3 (eval_config) saat
CONNECT. Batas: belum terverifikasi connect server
asli di perangkat user.

### 3.2 Field yang dulu mati — status 0.1.12

- **Proxy Host/Port** (termasuk dari DarkTunnel `PROXY_SNI`
  dan JSON terbuka): jalan di 4 mode SSH lewat HTTP CONNECT
  (`SshSocketConnector`, validasi respons 2xx, 407 gagal
  jujur — belum ada field proxy auth). Mode lain belum
  memakainya; log CONNECT menyebut pengabaiannya.
- **Custom IP**: jadi alamat TCP tujuan di 4 mode SSH (IP
  literal valid saja; SNI/payload tetap host asli). Mode lain
  belum memakainya dan log menyebut itu.
- **Mux V2Ray**: diterapkan untuk VMess/VLESS tanpa flow
  (concurrency 8, dua skema core — lihat `docs/V2RAY_CORE.md`);
  protokol lain/flow diabaikan dengan log alasan.
- **Payload Enhanced**: tetap tersimpan saja. Semantiknya di
  DarkTunnel/HTTP Custom tidak terverifikasi dari bedah
  (hanya nama toggle-nya terbaca), jadi tidak dikarang; log
  menyebutnya saat toggle ON.
- Catatan integrasi: field-field ini harus ikut dibawa
  `LuwakVpnService` lewat Intent ke engine; tanpa itu engine
  tidak pernah melihatnya. Catatan impor lama yang berbunyi
  "proxy tersimpan tapi engine proxy belum ada" sudah tidak
  berlaku untuk mode SSH dan harus diperbarui di importer.

## 4. Semua tombol bekerja — daftar periksa

Setiap tombol harus mengubah state yang terlihat, menambah log,
atau menampilkan notice (Snackbar). Tidak ada lagi `onClick = {}`.

| Tombol | Hasil yang terlihat |
|---|---|
| Header Share | Notice + log "Share config: ..." |
| Header Bell | Notice "Tidak ada notifikasi baru" |
| Header Tune | Pindah ke tab Tools |
| Edit/Import | Pindah ke tab Config |
| Gear Custom IP ⚙ | Buka/tutup panel server/port/payload/SNI |
| Chip mode (12) | Mode aktif berubah, log "Mode changed" |
| Sub-pilihan V2Ray | Protokol/transport/TLS/REALITY berubah |
| Pill LIVE | Auto-scroll ON/OFF, teks pill berubah |
| CONNECT / DISCONNECT | Status berubah, engine jalan, log bertambah |
| Custom DNS / Log Overlay | Checkbox berubah + notice |
| Config: Import File | File picker (GetContent) → import → pindah ke Config, tampilkan hasil |
| Config: Isi Manual | Config contoh SG-VIP-LUWAK dibuat |
| Logs: Copy / Clear / Auto-scroll | Log disalin/dibersihkan, auto-scroll berubah |
| Tools: Per-app VPN, Hotspot | Toggle ON/OFF + notice |
| Tools: Ping / Check IP / Test DNS / Clear Cache | Hasil + notice |
| Bottom nav Home/Config/Logs/Tools | Pindah tab |

## 5. Yang tidak boleh dilakukan

- Jangan commit file config asli (`.lwk`, `.hc`, `.ehi`, `.dark`)
  — sudah ada di `.gitignore`.
- Jangan menampilkan "berhasil impor" untuk `.ehi` terenkripsi
  yang tidak bisa dibaca.
- Jangan menambah mode baru tanpa engine + tanpa log langkah
  yang sama di atas, dan tanpa tombol yang bekerja.

## Metode gabungan 0.1.23 — nyata vs tersimpan

- **SSH (4 mode + SlowDNS) nyata**: metode Payload/Enhanced/
  TLS/SlowDNS bisa digabung per config; SSH Mode Standard/
  HCR (HTTP CONNECT ke host:port akun + TLS opsional).
  Urutan: SlowDNS DNSTT / TCP+proxy -> HCR -> TLS
  (SNI=sni/host, Versi SNI TLS 1.2/1.3, allowInsecure
  melewati verifikasi + log peringatan) -> Payload inject
  -> SSH. Proxy http/https/socks4/socks4a/socks5 nyata.
  Kombinasi mustahil (HCR+proxy, SlowDNS+proxy, Websocket
  tanpa Payload) gagal presisi.
- **Enhanced tersimpan saja** (semantik belum terverifikasi),
  dilabeli di editor/log, tidak fake.
- **SlowDNS resolver Otomatis/UDP/DoH/DoT nyata**:
  dnstt-client terpin mendukung -udp/-dot/-doh.
- **Token payload**: server/per-protokol/proxy/SNI/request
  ([ua] [auth] [ws_key] [method] [protocol]), [crlf*2],
  escape \r \n, case-insensitive, [split]/[delay] benar-benar
  memecah write (delay 1 detik), [rotate=a;b]/[random=a;b].
  [raw]/[real_raw]/[realData]/[netData] belum terverifikasi
  -> kosong + log. Panduan di drawer > Panduan Token & Proxy.
- **V2Ray**: TLS/SNI/allowInsecure nyata via security Xray;
  Payload/SlowDNS di atas Xray tersimpan, belum dipakai.
- **OpenVPN/Psiphon/UDP Custom**: metode tersimpan + editor +
  ringkasan; OpenVPN memakai TLS profil .ovpn, Psiphon/UDP
  engine belum ada. SNI UDP kosong = otomatis pakai host.
- Config lama: default metode diturunkan dari mode lama
  (SSH_SSL_TLS->TLS, SSH_PAYLOAD/Websocket->Payload,
  SLOW_DNS->SlowDNS), migrasi tidak merusak.
