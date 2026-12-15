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
    // Panel drawer SOLID (0.1.40): Card tembus (alpha E6)
    // membuat teks Home terlihat menembus drawer dan
    // mengganggu baca — drawer memakai warna pekat ini.
    val DrawerSolid = Color(0xFF0A1626)
    val InnerCard = Color(0xE6172A42)
    val CardBorder = Color(0xFF2E6E8E)
    val Cyan = Color(0xFF00E5FF)
    val Pink = Color(0xFFFF1E2D) // merah menyala (nama lama dipertahankan)
    val PinkBorder = Color(0xFF8A1A1A)
    val Danger = Color(0xFFFF6B6B)
    val Muted = Color(0xFF9FB4C8)
    val White = Color.White

    // Teks/ikon di atas isi cyan terang (chip terpilih,
    // tombol primer, pill status CONNECTED). Gelap navy,
    // kontras tinggi terhadap Cyan.
    val OnCyan = Color(0xFF04141B)
    // Teks di atas isi pink (pill DISCONNECTED/Tercepat).
    val OnPink = Color.White

    val LogBackground = Color(0xFF081422)
    val NebulaCyan = Color(0xFF00E5FF).copy(alpha = 0.24f)
    val NebulaPink = Color(0xFFFF1E2D).copy(alpha = 0.22f)

    // Tint kartu SAMAR (campuran cyan/merah ke warna dasar
    // navy baru). Tetap gelap supaya teks putih/muted
    // kontras aman; hanya membedakan kartu satu sama lain
    // secara halus. Active Configuration + Log = cyan,
    // Mode Tunneling = merah.
    val CardTintCyan = Color(0xFF0E2A3E)
    val CardTintPink = Color(0xFF2A1218)
    val CardBorderTintCyan = Color(0xFF24506E)
    val CardBorderTintPink = Color(0xFF6A2A2E)
    val InnerCardTintCyan = Color(0xFF173A52)
    val InnerCardTintPink = Color(0xFF3A1A20)
    val LogBackgroundTintCyan = Color(0xFF082638)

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
    val InnerGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF12344A), Color(0xFF1B2A3E), Color(0xFF44202A))
    )
    val InnerGradientPinkToCyan = Brush.horizontalGradient(
        listOf(Color(0xFF44202A), Color(0xFF1B2A3E), Color(0xFF12344A))
    )
    val LogGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF0A2A40), Color(0xFF081422), Color(0xFF2E1014))
    )

    // Glow splash screen: radial lembut di belakang logo — cyan dari
    // satu sisi, merah dari sisi lain, logo + teks tetap jelas.
    val SplashGlowCyan = Color(0xFF00E5FF).copy(alpha = 0.30f)
    val SplashGlowPink = Color(0xFFFF1E2D).copy(alpha = 0.28f)
    val SplashRingGradient = Brush.sweepGradient(
        listOf(Cyan, Pink, Cyan)
    )

    // CONNECT / Simpan: merah -> cyan (mock 0.1.37).
    // Ujung-ujungnya sedikit lebih dalam dari Cyan/Pink
    // murni supaya teks putih tebal tetap terbaca.
    val ConnectGradient = Brush.horizontalGradient(
        listOf(Color(0xFFE8112D), Color(0xFF7A4A6A), Color(0xFF00B8D9))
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
