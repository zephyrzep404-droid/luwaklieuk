package com.luwaklieuk.tunnel.core.sound

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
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

    fun playConnected(context: Context) =
        play(context, R.raw.luwak_connected)

    fun playDisconnected(context: Context) =
        play(context, R.raw.luwak_disconnected)

    private fun play(context: Context, resId: Int) {
        runCatching {
            val audio = context.getSystemService(
                Context.AUDIO_SERVICE
            ) as? AudioManager
            val nm = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as? NotificationManager
            val filter = nm?.currentInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            if (!shouldPlay(
                    AppSettingsStore
                        .readNotificationSoundEnabled(context),
                    audio?.ringerMode
                        ?: AudioManager.RINGER_MODE_NORMAL,
                    filter
                )
            ) return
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
            ) ?: return
            player.setOnCompletionListener { it.release() }
            player.setOnErrorListener { mp, _, _ ->
                mp.release(); true
            }
            player.start()
        }
    }
}
