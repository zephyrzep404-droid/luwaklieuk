# Fixture sintetis parser JSON (0.1.19, diperluas 0.1.24)

Semua nilai di bawah contoh buatan (`*.example.com`,
`synthetic-pass`, UUID nol). Tidak ada kredensial asli.
Repo belum punya harness unit test Android (CI hanya
`assembleDebug`), jadi fixture ini adalah daftar kasus
verifikasi manual/logika; bukan klaim unit test hijau.
Bentuk di bawah 17+ mengikuti struktur contoh nyata yang
diberikan user (nilai sintetis). Label baris netral
(Ekspor terbuka / Semi-terbaca); nilai literal di dalam
fixture JSON yang memang kunci deteksi isi dipertahankan
apa adanya supaya kasusnya bisa direproduksi. Setting SlowDNS
sessions/kcpWindow/qnameLimit/ednsLimit/loginMode/
autoCalibrate tidak punya flag di dnstt-client terpin
(hanya -udp/-dot/-doh/-pubkey) — dicatat, tidak diterapkan.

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
| 12 | Semi-terbaca semi-locked `type:"SSH"` + `sshTunnelConfig` + `encryptedLockedConfig` | Jalur semi-terbaca + catatan sebagian terkunci |
| 13 | Negatif: `method:"GET"`, `auth` saja, `private_key` saja | Tetap SSH, tidak ditebak SS/Hysteria2/WireGuard |
| 14 | Skema A `protocol:"socks5"/"http"`; skema C `protocol:"vless"`; C nested `V2RayConfig` | V2Ray SOCKS5/HTTP; VLESS; nested terbaca |
| 15 | Semi-terbaca SSH + `injectPort/injectBufferSize*/sshCompression/checkUdpConnection/configHardwareIdListString/showConfigMessage:false` | Satu catatan field tak dipakai + HWID tanpa echo nilai; pesan pembuat tidak ditampilkan |
| 16 | Semi-terbaca SSH_DNSTT + `dnsttPort:5300`, resolver port 53 | SlowDNS, resolver tetap 53, `dnsttPort` hanya catatan |
| 17 | Ekspor terbuka `profiles:[{modeIndex:2,useWebSocket:false,ignoreCertErrors:true,accountName:"SG",lockMode:"x",_locked:"sealed",unlocked:{host:"a.example.com",port:443,username:"u",password:"synthetic-pass",sni:"s.example.com",payload:"GET / HTTP/1.1[crlf][crlf]",proxyHost:"p.example.com",proxyPort:8080,tlsVersion:"1.2",payloadEnabled:true,proxyEnabled:true,tlsEnabled:true,enhancedEnabled:false,dns1:"1.1.1.1",dns2:"9.9.9.9"}}]` | SSH SSL/TLS + Payload+TLS+proxy, allowInsecure, sniVersion TLSv1.2, DNS1/2; catatan _locked diabaikan + modeIndex tidak diketahui |
| 18 | Ekspor terbuka profil `unlocked:{xrayLink:"vmess://<b64 sintetis>"}`; varian hanya `_locked` tanpa unlocked | V2Ray dari xrayLink / gagal jujur tersegel, tidak dibobol |
| 19 | Semi-terbaca type SSH inject DNSTT + `encryptedLockedConfig:{EncryptedLockedConfig:{InjectConfig:{EncryptedMode:"DNSTT",EncryptedDnsttServerName:"ns.example.com",EncryptedDnsttPubkey:"<64hex>",EncryptedDnsttDnsHost:"8.8.8.8",EncryptedDnsttDnsPort:53},SshConfig:{EncryptedHost:"a.example.com",EncryptedPort:22,EncryptedUsername:"u",EncryptedPassword:"synthetic-pass"}}}` | SlowDNS + ns/pubkey/resolver + akun SSH terbaca |
| 20 | Semi-terbaca inject PROXY / PROXY_SNI / DIRECT_SNI, `EncryptedPayload:[]`, `EncryptedServerNameIndication:"s.example.com"` (varian array payload string) | PROXY=Payload+proxy tanpa TLS; PROXY_SNI=Payload+proxy+TLS; DIRECT_SNI=TLS saja SNI terpisah; [] kosong tidak jadi payload |
| 21 | Ekspor terbuka lama `config:[{payload:"GET http://[host] HTTP/1.1\\r\\nHost: [host]\\r\\n\\r\\n",proxy:"p.example.com",sshField:"a.example.com:80@u:synthetic-pass",sni:"",connectionMode:"1",version:"645"}],protections:{}` | SSH Payload, proxyPort 0 = default 80 (443 bila TLS) + catatan, akun dari sshField, escape payload diteruskan |
| 22 | Ekspor terbuka lama connectionMode "3" (websocket) dan "0" dengan `v2rayConfig:{outbounds:[...sintetis]}` | SSH Websocket / V2Ray raw Xray dari v2rayConfig |
| 23 | Ekspor terbuka app_version `config:[{label:"SG",protocol:"vmess",host:"a.example.com",port:443,options:{outbounds:[{protocol:"vmess",settings:{address:"a.example.com",port:443,id:"00000000-0000-4000-8000-000000000001",security:"auto",flow:""},streamSettings:{network:"websocket",wsSettings:{path:"/ws",host:"cdn.example.com"},security:"tls",tlsSettings:{serverName:"s.example.com",allowInsecure:true,fingerprint:"chrome"}}}],selectedMethods:["SlowDns"],customPayload:"",proxy:"p.example.com:8080",payloadSni:"s.example.com",payloadSniVersion:"1.3",payloadSslBypass:true,slowDnsDns:"auto://",slowDnsNs:"ns.example.com",slowDnsPubKey:"<64hex>",slowDnsSettings:{sessions:4,kcpWindow:128,qnameLimit:10}}}]` | VMess WS+TLS path/host/SNI/allowInsecure/fingerprint, metode SlowDNS, resolver otomatis, catatan sessions/kcpWindow/qnameLimit tidak didukung dnstt |
| 24 | Ekspor terbuka `{application:"1FTunnel",format:"1FT1",metadata:{configType:"xray",lockMode:"none",algorithm:"AES"},config:{name:"SG",xray:{protocol:"vless",host:"a.example.com",port:443,uuid:"00000000-0000-4000-8000-000000000001",security:"reality",network:"grpc",serviceName:"svc",sni:"s.example.com",hostHeader:"cdn.example.com",allowInsecure:false,alpn:"h2",flow:"xtls-rprx-vision",fingerprint:"chrome",realityPublicKey:"synthetic",shortId:"ab",spiderX:"/",mode:"auto",slowdns:{mode:"8.8.8.8",nameserver:"ns.example.com",publicKey:"<64hex>"}}}}` | VLESS gRPC+REALITY+SlowDNS resolver 8.8.8.8, alpn tersimpan; catatan metadata AES + spiderX + xray.mode |
| 25 | Teks bebas: `VMess TLS: vmess://<b64> (SG)` + baris `non-TLS vmess://<b64>, gRPC vmess://<b64> httpupgrade vmess://<b64>` host:port sama | 4 config semua masuk (dedup halus transport/TLS), bukan 1 |
| 26 | vmess JSON berisi `slowdns:"ns.example.com",slowdnskey:"<64hex>",sni:"onering:bug.example.com:a.example.com",allowInsecure:true,alpn:"h2,http/1.1"` | Metode SlowDNS + ns/pubkey, SNI=bug.example.com + catatan OneRing, allowInsecure + alpn ke tlsSettings |
