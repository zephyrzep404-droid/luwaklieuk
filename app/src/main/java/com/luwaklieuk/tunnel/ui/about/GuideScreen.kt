package com.luwaklieuk.tunnel.ui.about

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
 * ditandai jalan; yang belum terverifikasi semantiknya
 * ditandai belum, bukan dikarang.
 */
private data class GuideEntry(
    val title: String,
    val body: String,
    val supported: Boolean
)

private val GUIDE_ENTRIES = listOf(
    GuideEntry(
        "Metode Gabungan",
        "Payload / Enhanced / TLS/SNI / SlowDNS bisa digabung " +
            "per konfig (editor > Lanjutan > Metode Gabungan). " +
            "Cari SNI? Ketuk chip SSH TLS/SNI di Home, atau " +
            "nyalakan metode TLS/SNI di editor — field SNI " +
            "tampil di bagian inti editor bila TLS aktif. SSH " +
            "Mode Standard atau HCR (HTTP CONNECT ke host:port " +
            "akun, lalu TLS opsional). Urutan nyata SSH: " +
            "SlowDNS/TCP+proxy -> HCR -> TLS/SNI -> Payload -> " +
            "Enhanced -> SSH. Enhanced: sesudah payload, " +
            "banner SSH server (SSH-2.0-dropbear/OpenSSH) " +
            "dibaca & dilepas sebelum handshake — centang " +
            "bila server macet di banner. UDP non-DNS di mode " +
            "SSH diteruskan via UDPGW/BadVPN bila server " +
            "menjalankan badvpn-udpgw (editor > Lanjutan, " +
            "default 127.0.0.1:7300 di server); itu bukan " +
            "protokol UDP Custom dan akun UDP Custom tidak " +
            "kompatibel dengannya.",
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
        "[ssh] [vpn] [openvpn] [v2ray] [psiphon] " +
            "[udp_custom]/[udpcustom] [slowdns]/[slow] + " +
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
        "[raw] [real_raw] [realData] [netData]: semantiknya " +
            "belum terverifikasi di Luwaklieuk, jadi kosong + " +
            "catatan log. Token tak dikenal dibiarkan apa " +
            "adanya + catatan.",
        false
    ),
    GuideEntry(
        "Pecah kiriman (split/delay)",
        "[split] [splitNoDelay] [instant_split] memecah " +
            "kiriman socket tanpa jeda. [delay] " +
            "[delay_split] [split_delay] jeda 1 detik sebelum " +
            "potongan berikutnya. Benar-benar write terpisah.",
        true
    ),
    GuideEntry(
        "Rotasi varian",
        "[rotate=a;b;c] memilih varian berurutan tiap " +
            "percobaan connect (indeks tercatat di log). " +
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
        "Engine proxy SSH",
        "http = HTTP CONNECT (+auth), https = TLS ke proxy " +
            "lalu CONNECT, socks5 = handshake SOCKS5 (+auth), " +
            "socks4/socks4a = handshake SOCKS4/4a. Skema lain " +
            "gagal presisi menyebut skemanya, tidak diam-diam " +
            "jadi HTTP CONNECT.",
        true
    ),
    GuideEntry(
        "SlowDNS resolver",
        "Jenis Otomatis/UDP/DoH/DoT. Otomatis ditebak dari " +
            "bentuk: URL https = DoH, akhiran :853 = DoT, " +
            "selain itu UDP (kosong = 8.8.8.8:53). NS + kunci " +
            "publik DNSTT wajib.",
        true
    ),
    GuideEntry(
        "Batas jujur metode",
        "V2Ray: TLS/SNI/allowInsecure/REALITY nyata lewat " +
            "Xray hanya untuk VMess/VLESS/Trojan; sub-protokol " +
            "Shadowsocks/WireGuard/SOCKS5/HTTP menyimpannya " +
            "saja (diabaikan saat connect). " +
            "Payload/SlowDNS di atas Xray belum dipakai. " +
            "OpenVPN memakai TLS profil .ovpn-nya. Psiphon & " +
            "UDP Custom: metode tersimpan, engine belum ada. " +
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
                    contentDescription = tr("Kembali ke Home"),
                    tint = LuwakTokens.Cyan
                )
            }
            Text(
                tr("Panduan Token & Proxy"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = LuwakTokens.White
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            // Ujung bawah kolom tidak mepet tepi layar.
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(GUIDE_ENTRIES) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LuwakTokens.CardRadius))
                        .background(LuwakTokens.Card)
                        // 0.1.68: border netral lama diganti
                        // garis emas sudut memudar; border
                        // merah penuh hanya penanda semantik
                        // "belum didukung" (judulnya juga
                        // merah), yang didukung cukup emas.
                        .then(
                            if (entry.supported) {
                                Modifier
                            } else {
                                Modifier.border(
                                    1.dp,
                                    LuwakTokens.Danger,
                                    RoundedCornerShape(
                                        LuwakTokens.CardRadius
                                    )
                                )
                            }
                        )
                        .goldCornerLines()
                        .padding(LuwakTokens.CardPadding)
                ) {
                    Text(
                        tr(entry.title) +
                            if (entry.supported) {
                                tr(" • didukung")
                            } else {
                                tr(" • belum")
                            },
                        color = if (entry.supported) {
                            LuwakTokens.Cyan
                        } else {
                            LuwakTokens.Danger
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        entry.body,
                        color = LuwakTokens.White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
