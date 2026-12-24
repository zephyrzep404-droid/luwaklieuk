package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pilihan tema UI (0.2.14). SYSTEM = ikut mode gelap/terang HP. */
enum class AppThemeChoice { SYSTEM, DARK, LIGHT_CREAM, LIGHT_CYAN }

/** Tema terapan sesudah SYSTEM diselesaikan. */
enum class ResolvedTheme { DARK, LIGHT_CREAM, LIGHT_CYAN }

/**
 * Design token Luwaklieuk — semua warna UI ada di sini.
 * 0.2.14: warna jadi state Compose; [applyTheme] mengganti
 * palet dan semua layar yang membaca token menggambar ulang.
 * Nama lama dipertahankan: [White] = teks utama (putih di
 * tema gelap, navy gelap di tema terang), [Gold] = judul
 * (emas terang di gelap, emas tua terbaca di terang),
 * [Cyan] = aksen cyan (menyala di gelap, cyan dalam di
 * terang supaya kontras di latar terang).
 */
object LuwakTokens {
    var resolved by mutableStateOf(ResolvedTheme.DARK)
        private set

    var Background by mutableStateOf(Color(0xFF03070F))
    var Card by mutableStateOf(Color(0xE60C1A2C))
    var InnerCard by mutableStateOf(Color(0xE6172A42))
    var CardBorder by mutableStateOf(Color(0xFF2E6E8E))
    var Cyan by mutableStateOf(Color(0xFF00E5FF))
    var Gold by mutableStateOf(Color(0xFFF5C542))
    var GoldSolid by mutableStateOf(Color(0xFFD99A16))
    var Pink by mutableStateOf(Color(0xFFFF1E2D))
    var Danger by mutableStateOf(Color(0xFFFF6B6B))
    // Amber peringatan masa aktif (point 13): terang di
    // gelap, cokelat-amber tua terbaca di tema terang
    // (dulu FBBF24 keras, kontras 1,39:1 di terang).
    var Warning by mutableStateOf(Color(0xFFFBBF24))
    var Green by mutableStateOf(Color(0xFF4ADE80))
    var Muted by mutableStateOf(Color(0xFF9FB4C8))
    var White by mutableStateOf(Color.White)
    var OnCyan by mutableStateOf(Color(0xFF04141B))
    var OnPink by mutableStateOf(Color(0xFF2B0208))
    var LogBackground by mutableStateOf(Color(0xFF081422))
    var NebulaCyan by mutableStateOf(Color(0xFF00E5FF).copy(alpha = 0.24f))
    var NebulaPink by mutableStateOf(Color(0xFFFF1E2D).copy(alpha = 0.22f))
    var CardTintPink by mutableStateOf(Color(0xFF2A1218))
    var CardBorderTintCyan by mutableStateOf(Color(0xFF24506E))
    var CardBorderTintPink by mutableStateOf(Color(0xFF6A2A2E))
    var InnerCardTintCyan by mutableStateOf(Color(0xFF173A52))
    var InnerCardTintPink by mutableStateOf(Color(0xFF3A1A20))
    var CardGradientCyanToPink by mutableStateOf(Brush.horizontalGradient(listOf(Color(0xFF0C3049), Color(0xFF0F1D2E), Color(0xFF3D1418))))
    var CardGradientPinkToCyan by mutableStateOf(Brush.horizontalGradient(listOf(Color(0xFF3D1418), Color(0xFF0F1D2E), Color(0xFF0C3049))))
    var ModePanelGradient by mutableStateOf(Brush.horizontalGradient(listOf(Color(0xA63D1418), Color(0xA60F1D2E), Color(0xA60C3049))))
    // Panel MODE 0.2.10 gelap merah-cyan samar; tema terang
    // panel krem/cyan terang garis emas (mock tema conk).
    var PanelGradient by mutableStateOf(Brush.linearGradient(listOf(Color(0xFF2B1018), Color(0xFF0B1220), Color(0xFF06222B))))
    var InnerCardTranslucent by mutableStateOf(Color(0x99172A42))
    var InnerGradientCyanToPink by mutableStateOf(Brush.horizontalGradient(listOf(Color(0xFF12344A), Color(0xFF1B2A3E), Color(0xFF44202A))))
    var LogGradientCyanToPink by mutableStateOf(Brush.horizontalGradient(listOf(Color(0xFF0A2A40), Color(0xFF081422), Color(0xFF2E1014))))
    var SplashGlowCyan by mutableStateOf(Color(0xFF00E5FF).copy(alpha = 0.30f))
    // Gradien CONNECT sama di semua tema (mock): merah->cyan
    // digelapkan, teks putih, garis emas.
    var ConnectGradient by mutableStateOf(Brush.horizontalGradient(listOf(Color(0xFFC40E26), Color(0xFF5E3A55), Color(0xFF007A99))))
    // Teks/ikon di atas ConnectGradient: gradasi sama
    // gelap di semua tema, jadi selalu putih asli.
    // [White] tidak boleh dipakai di sini — di tema
    // terang isinya navy, tidak terbaca di gradasi
    // (audit ulang v0.2.33 nomor 6, batch 4 v0.2.37).
    val OnConnectGradient = Color.White
    var AccentGradient by mutableStateOf(Brush.linearGradient(listOf(Color(0xFFFF1E2D), Color(0xFF00E5FF))))

