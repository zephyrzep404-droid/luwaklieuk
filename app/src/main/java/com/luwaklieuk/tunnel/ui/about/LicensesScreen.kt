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
    val note: String
)

private val LICENSE_ENTRIES = listOf(
    LicenseEntry(
        name = "OpenVPN3 3.11.8 (engine OpenVPN native)",
        license = "MPL-2.0 (dipilih dari dual AGPL-3.0-only OR MPL-2.0)",
        note = "Dibangun dari source terpin commit 4f3bdef7 " +
            "saat build + glue JNI tulisan Luwaklieuk. " +
            "Corresponding source: tarball terpin persis dan " +
            "glue di repo project (app/src/main/cpp-openvpn)."
    ),
    LicenseEntry(
        name = "Asio 1.32.0",
        license = "Boost Software License 1.0",
        note = "Header-only, dipakai OpenVPN3 (ASIO_STANDALONE)."
    ),
    LicenseEntry(
        name = "mbedTLS 3.6.8",
        license = "Apache-2.0 (dipilih dari dual Apache-2.0 OR GPL-2.0-or-later)",
        note = "Kripto/TLS engine OpenVPN. Cipher BF-CBC " +
            "tidak tersedia di mbedTLS."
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
        note = "AAR AndroidLibXrayLite terpin diunduh saat " +
            "build; corresponding source di repo upstream " +
            "Xray-core/AndroidLibXrayLite."
    ),
    LicenseEntry(
        name = "Hysteria client v2.14.0 (engine Hysteria2)",
        license = "MIT (HyNetworks/hysteria)",
        note = "Biner resmi terpin SHA256 diunduh saat build, " +
            "dijalankan sebagai subprocess."
    ),
    LicenseEntry(
        name = "dnstt (engine SlowDNS)",
        license = "CC0-1.0 / public domain (David Fifield)",
        note = "Dibangun dari source commit terpin saat build; " +
            "dependensi Go-nya berlisensi permisif."
    ),
    LicenseEntry(
        name = "hev-socks5-tunnel (tun2socks)",
        license = "MIT",
        note = "Meneruskan paket TUN ke SOCKS lokal engine."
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
        note = "UI dan library Android Jetpack."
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
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent
                                        .ACTION_VIEW,
                                    android.net.Uri.parse(
                                        "https://github.com/" +
                                            "zephyrzep404-droid/" +
                                            "luwaklieuk"
                                    )
                                )
                            )
                        }
                    }
                    .padding(vertical = 4.dp)
            )
            Text(
                tr(
                    "Kode sumber dan laporan masalah " +
                        "ada di repo itu. Lisensi " +
                        "komponen pihak ketiga di bawah."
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
                        entry.name,
                        color = LuwakTokens.Gold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        entry.license,
                        color = LuwakTokens.White,
                        fontSize = 13.sp
                    )
                    Text(
                        entry.note,
                        color = LuwakTokens.White,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
