package com.luwaklieuk.tunnel.ui.home.components


import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.i18n.tr
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role

/**
 * Navigation drawer Luwaklieuk redesign 0.1.4 (mockup user).
 * 0.1.86 (B1->C1, mock disetujui conk): Mode Tunneling
 * pindah dari drawer ini ke tombol kanan atas Home;
 * drawer MENU langsung lanjut PENGATURAN, tidak dobel.
 * Isi drawer:
 * - Header: logo + LUWAKLIEUK + VPN Tunneling +
 *   "2026 © aconk&bhod team" + versi BuildConfig.
 * - MENU (0.1.72, mock disetujui conk): satu menu
 *   Konfig saja — Tempel Link/Akun, Impor, Ekspor,
 *   Buat Manual dan Daftar Server + Ping Semua semua
 *   di halaman Konfig yang sama.
 * - PENGATURAN: Auto Ping (ping berkala/keep-alive),
 *   Per-app VPN, DNS Cloudflare 1.1.1.1 (toggle), Panel
 *   Log Mini (toggle).
 * - UTILITAS: Ping Semua Server (sekali jalan, tandai
 *   tercepat di Daftar Server — dulu "Auto Ping Server",
 *   diganti nama 0.1.40 supaya tidak dobel arti dengan
 *   Auto Ping pengaturan), Ping Host, Cek IP Publik,
 *   Tes DNS, Hotspot Lokal, Bersihkan Cache.
 * Tema/panel PERSIS v0.1.39 (koreksi user 0.1.41):
 * hanya urutan menu + ikon yang diperbaiki.
 * - TENTANG: Panduan Token & Proxy, Kritik & Saran (form
 *   email ke pengembang, info teknis hanya atas centang
 *   persetujuan, 0.1.33), Lisensi & Tentang (atribusi
 *   OpenVPN3 MPL-2.0 dan komponen pihak ketiga lain,
 *   0.1.20).
 * 0.1.92 (mock ringkas disetujui conk): satu kartu per
 * bagian — garis emas memudar hanya di kartu, bukan tiap
 * baris; baris lebih pendek, keterangan abu-abu singkat,
 * nilai Auto Ping/Bahasa di kanan. Menu/urutan/ikon sama.
 * Audit 0.1.10: item duplikat/menyesatkan dihapus (Luwak
 * Cloud = halaman Config biasa, Pencari IP = Cek IP,
 * Share Net = hotspot lokal tanpa internet). Setiap baris
 * sekarang satu fungsi unik dengan label jujur.
 */
@Composable
fun LuwakDrawerContent(
    // 0.2.31 (B2 mock conk): mode di drawer garis tiga,
    // logo MODE melayang Home dihapus. Sekarang 10 mode.
    selectedMode: TunnelMode? = null,
    isConnected: Boolean = false,
    // Audit v0.2.32: mode terkunci juga selama
    // menghubungkan/memutus, bukan hanya CONNECTED.
    // Pemanggil meneruskan modeLocked = status bukan
    // DISCONNECTED; default mengikuti isConnected lama.
    modeLocked: Boolean = isConnected,
    onModeSelected: (TunnelMode) -> Unit = {},
    // 0.2.74: tombol konfig pindah dari halaman Konfig
    // ke drawer (kotak merah conk). Aksi diteruskan ke
    // MainActivity -> ConfigScreen, fungsi/dialog lama
    // sama persis, bukan fungsi dobel baru.
    onConfigAction: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.78f)
            .widthIn(max = 292.dp)
            .background(LuwakTokens.Card)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        // Header drawer 0.2.1 (mock koreksi v0.2.0):
        // logo diperbesar pindah ke KANAN, teks kiri
        // bertingkat rapi + garis pemisah gradien +
        // versi sebagai pil kecil berbingkai emas.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 4.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tr("LUWAKLIEUK"),
                    fontSize = 15.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = LuwakTokens.Gold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    tr("VPN TUNNELING"),
                    fontSize = 10.sp,
                    letterSpacing = 5.sp,
                    color = LuwakTokens.Cyan,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    LuwakTokens.Gold,
                                    LuwakTokens.Cyan
                                        .copy(alpha = 0.35f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    tr("2026 © aconk&bhod team"),
                    fontSize = 11.5.sp,
                    color = LuwakTokens.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    tr(
                        "v${BuildConfig.VERSION_NAME} " +
                            "(${BuildConfig.VERSION_CODE})"
                    ),
                    fontSize = 10.sp,
                    color = LuwakTokens.Muted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .border(
                            1.dp,
                            LuwakTokens.Gold.copy(alpha = 0.4f),
                            RoundedCornerShape(99.dp)
                        )
                        .padding(
                            horizontal = 9.dp, vertical = 2.dp
                        )
                )
            }
            Spacer(Modifier.width(8.dp))
            Image(
                painter = painterResource(R.drawable.luwak_logo),
                contentDescription = tr("Logo Luwaklieuk"),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(
                        2.5.dp,
                        LuwakTokens.Gold,
                        CircleShape
                    )
            )
        }
        Spacer(Modifier.height(5.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(5.dp))

        DrawerSectionTitle("MODE TUNNELING")
        DrawerModeGrid(
            TunnelMode.entries,
            selectedMode, modeLocked, onModeSelected
        )
        Text(
            // Helper jujur (audit v0.2.32): mode sama
            // dengan konfig aktif = edit konfig aktif,
            // mode beda = buat konfig baru.
            tr(
                if (modeLocked) {
                    "● terpilih · terkunci saat terhubung"
                } else {
                    "● terpilih · ketuk mode sama = " +
                        "edit, mode beda = buat baru"
                }
            ),
            color = LuwakTokens.Muted, fontSize = 11.sp,
            modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 6.dp)
        )
        DrawerSectionTitle("TAMBAH KONFIG")
        DrawerConfigButton("Tempel Link / Akun / JSON", 40, true) {
            onConfigAction("paste")
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            DrawerConfigButton("Impor File", 38, false, Modifier.weight(1f)) {
                onConfigAction("import")
            }
            DrawerConfigButton("Manual", 38, false, Modifier.weight(1f)) {
                onConfigAction("manual")
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            DrawerConfigButton("Pindai QR", 38, false, Modifier.weight(1f)) {
                onConfigAction("scan")
            }
            DrawerConfigButton("QR dari Gambar", 38, false, Modifier.weight(1f)) {
                onConfigAction("qrimage")
            }
        }
        Spacer(Modifier.height(8.dp))
        DrawerSectionTitle("BAGIKAN · CADANGAN")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            DrawerConfigButton("Ekspor / QR", 38, false, Modifier.weight(1f)) {
                onConfigAction("export")
            }
            DrawerConfigButton("Pulihkan", 38, false, Modifier.weight(1f)) {
                onConfigAction("restore")
            }
        }
        Spacer(Modifier.height(5.dp))
        DrawerConfigButton("Cadangkan Semua", 38, false) {
            onConfigAction("backup")
        }
        // 0.2.74: TENTANG dobel dihapus dari drawer;
        // Panduan/Kritik/Telegram/Cek Update/Lisensi
        // satu pintu di Pengaturan.
    }
}

