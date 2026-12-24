package com.luwaklieuk.tunnel.service

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.luwaklieuk.tunnel.MainActivity
import com.luwaklieuk.tunnel.core.tools.IpRenewAssistantBridge
import com.luwaklieuk.tunnel.core.tools.IpRenewCommandResult
import com.luwaklieuk.tunnel.core.tools.IpRenewDiag
import com.luwaklieuk.tunnel.core.tools.IpRenewEngine
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Pendaftaran asisten digital Luwaklieuk (0.2.66).
 *
 * Satu-satunya tugas asisten ini: menjalankan siklus
 * Mode Pesawat sesaat untuk Ganti IP lewat jalur resmi
 * ACTION_VOICE_CONTROL_AIRPLANE_MODE dari sesi asisten.
 * Tidak ada pengenalan suara, tidak ada rekaman
 * mikrofon: RecognitionService di bawah wajib ada
 * supaya Android mau mendaftarkan asisten (parser
 * VoiceInteractionServiceInfo menolak tanpa itu), dan
 * permintaan dengar selalu dijawab error jujur.
 * Izin RECORD_AUDIO dideklarasikan karena pendaftaran
 * asisten mensyaratkannya di manifest, tapi tidak
 * pernah diminta runtime dan tidak pernah dipakai.
 *
 * Service ini hanya berjalan bila user sendiri memilih
 * Luwaklieuk sebagai asisten digital; memilihnya
 * menggantikan asisten lama user (disebut di UI).
 */
class LuwakAssistantService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
        IpRenewAssistantBridge.sessionStarter = {
            runCatching {
                showSession(Bundle(), 0)
                true
            }.onFailure { e ->
                IpRenewDiag.log(
                    "showSession gagal: " +
                        e.javaClass.simpleName
                )
            }.getOrDefault(false)
        }
    }

    override fun onShutdown() {
        IpRenewAssistantBridge.sessionStarter = null
        super.onShutdown()
    }
}

class LuwakAssistantSessionService :
    VoiceInteractionSessionService() {

    override fun onNewSession(args: Bundle?):
        VoiceInteractionSession =
        LuwakAssistantSession(this)
}

class LuwakAssistantSession(
    private val service: VoiceInteractionSessionService
) : VoiceInteractionSession(service) {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var label: String = "sesi"

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        IpRenewDiag.log("$label: sesi tampil")
    }

    override fun onHide() {
        IpRenewDiag.log("$label: sesi sembunyi")
        super.onHide()
    }

    override fun onDestroy() {
        IpRenewDiag.log("$label: sesi selesai")
        super.onDestroy()
    }

    override fun onCreate() {
        super.onCreate()
        val request = IpRenewAssistantBridge.consumePending()
        if (request == null) {
            // Dipanggil user sebagai asisten (gestur/tombol
            // home): Luwaklieuk bukan asisten suara, buka
            // aplikasinya saja, jangan pura-pura mendengar.
            runCatching {
                startAssistantActivity(
                    Intent(service, MainActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK
                        )
                )
            }
            finish()
            return
        }
        label = request.label
        IpRenewDiag.log("$label: sesi dibuat")
        Thread {
            val result = runCatching {
                requestAirplane(request.on)
            }.getOrElse { e ->
                IpRenewCommandResult(
                    ok = IpRenewEngine.airplaneOn(service) ==
                        request.on,
                    detail = "error sesi " +
                        e.javaClass.simpleName
                )
            }
            request.complete(result)
            mainHandler.post { runCatching { finish() } }
        }.apply {
            isDaemon = true
            name = "luwak-assistant-ip-renew"
        }.start()
    }

    /**
     * Satu perintah saja per sesi (0.2.67): kirim
     * ACTION_VOICE_CONTROL_AIRPLANE_MODE, pengecualian
     * startVoiceActivity dicatat kelasnya (tidak
     * ditelan), lalu verifikasi nilai sistem maks
     * 4 detik.
     */
    private fun requestAirplane(
        on: Boolean
    ): IpRenewCommandResult {
        val intent = Intent(
            Settings.ACTION_VOICE_CONTROL_AIRPLANE_MODE
        ).putExtra(Settings.EXTRA_AIRPLANE_MODE_ENABLED, on)
        val sent = CountDownLatch(1)
        var sendError: String? = null
        mainHandler.post {
            try {
                startVoiceActivity(intent)
                IpRenewDiag.log(
                    "$label: perintah terkirim " +
                        "(nyala=$on)"
                )
            } catch (e: Exception) {
                sendError = e.javaClass.simpleName
                IpRenewDiag.log(
                    "$label: startVoiceActivity ditolak " +
                        e.javaClass.simpleName
                )
            } finally {
                sent.countDown()
            }
        }
        sent.await(2, TimeUnit.SECONDS)
        var waitedMs = 0L
        while (waitedMs < 4_000L) {
            if (IpRenewEngine.airplaneOn(service) == on) {
                IpRenewDiag.log(
                    "$label: nilai sistem sesuai " +
                        "(nyala=$on)"
                )
                return IpRenewCommandResult(
                    ok = true, detail = "terverifikasi"
                )
            }
            Thread.sleep(250)
            waitedMs += 250
        }
        val ok = IpRenewEngine.airplaneOn(service) == on
        IpRenewDiag.log(
            "$label: verifikasi akhir nyala=" +
                "${IpRenewEngine.airplaneOn(service)} " +
                "target=$on"
        )
        return IpRenewCommandResult(
            ok = ok,
            detail = sendError?.let {
                "startVoiceActivity ditolak $it"
            } ?: "nilai sistem tidak berubah"
        )
    }
}

/**
 * Wajib untuk pendaftaran asisten, sengaja tidak
 * mendengar apa pun: Luwaklieuk tidak punya fitur
 * suara, jadi permintaan pengenalan dijawab error
 * jujur, mikrofon tidak pernah dibuka.
 */
class LuwakRecognitionService : RecognitionService() {

    override fun onStartListening(
        recognizerIntent: Intent,
        listener: Callback
    ) {
        runCatching {
            listener.error(
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
            )
        }
    }

    override fun onCancel(listener: Callback) {
        // Tidak ada sesi dengar yang berjalan.
    }

    override fun onStopListening(listener: Callback) {
        // Tidak ada sesi dengar yang berjalan.
    }
}
