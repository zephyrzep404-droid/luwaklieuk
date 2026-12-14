# Fixture sintetis parser JSON (0.1.19)

Semua nilai di bawah contoh buatan (`*.example.com`,
`synthetic-pass`, UUID nol). Tidak ada kredensial asli.
Repo belum punya harness unit test Android (CI hanya
`assembleDebug`), jadi fixture ini adalah daftar kasus
verifikasi manual/logika; bukan klaim unit test hijau.
Bentuk `slowDnsSettings` dan key auth proxy terpisah belum
terverifikasi dari contoh asli — parser hanya membaca key
yang namanya tidak ambigu dan mencatat bentuk tak dikenal.

| # | Input sintetis | Ekspektasi |
|---|---|---|
| 1 | `{"protocol":"vmess","host":"a.example.com","port":443,"uuid":"00000000-0000-4000-8000-000000000001","net":"ws","path":"/ws","tls":"tls"}` | V2Ray/VMess WS+TLS, bukan SSH Websocket |
| 2 | `{"protocol":"vless","type":"ws","host":"a.example.com","port":443,"uuid":"00000000-0000-4000-8000-000000000001","security":"reality","pbk":"synthetic","sid":"ab","flow":"xtls-rprx-vision"}` | VLESS+WS+REALITY; `type` = transport |
| 3 | `{"host":"a.example.com","port":443,"sniHostname":"s.example.com","protocol":"trojan","password":"synthetic-pass","transport":"grpc","serviceName":"svc"}` | V2Ray/Trojan gRPC, serviceName terbaca |
| 4 | `{"protocol":"ss","host":"a.example.com","port":8388,"method":"chacha20-ietf-poly1305","password":"synthetic-pass","plugin":"obfs-local;obfs=http"}` dan varian tanpa `protocol` | Shadowsocks + plugin tersimpan + catatan SIP003 |
| 5 | `{"protocol":"wg","host":"a.example.com","port":51820,"private_key":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","public_key":"BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=","address":"10.0.0.2/32","allowed_ips":"0.0.0.0/0"}` dan varian tanpa protokol | WireGuard; `address` = alamat lokal, bukan server |
| 6 | `{"protocol":"hy2","host":"a.example.com","auth":"synthetic-pass","obfs":"salamander","obfs-password":"synthetic-obfs","insecure":true,"up":"50 mbps","mport":"20000-30000"}` dan varian `auth+obfs` tanpa protokol | Hysteria2, range 20000-30000, port 20000 |
| 7 | Skema B + `"customDns1":"","customDns2":"9.9.9.9"`; varian keduanya terisi; varian `customDns1:"dns.example.com"` | DNS2 naik jadi DNS1 / keduanya tersimpan / hostname ditolak + catatan |
| 8 | `{"host":"a.example.com","port":22,"user":"sshuser","password":"synthetic-pass","remoteProxy":"proxyuser:proxypass@proxy.example.com:8080"}` | Proxy bersih + auth tersimpan; username SSH bukan auth proxy |
| 9 | Skema A `options.slowDnsSettings` object berisi `nameserver/pubKey/dns/dnsPort` tanpa methods; varian `enabled:false`; varian string | SlowDNS + resolver port terbaca / bukan SlowDNS / catatan belum diparse |
| 10 | `{"Host":"a.example.com","Server_Port":443,"SNI_Hostname":"s.example.com","Remote_Proxy":"proxy.example.com:8080","Username":"u","Password":"synthetic-pass"}` | Terparse via normalisasi nama key |
| 11 | `{"link":"ss://..."}`; negatif payload berisi URL | Shadowsocks dari link; payload tidak membajak |
| 12 | Dark semi-locked `type:"SSH"` + `sshTunnelConfig` + `encryptedLockedConfig` | Jalur Dark + catatan sebagian terkunci |
| 13 | Negatif: `method:"GET"`, `auth` saja, `private_key` saja | Tetap SSH, tidak ditebak SS/Hysteria2/WireGuard |
| 14 | Skema A `protocol:"socks5"/"http"`; skema C `protocol:"vless"`; C nested `V2RayConfig` | V2Ray SOCKS5/HTTP; VLESS; nested terbaca |
| 15 | `.dark` SSH + `injectPort/injectBufferSize*/sshCompression/checkUdpConnection/configHardwareIdListString/showConfigMessage:false` | Satu catatan field tak dipakai + HWID tanpa echo nilai; pesan pembuat tidak ditampilkan |
| 16 | `.dark` SSH_DNSTT + `dnsttPort:5300`, resolver port 53 | SlowDNS, resolver tetap 53, `dnsttPort` hanya catatan |