@Composable
private fun DrawerConfigButton(
    label: String,
    heightDp: Int,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .then(
                if (primary) Modifier.background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                ) else Modifier.background(LuwakTokens.InnerCard)
            )
            .border(
                1.dp,
                if (primary) LuwakTokens.Gold else LuwakTokens.CardBorder,
                RoundedCornerShape(LuwakTokens.ButtonRadius)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            tr(label),
            color = LuwakTokens.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DrawerSectionTitle(title: String) {
    Text(
        // Batch 3 point 19: judul bagian lewat kamus
        // seperti Pengaturan (dulu mentah, "TENTANG"
        // tidak pernah jadi "ABOUT" di English).
        tr(title),
        color = LuwakTokens.Gold,
        // Batch 3 point 15: judul bagian 10sp -> 11sp.
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun DrawerModeGrid(
    modes: List<TunnelMode>,
    selectedMode: TunnelMode?,
    modeLocked: Boolean,
    onModeSelected: (TunnelMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        modes.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                pair.forEach { mode ->
                    val selected = mode == selectedMode
                    Row(
                        modifier = Modifier.weight(1f)
                            // Koreksi mock v0.2.51: semua
                            // chip sama tinggi 52dp (font
                            // sangat besar boleh tumbuh),
                            // nama satu baris sejajar.
                            .heightIn(min = 36.dp)
                            .alpha(if (modeLocked) 0.55f else 1f)
                            .clip(RoundedCornerShape(LuwakTokens.FieldRadius))
                            .background(
                                if (selected) LuwakTokens.Gold.copy(alpha = 0.16f)
                                else LuwakTokens.InnerCard
                            )
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) LuwakTokens.GoldSolid else LuwakTokens.CardBorder,
                                RoundedCornerShape(LuwakTokens.FieldRadius)
                            )
                            // Batch 3 point 14: selectable
                            // (peran radio + keadaan
                            // terpilih) menggantikan
                            // clickable polos — TalkBack
                            // membaca chip satu kali
                            // beserta status terpilihnya,
                            // bukan nama + badge terpisah.
                            .selectable(
                                selected = selected,
                                enabled = !modeLocked,
                                role = Role.RadioButton
                            ) {
                                onModeSelected(mode)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.luwak_logo),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(16.dp)
                                .clip(CircleShape)
                                .border(1.dp, LuwakTokens.Gold, CircleShape)
                        )
                        Text(
                            // Koreksi mock v0.2.51: nama
                            // mode SATU baris sejajar,
                            // tidak lagi membungkus
                            // ("SSH" di atas "SSL/TLS").
                            // Badge dikecilkan supaya nama
                            // + badge muat; ellipsis hanya
                            // pengaman HP/font sangat besar.
                            tr(mode.drawerLabel()),
                            color = LuwakTokens.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                                .padding(start = 6.dp, end = 4.dp)
                        )
                        // 0.2.75 Pilihan 1: titik hijau
                        // terpilih, bukan badge DIPILIH
                        // yang memotong nama mode.
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        LuwakTokens.Green
                                    )
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun TunnelMode.drawerLabel(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH Direct"
    TunnelMode.SSH_WEBSOCKET -> "SSH Websocket"
    TunnelMode.SSH_SSL_TLS -> "SSH SSL/TLS"
    TunnelMode.SSH_PAYLOAD -> "SSH Payload"
    TunnelMode.V2RAY -> "V2Ray"
    TunnelMode.SLOW_DNS -> "SlowDNS"
    TunnelMode.OPEN_VPN -> "OpenVPN"
    TunnelMode.SHADOWSOCKS -> "Shadowsocks"
    TunnelMode.WIREGUARD -> "WireGuard"
    TunnelMode.HYSTERIA2 -> "Hysteria2"
}
