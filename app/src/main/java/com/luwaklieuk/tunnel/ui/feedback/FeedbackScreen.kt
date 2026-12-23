package com.luwaklieuk.tunnel.ui.feedback

import com.luwaklieuk.tunnel.ui.i18n.tr

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.feedback.FEEDBACK_EMAIL
import com.luwaklieuk.tunnel.core.feedback.FEEDBACK_MAX_LOG_LINES
import com.luwaklieuk.tunnel.core.feedback.FeedbackCategory
import com.luwaklieuk.tunnel.core.feedback.feedbackBody
import com.luwaklieuk.tunnel.core.feedback.feedbackIssueUrl
import com.luwaklieuk.tunnel.core.feedback.sanitizeFeedbackText
import com.luwaklieuk.tunnel.core.feedback.feedbackSubject
import com.luwaklieuk.tunnel.core.feedback.feedbackTechnicalInfo
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kritik & Saran (0.1.33, drawer > TENTANG): form kategori
 * (Kritik/Saran/Laporan Bug) + judul + isi, dua pilihan
 * kirim (0.2.20): email ke pengembang lewat aplikasi
 * email perangkat, atau Issue repo publik (halaman issue
 * baru GitHub terisi judul/isi, user sendiri yang Submit,
 * perlu akun GitHub, tanpa token tertanam). Luwaklieuk
 * sendiri tidak mengirim apa pun ke server mana pun.
 * Bila tidak ada aplikasi email/browser, teks disalin ke
 * clipboard + pesan jelas.
 *
 * Info teknis (versi aplikasi, mode aktif, log terakhir)
 * hanya ikut bila checkbox persetujuan dicentang (default
 * OFF), dan log disaring dari username/password/host akun
 * config aktif ([sensitiveValues], lihat FeedbackReport).
 * Pratinjau blok info teknis ditampilkan persis sebelum
 * kirim supaya user memeriksa sendiri isinya.
 *
 * [activeModeLabel] = label mode terpilih di Home;
 * [recentLogLines] = baris log tampilan Home saat ini.
 */
