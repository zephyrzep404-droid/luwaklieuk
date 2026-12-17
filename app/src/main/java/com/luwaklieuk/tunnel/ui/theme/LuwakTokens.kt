package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Design token Luwaklieuk — semua angka & warna UI ada di sini.
 * Komponen TIDAK BOLEH hardcode warna/ukuran sendiri.
 *
 * Poles tema mengikuti mock acuan (Home + editor): latar
 * navy-hampir-hitam, kartu navy gelap, chip tidak terpilih
 * slate, aksen merah menyala/cyan (0.1.37, mock logo emas background merah-cyan). Chip terpilih = isi cyan dengan
 * teks GELAP ([OnCyan]) supaya kontrasnya tinggi — teks
 * pink/putih di atas cyan terang tidak terbaca (temuan
 * screenshot 0.1.13). Gradien CONNECT merah -> cyan seperti mock, sedikit diperdalam supaya teks putih
 * besar tetap kontras.
 */
object LuwakTokens {
    // 0.1.30 neon diperkuat (tes user: Home terasa belum
    // berubah seperti mock): latar mendekati hitam splash,
    // kartu sedikit tembus supaya glow nebula merah/cyan
    // terlihat menembus kartu, border lebih menyala.
    val Background = Color(0xFF03070F)
    val Card = Color(0xE60C1A2C)
    val InnerCard = Color(0xE6172A42)
    val CardBorder = Color(0xFF2E6E8E)
    val Cyan = Color(0xFF00E5FF)
    // Emas HANYA judul (0.1.79): header halaman, section
    // title, judul kartu/baris — di latar gelap kontrasnya
    // 8,95–12,44:1. Isi/keterangan putih; aksen merah
    // (Pink/Danger) + cyan untuk elemen tertentu/tombol
    // utama. Emas TIDAK PERNAH di atas cyan (1,05:1).
    val Gold = Color(0xFFF5C542) // emas logo (0.1.52 grafik trafik)
    // Emas pekat satu warna (0.1.88, pilihan nomor 2 conk
    // dari mock): tulisan bawaan "Luwaklieuk" besar di
    // Banner Promosi, bukan gradien.
    val GoldSolid = Color(0xFFD99A16)
    val Pink = Color(0xFFFF1E2D) // merah menyala (nama lama dipertahankan)
    val Danger = Color(0xFFFF6B6B)
    val Green = Color(0xFF4ADE80)
    val Muted = Color(0xFF9FB4C8)
    val White = Color.White

    // Teks/ikon di atas isi cyan terang (chip terpilih,
    // tombol primer, pill status CONNECTED). Gelap navy,
    // kontras tinggi terhadap Cyan.
    val OnCyan = Color(0xFF04141B)
    // Teks di atas isi pink/merah (pill Tercepat, tombol
    // tercepat): gelap marun, kontras 4,91:1 terhadap Pink
    // (putih hanya 3,84:1, di bawah 4,5:1 untuk teks kecil).
    val OnPink = Color(0xFF2B0208)

    val LogBackground = Color(0xFF081422)
    val NebulaCyan = Color(0xFF00E5FF).copy(alpha = 0.24f)
    val NebulaPink = Color(0xFFFF1E2D).copy(alpha = 0.22f)

    // Tint kartu SAMAR (campuran cyan/merah ke warna dasar
    // navy baru). Tetap gelap supaya teks putih/muted
    // kontras aman; hanya membedakan kartu satu sama lain
    // secara halus. Active Configuration + Log = cyan,
    // Mode Tunneling = merah.
    val CardTintPink = Color(0xFF2A1218)
    val CardBorderTintCyan = Color(0xFF24506E)
    val CardBorderTintPink = Color(0xFF6A2A2E)
    val InnerCardTintCyan = Color(0xFF173A52)
    val InnerCardTintPink = Color(0xFF3A1A20)

    // Gradien cyan <-> merah DI DALAM kartu: tint membaur
    // menyilang kartu di atas dasar navy yang sama — tetap
    // gelap supaya teks terbaca.
    // Active Configuration + Log: cyan kiri -> merah kanan.
    // Mode Tunneling: merah kiri -> cyan kanan (kebalikan).
    val CardGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF0C3049), Color(0xFF0F1D2E), Color(0xFF3D1418))
    )
    val CardGradientPinkToCyan = Brush.horizontalGradient(
        listOf(Color(0xFF3D1418), Color(0xFF0F1D2E), Color(0xFF0C3049))
    )
    // 0.1.95 panel PILIH MODE TUNNELING transparan;
    // 0.1.97 (conk: kurang transparan) panel 82%->65%
    // pekat, kotak mode 72%->60% — latar Home lebih
    // kelihatan, teks tetap 100% pekat supaya terbaca.
    val ModePanelGradient = Brush.horizontalGradient(
        listOf(
            Color(0xA63D1418), Color(0xA60F1D2E),
            Color(0xA60C3049)
        )
    )
    val InnerCardTranslucent = Color(0x99172A42)
    val InnerGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF12344A), Color(0xFF1B2A3E), Color(0xFF44202A))
    )
    val LogGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF0A2A40), Color(0xFF081422), Color(0xFF2E1014))
    )

    // Glow splash screen: radial lembut di belakang logo — cyan dari
    // satu sisi, merah dari sisi lain, logo + teks tetap jelas.
    val SplashGlowCyan = Color(0xFF00E5FF).copy(alpha = 0.30f)

    // CONNECT / tombol primer / chip terpilih: merah ->
    // cyan (mock 0.1.37; 0.1.82 semua tombol cyan penuh
    // diratakan ke gradasi ini + outline emas + teks
    // putih — cyan penuh susah dibaca, laporan conk).
    // 0.1.76 (audit kontras): gradien DIGELAPKAN dan teks
    // di atasnya putih tebal — emas di ujung cyan lama
    // hanya 1,46:1. Putih vs ujung merah 6,11:1, tengah
    // 9,49:1, ujung cyan gelap 4,95:1 (semua >= 4,5:1);
    // emas tetap sebagai garis penuh melingkari tombol.
    val ConnectGradient = Brush.horizontalGradient(
        listOf(Color(0xFFC40E26), Color(0xFF5E3A55), Color(0xFF007A99))
    )
    // Garis/border gradien merah -> cyan (logo, tombol Batal).
    val AccentGradient = Brush.linearGradient(listOf(Pink, Cyan))

    val ScreenPadding = 16.dp
    val CardPadding = 16.dp
    val CardRadius = 20.dp
    val CardSpacing = 14.dp
    val ChipRadius = 14.dp
    val ChipHeight = 42.dp
    val ButtonRadius = 14.dp
    val FieldRadius = 12.dp
    // 0.1.40: pill status + tombol CONNECT sejajar sama
    // besar setengah lebar Home (mock connect-atas) —
    // tinggi 52dp, radius pill = setengah tinggi.
    val ConnectHeight = 52.dp
    val ConnectRadius = 26.dp
}
