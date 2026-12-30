package com.luwaklieuk.tunnel.ui.about

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Panduan Token Payload & Remote Proxy (drawer > TENTANG),
 * gaya Luwaklieuk. Isi jujur: yang didukung engine SSH
 * ditandai didukung; yang belum jalan
 * ditandai belum, bukan dikarang.
 */
private data class GuideEntry(
    val title: String,
    val body: String,
    // null = tanpa tanda (mis. Mulai Cepat).
    val supported: Boolean?
)

private val GUIDE_ENTRIES = listOf(
    GuideEntry(
        "Mulai Cepat",
        "Navigasi bawah: Beranda, Konfig, Utilitas, " +
            "Pengaturan. Mode dipilih dari menu samping " +
            "(ikon menu) > MODE TUNNELING — 10 mode: SSH " +
            "Direct, SSH Websocket, SSH SSL/TLS SNI, SSH " +
            "Payload, V2Ray, SlowDNS, OpenVPN, " +
            "Shadowsocks, WireGuard, " +
            "Hysteria2. Ketuk mode sama dengan konfig " +
            "aktif = edit konfig aktif; mode beda = buat " +
            "konfig baru mode itu. 1. Impor konfig atau " +
            "buat baru di tab Konfig. 2. Ketuk konfig itu " +
            "supaya jadi konfig aktif. 3. Di tab Beranda, " +
            "ketuk CONNECT dan tunggu tulisan CONNECTED. " +
            "4. Cek hasilnya: buka tab Utilitas > Cek IP " +
            "Publik — IP yang tampil harus IP server, " +
            "bukan IP jaringanmu. 5. Selesai memakai, " +
            "ketuk DISCONNECT di Beranda. Kalau gagal, " +
            "baca baris terakhir Panel Log Mini di " +
            "Beranda: di situ tertulis sebab gagalnya. " +
            "Tab Pengaturan berisi pengaturan aplikasi.",
        null
    ),
    GuideEntry(
        "Metode Gabungan",
        "Payload / Enhanced / TLS/SNI / SlowDNS bisa digabung " +
            "per konfig (editor > Lanjutan > Metode Gabungan). " +
            "Cari SNI? Pilih mode SSH SSL/TLS SNI dari menu " +
            "samping > MODE TUNNELING, atau nyalakan " +
            "metode TLS/SNI di editor konfig (tab Konfig " +
            "> ketuk konfig) — kolom SNI " +
            "tampil di bagian inti editor bila TLS aktif. SSH " +
            "Mode Standard atau HCR (HTTP CONNECT ke host:port " +
            "akun, lalu TLS opsional). Urutan nyata SSH: " +
            "SlowDNS / TCP+proxy -> HCR -> TLS/SNI -> Payload -> " +
            "Enhanced -> SSH. Enhanced: sesudah payload, " +
            "banner SSH server (SSH-2.0-dropbear/OpenSSH) " +
            "dibaca & dilepas sebelum handshake — centang " +
            "bila server macet di banner. UDP non-DNS di mode " +
            "SSH diteruskan via UDPGW/BadVPN bila server " +
            "menjalankan badvpn-udpgw (editor > Lanjutan, " +
            "default 127.0.0.1:7300 di server).",
        true
    ),
    GuideEntry(
        "Token server",
        "[host] [server] [port] [host_port] dari konfig. " +
            "[ip] [ip_port] hanya bila ada Custom IP atau host " +
            "berupa IP literal; selain itu kosong + catatan log " +
            "(tidak ditebak dari DNS).",
        true
    ),
    GuideEntry(
        "Token per-protokol",
        "[ssh] [vpn] [openvpn] [v2ray] " +
            "[slowdns]/[slow] + " +
            "varian _host/_port. Nilai host:port konfig; " +
            "SlowDNS host = nameserver DNSTT, port = port " +
            "resolver. Kosong di konfig = kosong + log.",
        true
    ),
    GuideEntry(
        "Token proxy & SNI",
        "[proxy] [proxy_host] [proxy_port]; [sni] " +
            "[sni_host] (kosong = host) [sni_port] (port " +
            "tujuan server).",
        true
    ),
    GuideEntry(
        "Token request",
        "[method]=GET, [protocol]=HTTP/1.1, [ua] " +
            "User-Agent Android, [auth] Basic dari auth " +
            "proxy (kosong bila tidak ada), [ws_key]/[ws-key], " +
            "[crlf] [lfcr] [cr] [lf], ulangi [crlf*2], " +
            "escape \\r \\n. Token case-insensitive.",
        true
    ),
    GuideEntry(
        "Token belum didukung",
        "[raw] [real_raw] [realData] [netData]: belum " +
            "didukung di Luwaklieuk, jadi kosong + catatan " +
            "di log. Token tak dikenal dibiarkan apa " +
            "adanya + catatan.",
        false
    ),
    GuideEntry(
        "Pecah kiriman (split/delay)",
        "[split] [splitNoDelay] [instant_split] memecah " +
            "kiriman tanpa jeda. [delay] " +
            "[delay_split] [split_delay] jeda 1 detik sebelum " +
            "potongan berikutnya. Tiap potongan benar-benar " +
            "dikirim terpisah.",
        true
    ),
    GuideEntry(
        "Rotasi varian",
        "[rotate=a;b;c] memilih varian berurutan tiap " +
            "percobaan connect (pilihan tercatat di log). " +
            "[random=a;b;c] memilih acak. Untuk host/proxy/" +
            "SNI/payload, mis. Host: [rotate=a.com;b.com]. " +
            "[rotate]/[random] tanpa daftar = kosong + log.",
        true
    ),
    GuideEntry(
        "Format remote proxy",
        "host:port, user:pass@host:port, [ipv6]:port, atau " +
            "skema http/https/socks/socks4/socks4a/socks5://. " +
            "Port kosong: http 80, https 443, socks 1080; " +
            "tanpa skema 80, atau 443 di jalur SSL/SNI.",
        true
    ),
    GuideEntry(
        "Cara kerja proxy SSH",
        "http = HTTP CONNECT (+auth), https = TLS ke proxy " +
            "lalu CONNECT, socks5 = handshake SOCKS5 (+auth), " +
            "socks4/socks4a = handshake SOCKS4/4a. Skema lain " +
            "gagal presisi menyebut skemanya, tidak diam-diam " +
            "jadi HTTP CONNECT.",
        true
    ),
    GuideEntry(
        "Resolver SlowDNS",
        "SlowDNS jalan lewat tunnel DNS: isi " +
            "nameserver + public key pasangan dari " +
            "provider yang sama, resolver boleh " +
            "dikosongkan (default) atau diisi alamat " +
            "sendiri — alamat terisi dipakai sebagai " +
            "resolver UDP kecuali lo pilih DoH/DoT " +
            "manual. Record Otomatis mencoba TXT " +
            "hemat, TXT penuh, TXT alternatif, lalu " +
            "NULL terakhir. Pakai " +
            "SSH Mode Standard; HCR di atas SlowDNS " +
            "biasanya gagal. Catatan jujur: sebagian " +
            "server SlowDNS dibuat custom oleh " +
            "pembuat app tertentu dan hanya bisa " +
            "connect dari app itu, walau akun dan " +
            "pengaturannya sama persis. Tapi gagal " +
            "handshake saja belum membuktikan server " +
            "custom — parameter client atau resolver " +
            "juga bisa jadi sebab, dan bukan berarti " +
            "akun lo rusak. Luwaklieuk mendukung " +
            "server SlowDNS standar; server custom " +
            "app lain tidak bisa diakali dari sisi " +
            "Luwaklieuk. DNS (TCP) tersimpan di " +
            "konfig, tapi CONNECT gagal presisi: " +
            "client SlowDNS terpin belum mendukung " +
            "DNS-over-TCP (hanya UDP/DoH/DoT).",
        true
    ),
    GuideEntry(
        "SlowDNS MTU, HCR & DoT",
        "MTU SlowDNS di editor: 0 = otomatis, atau " +
            "25-255. MTU yang diminta diterjemahkan ke " +
            "panjang qname client; MTU efektif sebenarnya " +
            "tertulis di log client dan bisa lebih kecil " +
            "bila nameserver panjang. HCR di atas SlowDNS " +
            "biasanya gagal karena ujung stream DNSTT " +
            "adalah SSH, bukan HTTP proxy — pakai SSH Mode " +
            "Standard. DoT memakai port 853; bila gagal, " +
            "jaringan/resolver bisa memblokir atau " +
            "mengalihkan 853, coba UDP/DoH atau DoT lain.",
        true
    ),
    GuideEntry(
        "Ganti IP & asisten digital",
        "Ganti IP di Utilitas menyalakan Mode Pesawat " +
            "sesaat supaya IP seluler berganti. Android " +
            "tidak mengizinkan aplikasi biasa mengubah " +
            "Mode Pesawat, jadi Luwaklieuk harus dipilih " +
            "sebagai asisten digital dulu (Android 7-9 " +
            "lewat pengaturan aplikasi asistif, Android " +
            "10+ juga bisa lewat dialog peran sistem). " +
            "Memilih Luwaklieuk menggantikan asisten " +
            "lama lo. Kunci layar harus dibuka untuk " +
            "percobaan otomatis, koneksi putus sesaat, " +
            "dan IP baru tidak dijamin berbeda. Toggle " +
            "otomatis per kelompok mode (SlowDNS, SSH " +
            "tanpa SlowDNS, Xray tanpa SlowDNS) hanya " +
            "memicu sesudah sambung ulang gagal, " +
            "maksimal sekali per 10 menit. Terjadwal " +
            "Mati tidak menembak. Mikrofon tidak pernah " +
            "direkam; izin mikrofon di manifest syarat " +
            "pendaftaran asisten dan tidak pernah " +
            "diminta. Tiap perintah memakai sesi asisten " +
            "baru dan perintah mematikan dicoba ulang " +
            "sampai 5 kali; bila Mode Pesawat sudah " +
            "menyala, tombol Ganti IP berubah jadi " +
            "mematikan untuk pemulihan.",
        true
    ),
    GuideEntry(
        "Chrome tidak bisa buka, app lain jalan",
        "Chrome dengan DNS aman tetap menyala " +
            "seharusnya bisa browsing lewat SSH: " +
            "paket QUIC yang servernya tanpa UDPGW " +
            "dan alamat IPv6 dari DNS aman ditolak " +
            "seketika di awal koneksi secara otomatis, " +
            "supaya Chrome langsung memakai TCP dan " +
            "IPv4, bukan sambungan direset. Tidak ada " +
            "pengaturan yang perlu diubah, setelan " +
            "Chrome tidak disentuh, isi DNS aman tidak " +
            "diintip, dan IPv6 tetap tidak bocor ke " +
            "jaringan asli. Channel yang ditolak " +
            "dicoba ulang otomatis sampai 3 kali. " +
            "Luwaklieuk tidak mencegat TLS dan tidak " +
            "mengalihkan DNS aman ke DNS biasa " +
            "diam-diam.",
        true
    ),
    GuideEntry(
        "Suara & Pengingat Shalat",
        "Pengaturan > LOG & NOTIFIKASI: sakelar " +
            "Suara notifikasi menghidupkan atau " +
            "mematikan bunyi Connected dan Disconnected; " +
            "Suara koneksi memilih suara Cewek atau " +
            "Cowok. Sakelar Pengingat shalat " +
            "menghidupkan pengingat suara dua kali, 15 lalu 10 menit " +
            "sebelum Subuh, Dzuhur, Ashar, Magrib, dan " +
            "Isya, suara cewek dan cowok bergantian " +
            "tiap waktu, kalimat penutup bunyi kedua " +
            "acak. Jadwal dihitung offline di HP " +
            "metode Indonesia dengan koordinat " +
            "Jakarta, zona waktu mengikuti HP; di " +
            "luar Jakarta jadwalnya bisa meleset. " +
            "Suara diam saat mode senyap/getar atau " +
            "Jangan Ganggu. Di Android 12 ke atas " +
            "tanpa izin alarm tepat waktu, bunyi " +
            "pengingat bisa bergeser.",
        true
    ),
    GuideEntry(
        "Batas jujur metode",
        "V2Ray: TLS/SNI/allowInsecure/REALITY nyata lewat " +
            "Xray hanya untuk VMess/VLESS/Trojan; sub-protokol " +
            "Shadowsocks/WireGuard/SOCKS5/HTTP menyimpannya " +
            "saja (diabaikan saat connect). SlowDNS + " +
            "V2Ray sudah jalan sejak v0.2.25 untuk " +
            "VMess/VLESS/Trojan transport WebSocket tanpa " +
            "TLS/REALITY/flow; gabungan di luar itu " +
            "ditolak dengan pesan jelas saat CONNECT. " +
            "Payload di atas V2Ray belum dipakai. " +
            "OpenVPN memakai TLS profil .ovpn-nya. " +
            "SNI UDP kosong = otomatis pakai host.",
        false
    )
)

