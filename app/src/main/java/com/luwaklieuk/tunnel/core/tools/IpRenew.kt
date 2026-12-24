package com.luwaklieuk.tunnel.core.tools

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.ui.i18n.tr
import java.net.Inet4Address
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ganti IP (0.2.29, mesin diganti 0.2.66).
 *
 * Jujur soal mekanismenya: aplikasi biasa TIDAK bisa
 * mengubah Mode Pesawat, dan menulis
 * Settings.Global.AIRPLANE_MODE_ON langsung (cara lama
 * 0.2.29) ditolak HP. Jalur resmi Android sejak API 23:
 * aplikasi yang dipilih user sebagai asisten digital
 * meminta sistem mengubah Mode Pesawat lewat sesi
 * asisten (ACTION_VOICE_CONTROL_AIRPLANE_MODE dari
 * VoiceInteractionSession.startVoiceActivity, lihat
 * LuwakAssistantService). Pendaftaran asisten memakai
 * jalur lama VoiceInteractionService, jadi Android 7-9
 * ikut bisa dipilih di pengaturan aplikasi asistif;
 * Android 10+ menambah dialog peran sistem.
 *
 * Hasil selalu diverifikasi dari nilai sistem + IP
 * seluler sebelum/sesudah: HP menolak, layar terkunci,
 * atau belum jadi asisten = disebut GAGAL apa adanya,
 * tidak ada ON palsu, dan IP baru tidak dijamin
 * berbeda (tergantung operator).
 */
data class IpRenewSettings(
    /** 0 = Mati, selain itu interval menit terjadwal. */
    val scheduleMinutes: Int = 0,
    val autoSlowDns: Boolean = false,
    val autoSsh: Boolean = false,
    val autoXray: Boolean = false,
    val nextAtMs: Long = 0L,
    val lastResult: String? = null,
    val lastAutoAtMs: Long = 0L
) {
    val scheduled: Boolean get() = scheduleMinutes > 0
}

/** Kelompok mode untuk toggle otomatis saat macet. */
enum class IpRenewGroup { SLOW_DNS, SSH, XRAY, NONE }

object IpRenewLogic {
    val intervals = listOf(15, 28, 30, 60)
    val scheduleOptions = listOf(0, 15, 28, 30, 60)

    /** Jeda minimum antar percobaan otomatis saat macet. */
    const val AUTO_COOLDOWN_MS = 10 * 60_000L

    /** Perintah mati dicoba sampai 5x (0.2.67). */
    const val OFF_ATTEMPTS = 5

    /** Jeda sebelum percobaan mati ke-2..5. */
    val offRetryDelaysMs = listOf(1_000L, 2_000L, 3_000L, 5_000L)

    fun offDelayBeforeAttempt(attempt: Int): Long =
        if (attempt <= 1) 0L
        else offRetryDelaysMs.getOrElse(attempt - 2) { 5_000L }

    fun normalizeInterval(minutes: Int): Int =
        if (minutes in intervals) minutes else 28

    fun normalizeSchedule(minutes: Int): Int =
        if (minutes in scheduleOptions) minutes else 0

    /**
     * Migrasi pengaturan lama (switch + interval) ke
     * dropdown: switch ON jadi intervalnya, OFF jadi
     * Mati. Nilai dropdown tersimpan menang bila ada.
     */
    fun migrateSchedule(
        storedSchedule: Int?,
        legacyEnabled: Boolean,
        legacyInterval: Int
    ): Int = when {
        storedSchedule != null ->
            normalizeSchedule(storedSchedule)
        legacyEnabled -> normalizeInterval(legacyInterval)
        else -> 0
    }

    fun nextAt(nowMs: Long, intervalMinutes: Int): Long =
        nowMs + normalizeInterval(intervalMinutes) * 60_000L