@Composable
fun FeedbackScreen(
    activeModeLabel: String,
    recentLogLines: List<String>,
    sensitiveValues: List<String>,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    // 0.2.36 batch 3 (item 7): draft kritik kotor
    // dilaporkan; keluar wajib dialog buang dulu.
    // draftResetKey naik = draft dibuang beneran.
    onDirtyChanged: (Boolean) -> Unit = {},
    draftResetKey: Int = 0
) {
    val context = LocalContext.current
    // Disimpan sebagai nama String (0.1.34, pola sama
    // dengan Screen di MainActivity): saved state lama
    // yang tidak dikenal jatuh ke SARAN, bukan crash.
    var category by rememberSaveable(
        draftResetKey,
        stateSaver = Saver<FeedbackCategory, String>(
            save = { it.name },
            restore = { name ->
                FeedbackCategory.entries.firstOrNull {
                    it.name == name
                } ?: FeedbackCategory.SARAN
            }
        )
    ) { mutableStateOf(FeedbackCategory.SARAN) }
    var title by rememberSaveable(draftResetKey) { mutableStateOf("") }
    var message by rememberSaveable(draftResetKey) { mutableStateOf("") }
    // Persetujuan eksplisit info teknis: default OFF.
    var includeTechnicalInfo by rememberSaveable(draftResetKey) {
        mutableStateOf(false)
    }
    // Sudah dikirim/disalin tanpa diubah lagi = bersih;
    // mengubah isian sesudahnya mengotori lagi.
    var sentClean by rememberSaveable(draftResetKey) {
        mutableStateOf(false)
    }
    val feedbackDirty = !sentClean && (
        title.isNotBlank() || message.isNotBlank() ||
            category != FeedbackCategory.SARAN ||
            includeTechnicalInfo
        )
    LaunchedEffect(feedbackDirty) {
        onDirtyChanged(feedbackDirty)
    }
    DisposableEffect(Unit) {
        onDispose { onDirtyChanged(false) }
    }
    var statusText by rememberSaveable { mutableStateOf<String?>(null) }
    var statusIsError by rememberSaveable { mutableStateOf(false) }

    val technicalInfo = if (includeTechnicalInfo) {
        feedbackTechnicalInfo(
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            activeModeLabel = activeModeLabel,
            recentLogLines = recentLogLines,
            sensitiveValues = sensitiveValues
        )
    } else {
        null
    }

    /** Judul sesudah saringan sensitif (temuan 14). */
    fun safeTitle(): String =
        sanitizeFeedbackText(title, sensitiveValues)

    fun validatedBody(): String? {
        if (title.isBlank() || message.isBlank()) {
            statusText =
                "Judul dan isi perlu diisi dulu."
            statusIsError = true
            return null
        }
        // Batch 5 (temuan 14): judul/isi tulisan user
        // ikut disaring saringan yang sama dengan log
        // — tempelan konfig/payload/proxy/pin/shortId
        // di isi tidak lagi terkirim apa adanya,
        // terutama ke Issue repo yang publik. Kata
        // biasa tidak diubah; yang diganti hanya nilai
        // sensitif konfig aktif + pola kredensial.
        return feedbackBody(
            category,
            sanitizeFeedbackText(title, sensitiveValues),
            sanitizeFeedbackText(message, sensitiveValues),
            technicalInfo
        )
    }

    fun copyToClipboard(
        body: String,
        destinationLabel: String =
            "Untuk: $FEEDBACK_EMAIL"
    ) {
        val text = destinationLabel + "\n" +
            "Subjek: ${feedbackSubject(category, safeTitle())}\n\n" + body
        val clipboard = context.getSystemService(
            Context.CLIPBOARD_SERVICE
        ) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText(tr("Kritik & Saran Luwaklieuk"), text)
        )
    }

    fun sendViaEmail() {
        val body = validatedBody() ?: return
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$FEEDBACK_EMAIL")
            putExtra(
                Intent.EXTRA_SUBJECT,
                feedbackSubject(category, safeTitle())
            )
            putExtra(Intent.EXTRA_TEXT, body)
        }
        sentClean = true
        try {
            context.startActivity(intent)
            statusText = "Aplikasi email dibuka dengan teks yang " +
                "sudah terisi — periksa, lalu tekan kirim di " +
                "sana. Luwaklieuk tidak mengirim apa pun sendiri."
            statusIsError = false
        } catch (e: ActivityNotFoundException) {
            // Tidak ada aplikasi email: jangan gagal diam-diam,
            // salin teksnya supaya tetap bisa ditempel manual.
            copyToClipboard(body)
            statusText = "Tidak ada aplikasi email di perangkat " +
                "ini. Teks sudah disalin ke clipboard — tempel " +
                "ke email atau chat, kirim ke $FEEDBACK_EMAIL."
            statusIsError = true
        }
    }

    fun sendViaIssue() {
        val body = validatedBody() ?: return
        val url = feedbackIssueUrl(category, safeTitle(), body)
        sentClean = true
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
            )
            statusText = "Halaman Issue repo dibuka dengan " +
                "judul dan isi yang sudah terisi — periksa, " +
                "lalu tekan Submit di sana (perlu akun " +
                "GitHub). Issue repo bersifat publik: jangan " +
                "tulis kata sandi, kredensial, atau konfig. " +
                "Luwaklieuk tidak mengirim apa pun sendiri."
            statusIsError = false
        } catch (e: ActivityNotFoundException) {
            copyToClipboard(
                body,
                "Untuk: Issue repo Luwaklieuk (publik)"
            )
            statusText = "Tidak ada browser di perangkat ini. " +
                "Teks sudah disalin ke clipboard — tempel " +
                "manual ke Issue repo atau email."
            statusIsError = true
        }
    }

    fun copyText() {
        val body = validatedBody() ?: return
        sentClean = true
        copyToClipboard(
            body,
            "Untuk: pengembang Luwaklieuk " +
                "(email $FEEDBACK_EMAIL / Issue repo)"
        )
        statusText = "Teks tersalin ke clipboard — tempel ke " +
            "email atau chat, kirim ke $FEEDBACK_EMAIL."
        statusIsError = false
    }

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
                    contentDescription = tr("Kembali ke Beranda"),
                    tint = LuwakTokens.Cyan
                )
            }
            Text(
                tr("Kritik & Saran"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = LuwakTokens.Gold
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.CardRadius))
                    .background(LuwakTokens.CardGradientCyanToPink)
                    .goldCornerLines()
                    .padding(LuwakTokens.CardPadding)
            ) {
                Text(
                    tr("Email (pribadi) atau Issue repo (publik). Kamu yang menekan kirim/Submit. Jangan tulis kata sandi/kredensial. Judul/isi tetap disaring dari nilai sensitif konfig aktif (host/proxy/payload/pin/shortId/kunci) sebelum dibuka di aplikasi email/browser, tetapi saringan bukan jaminan mutlak — periksa lagi sebelum kirim."),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))

                Text(
                    tr("KATEGORI"),
                    color = LuwakTokens.Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FeedbackCategory.entries.forEach { entry ->
                        val selected = entry == category
                        Text(
                            tr(entry.label),
                            color = if (selected) {
                                LuwakTokens.OnConnectGradient
                            } else {
                                LuwakTokens.White
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = true,
                            modifier = Modifier
                                .weight(1f)
                                .clip(
                                    RoundedCornerShape(
                                        LuwakTokens.ChipRadius
                                    )
                                )
                                // 0.1.82: kategori terpilih
                                // gradasi merah-cyan + outline
                                // emas + teks putih.
                                .then(
                                    if (selected) {
                                        Modifier.background(
                                            LuwakTokens.ConnectGradient
                                        )
                                    } else {
                                        Modifier.background(
                                            LuwakTokens.InnerCard
                                        )
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (selected) {
                                        LuwakTokens.Gold
                                    } else {
                                        LuwakTokens.CardBorder
                                    },
                                    RoundedCornerShape(
                                        LuwakTokens.ChipRadius
                                    )
                                )
                                .clickable { category = entry; sentClean = false }
                                .padding(
                                    horizontal = 2.dp,
                                    vertical = 10.dp
                                )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; sentClean = false },
                    label = { Text(tr("Judul")) },
                    placeholder = {
                        Text(tr("Mis. CONNECT gagal di SSH TLS"))
                    },
                    singleLine = true,
                    colors = feedbackFieldColors(),
                    shape = RoundedCornerShape(LuwakTokens.FieldRadius),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it; sentClean = false },
                    label = { Text(tr("Isi")) },
                    placeholder = {
                        Text(
                            tr(
                                "Langkah, yang terjadi, " +
                                    "yang diharapkan."
                            )
                        )
                    },
                    singleLine = false,
                    minLines = 4,
                    colors = feedbackFieldColors(),
                    shape = RoundedCornerShape(LuwakTokens.FieldRadius),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
                        .clickable {
                            includeTechnicalInfo = !includeTechnicalInfo; sentClean = false
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Checkbox(
                        checked = includeTechnicalInfo,
                        onCheckedChange = {
                            includeTechnicalInfo = it
                            sentClean = false
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = LuwakTokens.Cyan,
                            uncheckedColor = LuwakTokens.Muted,
                            checkmarkColor = LuwakTokens.OnCyan
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tr("Sertakan info teknis"),
                            color = LuwakTokens.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            tr("Versi, mode aktif, $FEEDBACK_MAX_LOG_LINES baris log terakhir yang sudah disanitasi (host/proxy/payload/pin/shortId/kunci disembunyikan). Tanpa centang, hanya kategori, judul, dan isi yang terkirim (email maupun Issue)."),
                            color = LuwakTokens.Muted,
                            fontSize = 11.sp
                        )
                    }
                }

                if (technicalInfo != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Pratinjau info teknis yang akan ikut terkirim:"),
                        // Judul/sub-judul emas (0.1.81), isi putih.
                        color = LuwakTokens.Gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        technicalInfo,
                        color = LuwakTokens.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(
                                RoundedCornerShape(
                                    LuwakTokens.FieldRadius
                                )
                            )
                            .background(LuwakTokens.LogBackground)
                            .border(
                                1.dp,
                                LuwakTokens.CardBorder,
                                RoundedCornerShape(
                                    LuwakTokens.FieldRadius
                                )
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }

                if (statusText != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        statusText!!,
                        color = if (statusIsError) {
                            LuwakTokens.Danger
                        } else {
                            LuwakTokens.Cyan
                        },
                        fontSize = 13.sp
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
                        .background(LuwakTokens.ConnectGradient)
                        .border(
                            1.dp,
                            LuwakTokens.Gold,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                        .clickable { sendViaEmail() }
                ) {
                    Icon(
                        LuwakIcons.Email,
                        contentDescription = null,
                        tint = LuwakTokens.OnConnectGradient,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        tr("Buka Aplikasi Email"),
                        color = LuwakTokens.OnConnectGradient,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    tr("Kirim ke Issue Repo (Publik)"),
                    color = LuwakTokens.Cyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
                        .border(
                            1.dp,
                            LuwakTokens.Cyan,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                        .clickable { sendViaIssue() }
                        .padding(vertical = 12.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    tr("Salin Teks Saja"),
                    color = LuwakTokens.Cyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
                        .border(
                            1.dp,
                            LuwakTokens.Cyan,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                        .clickable { copyText() }
                        .padding(vertical = 12.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** Warna field form, pola editorFieldColors ConfigEditor. */
@Composable
private fun feedbackFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LuwakTokens.White,
    unfocusedTextColor = LuwakTokens.White,
    focusedContainerColor = LuwakTokens.InnerCard,
    unfocusedContainerColor = LuwakTokens.InnerCard,
    cursorColor = LuwakTokens.Cyan,
    focusedBorderColor = LuwakTokens.Cyan,
    unfocusedBorderColor = LuwakTokens.CardBorder,
    errorBorderColor = LuwakTokens.Danger,
    focusedLabelColor = LuwakTokens.Cyan,
    unfocusedLabelColor = LuwakTokens.White,
    focusedPlaceholderColor = LuwakTokens.Muted,
    unfocusedPlaceholderColor = LuwakTokens.Muted
)