    // Satu Sistem Tenang (v0.2.77, Pilihan 1 mock desain
    // modis): satu skala untuk semua layar — tepi 16,
    // antar kartu 10, radius kartu 16 / kolom 12 / chip
    // dan tombol pill, baris 52, chip 40, tombol utama
    // 48 / kedua 44, kolom 48. Warna berani tetap:
    // emas judul, cyan aksi, merah bahaya/utama, hijau
    // terhubung/terpilih. Kontras teks tema terang dan
    // gelap terhitung di atas 4,5:1.
    val ScreenPadding = 16.dp
    val CardPadding = 12.dp
    val CardRadius = 16.dp
    val CardSpacing = 10.dp
    val ChipRadius = 999.dp
    val ChipHeight = 40.dp
    val ButtonRadius = 999.dp
    val FieldRadius = 12.dp
    val RowHeight = 52.dp
    val ButtonHeight = 48.dp
    val SecondaryButtonHeight = 44.dp
    val FieldHeight = 48.dp
    val ConnectHeight = 52.dp
    val ConnectRadius = 26.dp
    // Tipografi satu skala: judul layar 20, judul
    // bagian 11 huruf besar emas, baris 14 tebal,
    // caption 11,5 abu, peringatan 12,5 merah tebal.
    val TitleSize = 20.sp
    val SectionSize = 11.sp
    val RowSize = 14.sp
    val CaptionSize = 11.5.sp
    val WarningSize = 12.5.sp