    /**
     * Kelompok konfig: SlowDNS menang (SSH maupun Xray
     * tempelan SlowDNS), lalu Xray/V2Ray, lalu SSH.
     * Mode lain (OpenVPN/Shadowsocks/WireGuard/
     * Hysteria2) tidak punya toggle, tidak memicu.
     */
    fun groupFor(mode: TunnelMode, useSlowDns: Boolean): IpRenewGroup =
        when {
            useSlowDns || mode == TunnelMode.SLOW_DNS ->
                IpRenewGroup.SLOW_DNS
            mode == TunnelMode.V2RAY -> IpRenewGroup.XRAY
            mode == TunnelMode.SSH_DIRECT ||
                mode == TunnelMode.SSH_WEBSOCKET ||
                mode == TunnelMode.SSH_SSL_TLS ||
                mode == TunnelMode.SSH_PAYLOAD ->
                IpRenewGroup.SSH
            else -> IpRenewGroup.NONE
        }

    fun autoEnabledFor(
        settings: IpRenewSettings,
        group: IpRenewGroup
    ): Boolean = when (group) {
        IpRenewGroup.SLOW_DNS -> settings.autoSlowDns
        IpRenewGroup.SSH -> settings.autoSsh
        IpRenewGroup.XRAY -> settings.autoXray
        IpRenewGroup.NONE -> false
    }

    /**
     * Pemicu otomatis hanya bila: toggle kelompok ON,
     * Sambung Ulang Otomatis aktif, dan cooldown lewat
     * (tidak memicu berulang tanpa batas).
     */
    fun shouldAutoTrigger(
        settings: IpRenewSettings,
        group: IpRenewGroup,
        autoReconnect: Boolean,
        nowMs: Long
    ): Boolean =
        autoReconnect &&
            autoEnabledFor(settings, group) &&
            nowMs - settings.lastAutoAtMs >= AUTO_COOLDOWN_MS
}

object IpRenewStore {
    private const val PREFS = "ip_renew"

    fun read(context: Context): IpRenewSettings {
        val p = context.getSharedPreferences(
            PREFS, Context.MODE_PRIVATE
        )
        return IpRenewSettings(
            scheduleMinutes = IpRenewLogic.migrateSchedule(
                storedSchedule = if (
                    p.contains("schedule_minutes")
                ) {
                    p.getInt("schedule_minutes", 0)
                } else {
                    null
                },
                legacyEnabled = p.getBoolean("enabled", false),
                legacyInterval = p.getInt("interval", 28)
            ),
            autoSlowDns = p.getBoolean("auto_slowdns", false),
            autoSsh = p.getBoolean("auto_ssh", false),
            autoXray = p.getBoolean("auto_xray", false),
            nextAtMs = p.getLong("next_at", 0L),
            lastResult = p.getString("last_result", null),
            lastAutoAtMs = p.getLong("last_auto_at", 0L)
        )
    }

    fun save(context: Context, s: IpRenewSettings) {
        val schedule =
            IpRenewLogic.normalizeSchedule(s.scheduleMinutes)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt("schedule_minutes", schedule)
            // Kunci lama ikut ditulis supaya turun versi
            // tidak menghidupkan jadwal yang sudah Mati.
            .putBoolean("enabled", schedule > 0)
            .putInt(
                "interval",
                if (schedule > 0) schedule else 28
            )
            .putBoolean("auto_slowdns", s.autoSlowDns)
            .putBoolean("auto_ssh", s.autoSsh)
            .putBoolean("auto_xray", s.autoXray)
            .putLong("next_at", s.nextAtMs)
            .putString("last_result", s.lastResult)
            .putLong("last_auto_at", s.lastAutoAtMs)
            .apply()
    }
}

/**
 * Hasil satu perintah Mode Pesawat dari satu sesi
 * asisten. [detail] sebab tercatat (kelas pengecualian
 * / nilai sistem tidak berubah), tanpa nilai IP.
 */
data class IpRenewCommandResult(
    val ok: Boolean,
    val detail: String
)

/**
 * Log diagnostik Ganti IP (0.2.67): tahap sesi +
 * sebab penolakan, supaya kegagalan di HP bisa
 * dibedakan sebabnya. Tanpa nilai IP/provider.
 */
object IpRenewDiag {
    fun log(message: String) {
        TunnelLogBus.emit(
            LogLine("Ganti IP diag: $message", LogKind.PINK)
        )
    }
}

