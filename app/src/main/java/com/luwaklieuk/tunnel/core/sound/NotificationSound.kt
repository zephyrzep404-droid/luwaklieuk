package com.luwaklieuk.tunnel.core.sound

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore

/**
 * Suara notifikasi khas Luwaklieuk 0.2.21: operator
 * perempuan lembut "connnnnected" / "disconnnnnect"
 * (pilihan conk). Bunyi sekali saat CONNECTED terbukti
 * dan sekali saat DISCONNECTED final dari sesi yang
 * sempat terhubung; bukan reconnect/Auto Ping.
 * Hormati toggle, mode senyap/getar, dan DND.
 */
object NotificationSound {
    // Referensi kuat: player lokal bisa ter-GC saat receiver
    // selesai, suara kepotong di tengah (bukti HP 0.3.34).
    @Volatile private var activePlayer: MediaPlayer? = null
    @Volatile private var generation = 0

    /** Keputusan murni untuk unit test. */
    fun shouldPlay(
        enabled: Boolean,
        ringerMode: Int,
        interruptionFilter: Int
    ): Boolean {
        if (!enabled) return false
        // RINGER_MODE_SILENT=0, VIBRATE=1, NORMAL=2.
        if (ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return false
        }
        // INTERRUPTION_FILTER_ALL=1 / UNKNOWN=0 boleh;
        // PRIORITY=2, NONE=3, ALARMS=4 = DND aktif.
        return interruptionFilter ==
            NotificationManager.INTERRUPTION_FILTER_ALL ||
            interruptionFilter ==
            NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    fun playConnected(context: Context) = play(
        context,
        if (AppSettingsStore.readNotificationVoice(context) == "MALE")
            R.raw.luwak_connected_male else R.raw.luwak_connected
    )

    fun playDisconnected(context: Context) = play(
        context,
        if (AppSettingsStore.readNotificationVoice(context) == "MALE")
            R.raw.luwak_disconnected_male else R.raw.luwak_disconnected
    )

    /** Suara pengingat shalat: sakelarnya sendiri, tetap
     * hormati mode senyap/getar dan DND. */
    fun playPrayer(
        context: Context, resId: Int,
        onDone: () -> Unit = {}
    ) = play(context, resId, prayer = true, onDone = onDone)

    /** Pengingat kedua: pembuka "10 menit lagi..." lalu
     * kalimat penutup acak, diputar berurutan. */
    fun playPrayerSequence(
        context: Context, firstRes: Int, secondRes: Int,
        onDone: () -> Unit = {}
    ) = play(
        context, firstRes, prayer = true,
        nextRes = secondRes, onDone = onDone)

    /** Pratinjau dari Pengaturan: bunyi lengkap 15 lalu
     * 10 menit untuk satu waktu, tanpa tunggu adzan.
     * Ketuk eksplisit user, jadi tetap bunyi walau
     * pengingat mati / mode senyap. */
    fun playPrayerPreview(
        context: Context, prayer: Prayer,
        onPhase: (Int) -> Unit = {},
        onDone: () -> Unit = {}
    ) {
        val gen = ++generation
        onPhase(15)
        play(context, prayer.firstRes, prayer = true,
            force = true, gen = gen, onDone = {
                if (gen != generation) return@play
                onPhase(10)
                play(context, prayer.secondOpeningRes, prayer = true,
                    nextRes = prayer.randomClosingRes(),
                    force = true, gen = gen, onDone = {
                        if (gen == generation) onDone()
                    })
            })
    }

    /** Berhenti pratinjau (tombol Berhenti di mock). */
    fun stopPrayerPreview() {
        generation++
        activePlayer?.runCatching { stop() }
        activePlayer?.runCatching { release() }
        activePlayer = null
    }

    private fun play(
        context: Context, resId: Int, prayer: Boolean = false,
        nextRes: Int = 0, onDone: () -> Unit = {},
        force: Boolean = false, gen: Int = generation
    ) {
        runCatching {
            val audio = context.getSystemService(
                Context.AUDIO_SERVICE
            ) as? AudioManager
            val nm = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as? NotificationManager
            val filter = nm?.currentInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            if (!force && !shouldPlay(
                    prayer || AppSettingsStore
                        .readNotificationSoundEnabled(context),
                    audio?.ringerMode
                        ?: AudioManager.RINGER_MODE_NORMAL,
                    filter
                )
            ) { onDone(); return }
            val player = MediaPlayer.create(
                context, resId,
                AudioAttributes.Builder()
                    .setUsage(
                        AudioAttributes.USAGE_NOTIFICATION
                    )
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_SPEECH
                    )
                    .build(),
                audio?.generateAudioSessionId() ?: 0
            )
            if (player == null) { onDone(); return }
            activePlayer?.runCatching { release() }
            activePlayer = player
            // CPU tetap bangun selama suara pengingat jalan.
            runCatching {
                player.setWakeMode(
                    context.applicationContext,
                    PowerManager.PARTIAL_WAKE_LOCK)
            }
            player.setOnCompletionListener {
                it.release()
                if (activePlayer === it) activePlayer = null
                if (nextRes != 0) {
                    play(context, nextRes, prayer = prayer,
                        onDone = onDone, force = force, gen = gen)
                } else onDone()
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                if (activePlayer === mp) activePlayer = null
                if (nextRes != 0) {
                    play(context, nextRes, prayer = prayer,
                        onDone = onDone, force = force, gen = gen)
                } else onDone()
                true
            }
            player.start()
        }.onFailure { onDone() }
    }
}