    fun applyTheme(theme: ResolvedTheme) {
        if (resolved == theme && appliedOnce) return
        appliedOnce = true
        resolved = theme
        when (theme) {
            ResolvedTheme.DARK -> {
                Background = Color(0xFF03070F); Card = Color(0xE60C1A2C)
                InnerCard = Color(0xE6172A42); CardBorder = Color(0xFF2E6E8E)
                Cyan = Color(0xFF00E5FF); Gold = Color(0xFFF5C542)
                GoldSolid = Color(0xFFD99A16); Pink = Color(0xFFFF1E2D)
                Danger = Color(0xFFFF6B6B); Warning = Color(0xFFFBBF24); Green = Color(0xFF4ADE80)
                Muted = Color(0xFF9FB4C8); White = Color.White
                OnCyan = Color(0xFF04141B); OnPink = Color(0xFF2B0208)
                LogBackground = Color(0xFF081422)
                NebulaCyan = Color(0xFF00E5FF).copy(alpha = 0.24f)
                NebulaPink = Color(0xFFFF1E2D).copy(alpha = 0.22f)
                CardTintPink = Color(0xFF2A1218)
                CardBorderTintCyan = Color(0xFF24506E)
                CardBorderTintPink = Color(0xFF6A2A2E)
                InnerCardTintCyan = Color(0xFF173A52)
                InnerCardTintPink = Color(0xFF3A1A20)
                CardGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFF0C3049), Color(0xFF0F1D2E), Color(0xFF3D1418)))
                CardGradientPinkToCyan = Brush.horizontalGradient(listOf(Color(0xFF3D1418), Color(0xFF0F1D2E), Color(0xFF0C3049)))
                ModePanelGradient = Brush.horizontalGradient(listOf(Color(0xA63D1418), Color(0xA60F1D2E), Color(0xA60C3049)))
                PanelGradient = Brush.linearGradient(listOf(Color(0xFF2B1018), Color(0xFF0B1220), Color(0xFF06222B)))
                InnerCardTranslucent = Color(0x99172A42)
                InnerGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFF12344A), Color(0xFF1B2A3E), Color(0xFF44202A)))
                LogGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFF0A2A40), Color(0xFF081422), Color(0xFF2E1014)))
                SplashGlowCyan = Color(0xFF00E5FF).copy(alpha = 0.30f)
            }
            ResolvedTheme.LIGHT_CREAM -> {
                Background = Color(0xFFFAF3E0); Card = Color(0xF2FFFFFF)
                InnerCard = Color(0xFFF3EAD2); CardBorder = Color(0xFFD9A521)
                Cyan = Color(0xFF0E7490); Gold = Color(0xFF8A6108)
                GoldSolid = Color(0xFFB8860B); Pink = Color(0xFFC40E26)
                Danger = Color(0xFFB91C1C); Warning = Color(0xFF92400E); Green = Color(0xFF15803D)
                Muted = Color(0xFF5B6B7A); White = Color(0xFF16222E)
                OnCyan = Color.White; OnPink = Color.White
                LogBackground = Color(0xFFFFFBEB)
                NebulaCyan = Color(0xFF00B8D4).copy(alpha = 0.16f)
                NebulaPink = Color(0xFFFF1E2D).copy(alpha = 0.10f)
                CardTintPink = Color(0xFFFDECEC)
                CardBorderTintCyan = Color(0xFF7FC4D4)
                CardBorderTintPink = Color(0xFFE8A0A8)
                InnerCardTintCyan = Color(0xFFE0F2F7)
                InnerCardTintPink = Color(0xFFFBE3E6)
                CardGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFFE0F2F7), Color(0xFFFFF8E6), Color(0xFFFDECEC)))
                CardGradientPinkToCyan = Brush.horizontalGradient(listOf(Color(0xFFFDECEC), Color(0xFFFFF8E6), Color(0xFFE0F2F7)))
                ModePanelGradient = Brush.horizontalGradient(listOf(Color(0xE6FDECEC), Color(0xE6FFF8E6), Color(0xE6E0F2F7)))
                PanelGradient = Brush.linearGradient(listOf(Color(0xFFFFF8E6), Color(0xFFFAF0D6), Color(0xFFEAF6F9)))
                InnerCardTranslucent = Color(0xCCF3EAD2)
                InnerGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFFE0F2F7), Color(0xFFFFF8E6), Color(0xFFFBE3E6)))
                LogGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFFEAF6F9), Color(0xFFFFFBEB), Color(0xFFFDECEC)))
                SplashGlowCyan = Color(0xFF00B8D4).copy(alpha = 0.20f)
            }
            ResolvedTheme.LIGHT_CYAN -> {
                // Mayoritas cyan muda, merah/emas sedikit (conk).
                Background = Color(0xFFD9F2F8); Card = Color(0xF2F4FCFE)
                InnerCard = Color(0xFFCDEFF7); CardBorder = Color(0xFFD9A521)
                Cyan = Color(0xFF0E7490); Gold = Color(0xFF8A6108)
                GoldSolid = Color(0xFFB8860B); Pink = Color(0xFFC40E26)
                Danger = Color(0xFFB91C1C); Warning = Color(0xFF92400E); Green = Color(0xFF15803D)
                Muted = Color(0xFF40606E); White = Color(0xFF0C2430)
                OnCyan = Color.White; OnPink = Color.White
                LogBackground = Color(0xFFEFFAFE)
                NebulaCyan = Color(0xFF00B8D4).copy(alpha = 0.22f)
                NebulaPink = Color(0xFFFF1E2D).copy(alpha = 0.08f)
                CardTintPink = Color(0xFFFDECEC)
                CardBorderTintCyan = Color(0xFF5FB8CC)
                CardBorderTintPink = Color(0xFFE8A0A8)
                InnerCardTintCyan = Color(0xFFBDE9F4)
                InnerCardTintPink = Color(0xFFFBE3E6)
                CardGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFFCDEFF7), Color(0xFFEFFAFE), Color(0xFFFDECEC)))
                CardGradientPinkToCyan = Brush.horizontalGradient(listOf(Color(0xFFFDECEC), Color(0xFFEFFAFE), Color(0xFFCDEFF7)))
                ModePanelGradient = Brush.horizontalGradient(listOf(Color(0xE6FDECEC), Color(0xE6EFFAFE), Color(0xE6CDEFF7)))
                PanelGradient = Brush.linearGradient(listOf(Color(0xFFEFFAFE), Color(0xFFD9F2F8), Color(0xFFCDEFF7)))
                InnerCardTranslucent = Color(0xCCCDEFF7)
                InnerGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFFBDE9F4), Color(0xFFEFFAFE), Color(0xFFFBE3E6)))
                LogGradientCyanToPink = Brush.horizontalGradient(listOf(Color(0xFFCDEFF7), Color(0xFFEFFAFE), Color(0xFFFDECEC)))
                SplashGlowCyan = Color(0xFF00B8D4).copy(alpha = 0.24f)
            }
        }
        ConnectGradient = Brush.horizontalGradient(listOf(Color(0xFFC40E26), Color(0xFF5E3A55), Color(0xFF007A99)))
        AccentGradient = Brush.linearGradient(listOf(Pink, Cyan))
    }

    private var appliedOnce = false
}

/** Pilihan tema tersimpan + penyelesaian SYSTEM. */
object LuwakThemeState {
    var choice by mutableStateOf(AppThemeChoice.DARK)

    fun resolve(systemDark: Boolean): ResolvedTheme = when (choice) {
        AppThemeChoice.SYSTEM ->
            if (systemDark) ResolvedTheme.DARK else ResolvedTheme.LIGHT_CREAM
        AppThemeChoice.DARK -> ResolvedTheme.DARK
        AppThemeChoice.LIGHT_CREAM -> ResolvedTheme.LIGHT_CREAM
        AppThemeChoice.LIGHT_CYAN -> ResolvedTheme.LIGHT_CYAN
    }
}