/**
 * Jembatan mesin -> sesi asisten. Satu permintaan =
 * satu perintah (nyala ATAU mati) = satu sesi baru
 * (0.2.67; sesi lama terbukti bisa menyalakan tapi
 * perintah kedua dari sesi yang sama gagal di HP
 * conk). VoiceInteractionService mendaftarkan
 * [sessionStarter]; sesi mengonsumsi permintaan lewat
 * [consumePending] dan melaporkan hasil lewat
 * [PendingRequest.complete].
 */
object IpRenewAssistantBridge {
    class PendingRequest(
        val on: Boolean,
        val label: String
    ) {
        private val latch = CountDownLatch(1)
        @Volatile var result: IpRenewCommandResult? = null
            private set

        fun complete(value: IpRenewCommandResult) {
            if (result == null) {
                result = value
                latch.countDown()
            }
        }

        fun awaitResult(
            timeoutMs: Long
        ): IpRenewCommandResult? {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            return result
        }
    }

    @Volatile
    var sessionStarter: (() -> Boolean)? = null

    @Volatile
    private var pending: PendingRequest? = null

    @Synchronized
    fun consumePending(): PendingRequest? {
        val p = pending
        pending = null
        return p
    }

    /**
     * Minta satu sesi baru menjalankan satu perintah.
     * Null = sesi tidak bisa dimulai/dijawab.
     */
    fun requestCommand(
        on: Boolean,
        label: String
    ): IpRenewCommandResult? {
        val starter = sessionStarter
        if (starter == null) {
            IpRenewDiag.log(
                "$label: layanan asisten tidak terdaftar"
            )
            return null
        }
        val request = PendingRequest(on, label)
        synchronized(this) { pending = request }
        val started = runCatching { starter() }
            .onFailure { e ->
                IpRenewDiag.log(
                    "$label: showSession gagal " +
                        e.javaClass.simpleName
                )
            }
            .getOrDefault(false)
        if (!started) {
            synchronized(this) {
                if (pending === request) pending = null
            }
            return null
        }
        val result = request.awaitResult(12_000L)
        synchronized(this) {
            if (pending === request) pending = null
        }
        if (result == null) {
            IpRenewDiag.log(
                "$label: sesi tidak menjawab 12 detik"
            )
        }
        return result
    }
}

object IpRenewEngine {
    private const val REQUEST_CODE = 2907
    const val ACTION_RENEW =
        "com.luwaklieuk.tunnel.action.IP_RENEW"

    private val attempting = AtomicBoolean(false)

