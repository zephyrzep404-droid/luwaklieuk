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
import com.luwaklieuk.tunnel.core.tools.IpRenewEngine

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
            showSession(Bundle(), 0)
            true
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
        Thread {
            val result = runCatching { cycleAirplane() }
                .getOrElse { e ->
                    "Gagal: sesi asisten error " +
                        "(${e.message ?: e.javaClass.simpleName}). " +
                        "Mode Pesawat tidak berubah."
                }
            request.complete(result)
            mainHandler.post { runCatching { finish() } }
        }.apply {
            isDaemon = true
            name = "luwak-assistant-ip-renew"
        }.start()
    }

    /**
     * Nyalakan Mode Pesawat lewat activity sistem,
     * verifikasi nilai sistem berubah, tunggu 3 detik,
     * matikan lagi, verifikasi. Return
     * [IpRenewEngine.RESULT_CYCLED] hanya bila dua-duanya
     * terbukti; selain itu kalimat gagal jujur.
     */
    private fun cycleAirplane(): String {
        if (!requestAirplane(true)) {
            return "Gagal: HP menolak menyalakan Mode " +
                "Pesawat lewat sesi asisten (nilai sistem " +
                "tidak berubah). Ganti manual lewat " +
                "pengaturan."
        }
        Thread.sleep(3_000)
        if (!requestAirplane(false)) {
            return "Mode Pesawat menyala tapi gagal " +
                "dimatikan lewat sesi asisten — matikan " +
                "manual di pengaturan sekarang."
        }
        return IpRenewEngine.RESULT_CYCLED
    }

    private fun requestAirplane(on: Boolean): Boolean {
        val intent = Intent(
            Settings.ACTION_VOICE_CONTROL_AIRPLANE_MODE
        ).putExtra(Settings.EXTRA_AIRPLANE_MODE_ENABLED, on)
        val started = runCatching {
            mainHandler.post {
                runCatching {
                    startVoiceActivity(intent)
                }
            }
            true
        }.getOrDefault(false)
        if (!started) return false
        // Activity sistem mengubah nilai secara async;
        // tunggu bukti nilai sistem, maks 6 detik.
        var waitedMs = 0L
        while (waitedMs < 6_000L) {
            if (IpRenewEngine.airplaneOn(service) == on) {
                return true
            }
            Thread.sleep(250)
            waitedMs += 250
        }
        return IpRenewEngine.airplaneOn(service) == on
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