@Composable
fun GuideScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onMenuClick) {
                Icon(
                    LuwakIcons.Menu,
                    contentDescription = tr("Buka menu"),
                    tint = LuwakTokens.Cyan
                )
            }
            IconButton(onClick = onBackClick) {
                Icon(
                    LuwakIcons.ArrowBack,
                    contentDescription = tr("Kembali"),
                    tint = LuwakTokens.Cyan
                )
            }
            Text(
                tr("Panduan Token & Proxy"),
                fontSize = LuwakTokens.TitleSize,
                fontWeight = FontWeight.Bold,
                color = LuwakTokens.Gold
            )
        }
        var expanded by remember { mutableStateOf(setOf(0)) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                tr("Ketuk judul untuk membuka isinya."),
                color = LuwakTokens.Muted, fontSize = LuwakTokens.CaptionSize,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.CardRadius))
                    .background(LuwakTokens.Card)
                    .goldCornerLines()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                GUIDE_ENTRIES.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = LuwakTokens.CardBorder)
                    val open = index in expanded
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = LuwakTokens.RowHeight)
                            .clickable {
                                expanded = if (open) expanded - index else expanded + index
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(
                            tr(entry.title) + when (entry.supported) {
                                true -> tr(" • didukung")
                                false -> tr(" • belum")
                                null -> ""
                            },
                            color = if (entry.supported == false) {
                                LuwakTokens.Danger
                            } else {
                                LuwakTokens.Gold
                            },
                            fontSize = LuwakTokens.RowSize, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(if (open) "▴" else "▾", color = LuwakTokens.Cyan, fontSize = 14.sp)
                    }
                    if (open) {
                        Text(
                            tr(entry.body), color = LuwakTokens.White, fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
