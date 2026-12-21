package com.luwaklieuk.tunnel.core.sound

import android.app.NotificationManager
import android.media.AudioManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSoundTest {
    @Test fun `bunyi saat ON mode normal tanpa DND`() {
        assertTrue(NotificationSound.shouldPlay(
            true, AudioManager.RINGER_MODE_NORMAL,
            NotificationManager.INTERRUPTION_FILTER_ALL))
    }
    @Test fun `diam saat toggle OFF`() {
        assertFalse(NotificationSound.shouldPlay(
            false, AudioManager.RINGER_MODE_NORMAL,
            NotificationManager.INTERRUPTION_FILTER_ALL))
    }
    @Test fun `diam saat senyap atau getar`() {
        assertFalse(NotificationSound.shouldPlay(
            true, AudioManager.RINGER_MODE_SILENT,
            NotificationManager.INTERRUPTION_FILTER_ALL))
        assertFalse(NotificationSound.shouldPlay(
            true, AudioManager.RINGER_MODE_VIBRATE,
            NotificationManager.INTERRUPTION_FILTER_ALL))
    }
    @Test fun `diam saat DND aktif`() {
        assertFalse(NotificationSound.shouldPlay(
            true, AudioManager.RINGER_MODE_NORMAL,
            NotificationManager.INTERRUPTION_FILTER_NONE))
        assertFalse(NotificationSound.shouldPlay(
            true, AudioManager.RINGER_MODE_NORMAL,
            NotificationManager.INTERRUPTION_FILTER_ALARMS))
    }
}
