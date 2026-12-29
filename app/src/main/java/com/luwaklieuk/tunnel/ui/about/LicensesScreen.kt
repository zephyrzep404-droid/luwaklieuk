package com.luwaklieuk.tunnel.ui.about

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.openExternalLink
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Lisensi & Tentang (drawer > TENTANG).
 *
 * Atribusi komponen pihak ketiga yang benar-benar masuk APK
 * beserta lisensi yang dipilih untuk komponen dual-license.
 * Kewajiban corresponding source MPL-2.0 (OpenVPN3,
 * Xray-core) dicatat di sini dan di README/docs: source
 * terpin persis + glue/modifikasi Luwaklieuk tersedia di
 * repo project; biner dibangun dari source itu saat build,
 * tidak ada file OpenVPN3 yang dimodifikasi diam-diam.
 */
private data class LicenseEntry(
    val name: String,
    val license: String,
    val note: String,
    // Batch 6 point 38: URL sumber persis, bisa diketuk.
    val url: String? = null
)

private val LICENSE_ENTRIES = listOf(
    LicenseEntry(
        name = "OpenVPN3 3.11.8 (engine OpenVPN native)",
        license = "MPL-2.0 (dipilih dari dual AGPL-3.0-only OR MPL-2.0)",
        note = "Dibangun dari tarball terpin persis " +
            "release/3.11.8 (SHA256 di THIRD_PARTY_NOTICES.md) " +
            "saat build, tanpa modifikasi file upstream + " +
            "glue JNI tulisan Luwaklieuk di repo project " +
            "(app/src/main/cpp-openvpn). Ketuk untuk tarball-nya.",
        url = "https://github.com/OpenVPN/openvpn3/" +
            "archive/refs/tags/release/3.11.8.tar.gz"
    ),
    LicenseEntry(
        name = "Asio 1.32.0",
        license = "Boost Software License 1.0",
        note = "Header-only, dipakai OpenVPN3 (ASIO_STANDALONE)."
    ),
    LicenseEntry(
        name = "OpenSSL 3.5.10",
        license = "Apache-2.0",
        note = "Kripto/TLS engine OpenVPN. Cipher legacy " +
            "BF-CBC/CAST5/RC2 tidak dibangun."
    ),
    LicenseEntry(
        name = "LZ4 1.11.1",
        license = "BSD-2-Clause (library)",
        note = "Kompresi LZ4 OpenVPN. Program CLI LZ4 " +
            "(GPL-2.0) tidak dibangun."
    ),
    LicenseEntry(
        name = "Xray-core / libv2ray (engine V2Ray, Shadowsocks, WireGuard)",
        license = "MPL-2.0",
        note = "AAR AndroidLibXrayLite v26.12.11 terpin " +
            "SHA256 diunduh saat build, tanpa modifikasi; " +
            "go.mod-nya mempin Xray-core " +
            "v1.260327.1-0.20261109052709-676eaf66f8f0. " +
            "AndroidLibXrayLite sendiri LGPL-3.0, REALITY " +
            "di dalamnya MPL-2.0. Ketuk untuk rilis persisnya.",
        url = "https://github.com/2dust/AndroidLibXrayLite/" +
            "releases/tag/v26.12.11"
    ),
    LicenseEntry(
        name = "Data geo (geoip.dat, geosite.dat)",
        license = "GPL-3.0 (Loyalsoldier) + data GeoLite2 " +
            "MaxMind",
        note = "Di dalam aset AAR libv2ray terpin di atas, " +
            "dari Loyalsoldier/v2ray-rules-dat dan " +
            "Loyalsoldier/geoip; termasuk data GeoLite2 " +
            "buatan MaxMind (maxmind.com)."
    ),
    LicenseEntry(
        name = "Modul Go di dalam core Go",
        license = "MPL-2.0 / MIT / BSD-3-Clause per modul",
        note = "REALITY MPL-2.0, wireguard-go MIT, " +
            "dependensi VayDNS (flynn/noise, utls, kcp-go, " +
            "smux, ttlcache, logrus, x/crypto, x/net) " +
            "MIT/BSD-3-Clause, pustaka standar Go " +
            "BSD-3-Clause. Daftar modul persis ada di " +
            "go.mod upstream pada pin masing-masing; " +
            "ringkasannya di THIRD_PARTY_NOTICES.md repo."
    ),
    LicenseEntry(
        name = "Hysteria client v2.14.0 (engine Hysteria2)",
        license = "MIT (HyNetworks/hysteria)",
        note = "Dibangun sendiri dari source terpin " +
            "v2.14.0 saat build untuk Android API 24 " +
            "(biner resmi butuh API lebih baru), " +
            "dijalankan sebagai subprocess."
    ),
    LicenseEntry(
        name = "VayDNS (engine SlowDNS)",
        license = "CC0 1.0 Universal (fork dnstt)",
        note = "Dibangun dari source commit terpin saat build; " +
            "dependensi Go-nya berlisensi permisif."
    ),
    LicenseEntry(
        name = "hev-socks5-tunnel 2.21.0 (tun2socks)",
        license = "MIT (heiher)",
        note = "Meneruskan paket TUN ke SOCKS lokal engine. " +
            "Source di-vendor di repo " +
            "(app/src/main/jni/hev-socks5-tunnel) beserta " +
            "file LICENSE-nya."
    ),
    LicenseEntry(
        name = "lwIP (di dalam hev-socks5-tunnel)",
        license = "BSD-3-Clause (Swedish Institute of " +
            "Computer Science)",
        note = "Stack TCP/IP tun2socks, di-vendor di " +
            "third-part/lwip beserta LICENSE-nya."
    ),
    LicenseEntry(
        name = "yaml + hev-task-system (di dalam hev)",
        license = "MIT (hev)",
        note = "Parser config YAML dan task system " +
            "tun2socks, di-vendor di third-part/yaml dan " +
            "third-part/hev-task-system beserta LICENSE-nya."
    ),
    LicenseEntry(
        name = "JSch 0.2.18 (fork mwiede, engine SSH)",
        license = "Lisensi BSD JSch (teks lengkap di " +
            "repo upstream mwiede/jsch)",
        note = "Client SSH untuk 4 mode SSH + SlowDNS. " +
            "Versi persis yang masuk APK: 0.2.18."
    ),
    LicenseEntry(
        name = "ZXing + ZXing Android Embedded (QR konfig)",
        license = "Apache-2.0",
        note = "Pindai QR kamera, baca QR dari gambar, " +
            "dan buat gambar QR konfig."
    ),
    LicenseEntry(
        name = "AndroidX / Jetpack Compose",
        license = "Apache-2.0",
        note = "UI dan library Android Jetpack " +
            "(Compose BOM 2024.09.00)."
    ),
    LicenseEntry(
        name = "Suara notifikasi & pengingat shalat",
        license = "Buatan tim aconk&bhod",
        note = "Suara Connected/Disconnected cewek dan " +
            "cowok serta pengingat shalat dibuat " +
            "sendiri untuk Luwaklieuk. Nada awal " +
            "pengingat memakai pola Westminster " +
            "Chimes (melodi publik 1793) dengan " +
            "bunyi lonceng sintetis buatan tim, " +
            "bukan rekaman pengumuman stasiun asli."
    ),
    LicenseEntry(
        name = "Kotlin + kotlinx-coroutines",
        license = "Apache-2.0",
        note = "Bahasa dan pustaka standar Kotlin 2.0.20; " +
            "coroutines masuk lewat lifecycle/Compose."
    )
)