    /**
     * True bila Luwaklieuk asisten digital terpilih.
     * Jalur lama (semua Android): komponen asisten di
     * Settings.Secure. Android 10+: peran sistem juga
     * dihitung. Status dibaca apa adanya tiap kali,
     * jadi asisten diganti app lain langsung terlihat.
     */
    fun isAssistant(context: Context): Boolean {
        val pkg = context.packageName
        val secureHit = listOf("assistant", "voice_interaction_service")
            .any { key ->
                val value = runCatching {
                    Settings.Secure.getString(
                        context.contentResolver, key
                    )
                }.getOrNull()
                val component = value?.let {
                    ComponentName.unflattenFromString(it)
                }
                component?.packageName == pkg
            }
        if (secureHit) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false
        }
        val rm = context.getSystemService(RoleManager::class.java)
            ?: return false
        return runCatching {
            rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        }.getOrDefault(false)
    }

    fun assistantStatus(context: Context): String =
        if (isAssistant(context)) {
            "Status asisten: Luwaklieuk aktif sebagai " +
                "asisten digital."
        } else {
            "Status asisten: belum aktif — ketuk Atur " +
                "aplikasi asisten digital lalu pilih " +
                "Luwaklieuk."
        }

    /**
     * Intent mengatur asisten: Android 10+ dialog peran
     * sistem bila tersedia, selain itu pengaturan
     * aplikasi asistif/input suara (jalur Android 7-9).
     */
    fun assistantSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(
                RoleManager::class.java
            )
            if (rm != null && runCatching {
                    rm.isRoleAvailable(
                        RoleManager.ROLE_ASSISTANT
                    )
                }.getOrDefault(false)
            ) {
                return rm.createRequestRoleIntent(
                    RoleManager.ROLE_ASSISTANT
                )
            }
        }
        return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun airplaneSettingsIntent(): Intent =
        Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun airplaneOn(context: Context): Boolean =
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON, 0
        ) != 0

    /**
     * IP seluler jaringan fisik aktif (bukan tunnel):
     * jaringan TRANSPORT_CELLULAR tanpa TRANSPORT_VPN,
     * alamat IPv4 pertama yang bukan loopback.
     */
    fun cellularIp(context: Context): String? {
        val cm = context.getSystemService(
            ConnectivityManager::class.java
        ) ?: return null
        return runCatching {
            cm.allNetworks.firstNotNullOfOrNull { network ->
                val caps = cm.getNetworkCapabilities(network)
                    ?: return@firstNotNullOfOrNull null
                if (!caps.hasTransport(
                        NetworkCapabilities.TRANSPORT_CELLULAR
                    ) ||
                    caps.hasTransport(
                        NetworkCapabilities.TRANSPORT_VPN
                    )
                ) {
                    return@firstNotNullOfOrNull null
                }
                cm.getLinkProperties(network)
                    ?.linkAddresses
                    ?.firstOrNull { link ->
                        val address = link.address
                        address is Inet4Address &&
                            !address.isLoopbackAddress &&
                            !address.isAnyLocalAddress
                    }?.address?.hostAddress
            }
        }.getOrNull()
    }

    /** Baris status halaman Ganti IP, apa adanya. */
    fun statusLine(context: Context): String = when {
        airplaneOn(context) ->
            "Mode Pesawat sedang menyala."
        cellularIp(context) == null ->
            "Jaringan seluler tidak terdeteksi."
        !isAssistant(context) ->
            "Belum jadi asisten digital."
        else -> "Siap."
    }

    private fun keyguardLocked(context: Context): Boolean {
        val km = context.getSystemService(
            KeyguardManager::class.java
        ) ?: return false
        return runCatching { km.isKeyguardLocked }
            .getOrDefault(false)
    }

    /**
     * Matikan Mode Pesawat dengan coba ulang (0.2.67):
     * sampai 5 percobaan, tiap percobaan sesi asisten
     * baru, jeda 1/2/3/5 detik. Layar terkunci di
     * tengah tidak menghentikan percobaan. Return
     * detail sebab terakhir bila tetap gagal.
     */
    private fun turnOffWithRetries(
        context: Context,
        onProgress: (String, Boolean) -> Unit,
        recovery: Boolean
    ): String? {
        var lastDetail = "nilai sistem tidak berubah"
        for (n in 1..IpRenewLogic.OFF_ATTEMPTS) {
            if (!airplaneOn(context)) return null
            val delay = IpRenewLogic.offDelayBeforeAttempt(n)
            if (delay > 0) Thread.sleep(delay)
            if (!airplaneOn(context)) return null
            onProgress(
                if (recovery) {
                    "Memulihkan: mematikan Mode Pesawat " +
                        "(percobaan $n/" +
                        "${IpRenewLogic.OFF_ATTEMPTS})…"
                } else {
                    "Langkah 3/4: mematikan Mode " +
                        "Pesawat, sesi baru (percobaan " +
                        "$n/${IpRenewLogic.OFF_ATTEMPTS})…"
                },
                false
            )
            IpRenewDiag.log(
                "mati percobaan $n: kunci layar=" +
                    "${keyguardLocked(context)}, " +
                    "nilai sistem menyala=" +
                    "${airplaneOn(context)}"
            )
            val result = IpRenewAssistantBridge.requestCommand(
                on = false,
                label = "mati percobaan $n"
            )
            if (result?.ok == true || !airplaneOn(context)) {
                return null
            }
            lastDetail = result?.detail
                ?: "sesi asisten tidak bisa dimulai"
            IpRenewDiag.log(
                "mati percobaan $n gagal: $lastDetail"
            )
        }
        return lastDetail
    }

    private fun waitCellularIp(context: Context): String? {
        var ip: String? = null
        var waitedMs = 0L
        while (waitedMs < 8_000L) {
            ip = cellularIp(context)
            if (ip != null) break
            Thread.sleep(500)
            waitedMs += 500
        }
        return ip
    }

    /**
     * Satu percobaan ganti IP lewat sesi asisten
     * (0.2.67: sesi baru tiap perintah, mati dicoba
     * ulang 5x, pesawat sudah menyala = pemulihan).
     * Memanggil thread harus background. [onProgress]
     * menerima teks langkah + boleh-batal (batal hanya
     * sebelum pesawat menyala; sesudah menyala app
     * wajib tetap mencoba mematikan). IP tidak ditulis
     * ke log, hanya berubah/tidak.
     */
    fun attempt(
        context: Context,
        onProgress: (String, Boolean) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): String {
        if (!attempting.compareAndSet(false, true)) {
            return "Dilewati: percobaan Ganti IP lain " +
                "sedang berjalan."
        }
        try {
            if (!isAssistant(context)) {
                return "Gagal: Luwaklieuk belum dipilih " +
                    "sebagai asisten digital, Mode " +
                    "Pesawat tidak dicoba diubah. Atur " +
                    "dulu atau ganti manual di pengaturan."
            }
            if (keyguardLocked(context)) {
                return "Gagal: kunci layar masih terkunci, " +
                    "percobaan otomatis tidak jalan. " +
                    "Buka kunci layar lalu coba lagi."
            }
            val recovery = airplaneOn(context)
            val ipBefore = if (recovery) {
                null
            } else {
                cellularIp(context)
            }
            if (!recovery) {
                if (isCancelled()) {
                    return "Dibatalkan sebelum Mode " +
                        "Pesawat menyala."
                }
                onProgress(
                    "Langkah 1/4: menyalakan Mode Pesawat…",
                    true
                )
                IpRenewDiag.log(
                    "nyala: kunci layar=" +
                        "${keyguardLocked(context)}"
                )
                val onResult =
                    IpRenewAssistantBridge.requestCommand(
                        on = true, label = "nyala"
                    )
                if (onResult?.ok != true &&
                    !airplaneOn(context)
                ) {
                    if (isCancelled()) {
                        return "Dibatalkan sebelum Mode " +
                            "Pesawat menyala."
                    }
                    val sebab = onResult?.detail
                        ?: "sesi asisten tidak bisa dimulai"
                    return "Gagal: HP menolak menyalakan " +
                        "Mode Pesawat lewat sesi asisten " +
                        "($sebab). Ganti manual lewat " +
                        "pengaturan."
                }
                onProgress(
                    "Langkah 2/4: Mode Pesawat menyala, " +
                        "tunggu 3 detik…",
                    false
                )
                Thread.sleep(3_000)
            }
            val offFailure = turnOffWithRetries(
                context, onProgress, recovery
            )
            if (offFailure != null) {
                return "Mode Pesawat menyala tapi gagal " +
                    "dimatikan lewat sesi asisten " +
                    "sesudah ${IpRenewLogic.OFF_ATTEMPTS} " +
                    "percobaan — matikan manual di " +
                    "pengaturan sekarang. Sebab " +
                    "tercatat: $offFailure."
            }
            onProgress(
                "Langkah 4/4: cek IP seluler kembali…",
                false
            )
            val ipAfter = waitCellularIp(context)
            return when {
                ipAfter == null && recovery ->
                    "Mode Pesawat dimatikan, tapi IP " +
                        "seluler belum kembali terdeteksi. " +
                        "Cek jaringan seluler lo."
                ipAfter == null ->
                    "Mode Pesawat dinyalakan 3 detik lalu " +
                        "dimatikan, tapi IP seluler belum " +
                        "kembali terdeteksi. Cek jaringan " +
                        "seluler lo."
                recovery ->
                    "Berhasil: Mode Pesawat dimatikan, " +
                        "IP seluler kembali terdeteksi."
                ipBefore != null && ipAfter != ipBefore ->
                    "Berhasil: Mode Pesawat sesaat, IP " +
                        "seluler berubah."
                ipBefore != null ->
                    "Mode Pesawat sesaat selesai, tapi IP " +
                        "seluler tidak berubah."
                else ->
                    "Mode Pesawat sesaat selesai, IP " +
                        "seluler terdeteksi lagi."
            }
        } catch (e: Exception) {
            IpRenewDiag.log(
                "attempt error: " + e.javaClass.simpleName
            )
            if (airplaneOn(context)) {
                // Jangan tinggalkan pesawat menyala
                // diam-diam: coba matikan dulu.
                val offFailure = runCatching {
                    turnOffWithRetries(
                        context, onProgress, recovery = true
                    )
                }.getOrNull()
                if (offFailure != null) {
                    return "Mode Pesawat menyala tapi " +
                        "gagal dimatikan lewat sesi " +
                        "asisten sesudah " +
                        "${IpRenewLogic.OFF_ATTEMPTS} " +
                        "percobaan — matikan manual di " +
                        "pengaturan sekarang."
                }
            }
            return "Gagal: ${e.message ?: e.javaClass.simpleName}. " +
                "Mode Pesawat tidak berubah."
        } finally {
            attempting.set(false)
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, IpRenewReceiver::class.java)
            .setAction(ACTION_RENEW)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Pasang alarm berikutnya sesuai dropdown tersimpan. */
    fun schedule(context: Context): IpRenewSettings {
        val current = IpRenewStore.read(context)
        val am = context.getSystemService(AlarmManager::class.java)
        if (!current.scheduled || am == null) {
            am?.cancel(pendingIntent(context))
            val off = current.copy(nextAtMs = 0L)
            IpRenewStore.save(context, off)
            return off
        }
        val next = IpRenewLogic.nextAt(
            System.currentTimeMillis(), current.scheduleMinutes
        )
        // Inexact dengan sengaja: tidak meminta izin alarm
        // persis; jadwal boleh bergeser beberapa menit
        // demi baterai, dan itu disebut di UI.
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next, pendingIntent(context)
        )
        val updated = current.copy(nextAtMs = next)
        IpRenewStore.save(context, updated)
        return updated
    }

    /**
     * Pasang ulang alarm sesudah HP restart / aplikasi
     * diperbarui: AlarmManager menghapus semua alarm
     * saat reboot. Hanya bila dropdown bukan Mati.
     * Jadwal lama yang masih di masa depan dipertahankan
     * persis; yang sudah lewat selama HP mati digeser
     * 1 menit sesudah boot.
     */
    fun rescheduleAfterBoot(context: Context) {
        val current = IpRenewStore.read(context)
        val am = context.getSystemService(AlarmManager::class.java)
            ?: return
        if (!current.scheduled) {
            am.cancel(pendingIntent(context))
            if (current.nextAtMs != 0L) {
                IpRenewStore.save(
                    context, current.copy(nextAtMs = 0L)
                )
            }
            return
        }
        val now = System.currentTimeMillis()
        val next = if (current.nextAtMs > now) {
            current.nextAtMs
        } else {
            now + 60_000L
        }
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next,
            pendingIntent(context)
        )
        IpRenewStore.save(
            context, current.copy(nextAtMs = next)
        )
    }

    fun notifyResult(context: Context, result: String) {
        runCatching {
            val nm = context.getSystemService(
                NotificationManager::class.java
            ) ?: return
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.O
            ) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        "ip_renew", tr("Ganti IP"),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val open = PendingIntent.getActivity(
                context, REQUEST_CODE,
                Intent(
                    context,
                    com.luwaklieuk.tunnel.MainActivity::class.java
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
            nm.notify(
                2907,
                NotificationCompat.Builder(context, "ip_renew")
                    .setSmallIcon(
                        android.R.drawable.stat_sys_warning
                    )
                    .setContentTitle(tr("Ganti IP"))
                    .setContentText(tr(result))
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .bigText(tr(result))
                    )
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
            )
        }
    }
}

/** Penerima alarm ganti IP; jalan di background thread. */
class IpRenewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // Dropdown Mati tidak boleh menembak, walau alarm
        // lama masih tersisa dari pengaturan sebelumnya.
        if (!IpRenewStore.read(context).scheduled) return
        val pending = goAsync()
        Thread {
            try {
                val result = IpRenewEngine.attempt(context)
                val s = IpRenewStore.read(context)
                IpRenewStore.save(
                    context, s.copy(lastResult = result)
                )
                IpRenewEngine.notifyResult(context, result)
                // Jadwalkan putaran berikutnya bila masih
                // bukan Mati.
                IpRenewEngine.schedule(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
