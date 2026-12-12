package com.luwaklieuk.tunnel.core.v2ray

import android.content.Context
import android.provider.Settings
import android.util.Base64
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pembungkus tipis di atas libv2ray (Xray-core, AAR dari
 * 2dust/AndroidLibXrayLite v26.12.11 — AAR yang sama dengan yang
 * dipakai v2rayNG di CI-nya). API-nya diverifikasi dari
 * classes.jar asli (javap) + sumber Go-nya
 * (AndroidLibXrayLite/libv2ray_main.go). Lihat docs/V2RAY_CORE.md.
 *
 * Pola pemakaian (sama seperti v2rayNG CoreNativeManager):
 *  1. init(context) SEKALI per proses — Seq.setContext +
 *     Libv2ray.initCoreEnv(assetPath, deviceId).
 *  2. newController(onLog) lalu controller.startLoop(configJson, 0).
 *     Argumen ke-2 adalah TUN fd: 0 = TANPA TUN (mode proxy-only).
 *     Luwaklieuk TIDAK memberikan TUN ke core — TUN dipegang
 *     LuwakVpnService + hev-socks5-tunnel, dan hev meneruskan
 *     trafik ke SOCKS inbound core di 127.0.0.1:{socksPort}
 *     (sama seperti arsitektur SSH + Websocket).
 *  3. stop(controller) -> controller.stopLoop().
 *
 * startLoop() TIDAK blocking (sumber Go: startCore() mem-parse
 * config, membuat instance, Start(), lalu return) — jadi engine
 * boleh memanggilnya langsung di thread background service, lalu
 * mengecek getIsRunning().
 *
 * init() dipanggil dari MainActivity.onCreate DAN dari
 * LuwakVpnService sebelum engine jalan (kalau service di-restart
 * sistem tanpa MainActivity). AtomicBoolean membuatnya idempotent.
 * Kalau init gagal (mis. .so tidak termuat), init() melempar —
 * pemanggil harus menangkap dan engine akan gagal dengan jujur.
 *
 * Catatan soal deviceId: v2rayNG memakai
 * Settings.Secure.ANDROID_ID.toByteArray() — itu KONSTANTA string
 * "android_id", bukan ID perangkat asli (sepertinya bug di
 * v2rayNG). Di sini dipakai ID perangkat ASLI (getString) karena
 * XUDP base key memang harus stabil per perangkat, bukan sama
 * di semua perangkat. Kalau gagal dibaca, kirim "" (core tetap
 * jalan — key kosong diizinkan sumber Go-nya).
 */
object V2RayCore {

    private val initialized = AtomicBoolean(false)

    /**
     * Inisialisasi environment core. Idempotent — panggilan ke-2
     * dan seterusnya tidak melakukan apa-apa. Melempar kalau
     * native lib gagal dimuat / init gagal.
     */
    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        try {
            val appContext = context.applicationContext
            Seq.setContext(appContext)
            val assetPath = appContext.getDir("assets", Context.MODE_PRIVATE).absolutePath
            Libv2ray.initCoreEnv(assetPath, deviceId(appContext))
        } catch (e: Throwable) {
            initialized.set(false)
            throw e
        }
    }

    /** Versi core untuk log, misal "Lib v40, Xray-core v1.26...". */
    fun version(): String = runCatching { Libv2ray.checkVersionX() }.getOrDefault("?")

    /** Buat controller baru dengan callback yang meneruskan status core ke log. */
    fun newController(onLog: ((LogLine) -> Unit)? = null): CoreController {
        return Libv2ray.newCoreController(V2RayCallback(onLog))
    }

    private fun deviceId(context: Context): String {
        return try {
            val id = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID
            ) ?: return ""
            val bytes = id.toByteArray(Charsets.UTF_8).copyOf(32)
            Base64.encodeToString(bytes, Base64.NO_PADDING or Base64.URL_SAFE)
        } catch (_: Exception) {
            ""
        }
    }

    private class V2RayCallback(
        private val onLog: ((LogLine) -> Unit)?
    ) : CoreCallbackHandler {
        override fun startup(): Long {
            onLog?.invoke(LogLine("V2Ray core started", LogKind.CYAN))
            return 0
        }

        override fun shutdown(): Long {
            onLog?.invoke(LogLine("V2Ray core stopped", LogKind.NORMAL))
            return 0
        }

        override fun onEmitStatus(code: Long, message: String?): Long {
            if (!message.isNullOrBlank()) {
                onLog?.invoke(LogLine("V2Ray: $message", LogKind.NORMAL))
            }
            return 0
        }
    }
}