@Composable
fun LicensesScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {}
) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                    tint = LuwakTokens.White
                )
            }
            Text(
                tr("Lisensi & Tentang"),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = LuwakTokens.Gold
            )
        }
        val context = LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(LuwakTokens.Card)
                .goldCornerLines(12.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                tr("Tentang"),
                color = LuwakTokens.Gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Luwaklieuk Tunnel VPN " +
                    "v${BuildConfig.VERSION_NAME} " +
                    "(${BuildConfig.VERSION_CODE})\n" +
                    "2026 © aconk&bhod team",
                color = LuwakTokens.White,
                fontSize = 14.sp
            )
            Text(
                "github.com/zephyrzep404-droid/luwaklieuk",
                color = LuwakTokens.Cyan,
                fontSize = 13.sp,
                modifier = Modifier
                    .clickable {
                        // Batch 2 point 11 (audit 21):
                        // gagal membuka tidak lagi diam —
                        // helper menampilkan Toast.
                        openExternalLink(
                            context,
                            "https://github.com/" +
                                "zephyrzep404-droid/" +
                                "luwaklieuk"
                        )
                    }
                    .padding(vertical = 4.dp)
            )
            Text(
                tr(
                    "Kode sumber dan laporan masalah " +
                        "ada di repo itu. Daftar lengkap " +
                        "komponen, pin persis, dan sumbernya " +
                        "ada di THIRD_PARTY_NOTICES.md repo; " +
                        "ringkasannya di bawah."
                ),
                color = LuwakTokens.Muted,
                fontSize = 12.sp
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LICENSE_ENTRIES) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LuwakTokens.Card)
                        .goldCornerLines(12.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        tr(entry.name),
                        color = LuwakTokens.Gold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        tr(entry.license),
                        color = LuwakTokens.White,
                        fontSize = 13.sp
                    )
                    Text(
                        tr(entry.note),
                        color = LuwakTokens.White,
                        fontSize = 13.sp
                    )
                    if (entry.url != null) {
                        Text(
                            entry.url,
                            color = LuwakTokens.Cyan,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable {
                                    openExternalLink(
                                        context, entry.url
                                    )
                                }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
