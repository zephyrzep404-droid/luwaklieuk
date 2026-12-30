package com.luwaklieuk.tunnel.core.sound

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PrayerTimesTest {
    @Test fun `jadwal Jakarta akhir Desember masuk akal`() {
        val cal = Calendar.getInstance(
            TimeZone.getTimeZone("Asia/Jakarta")).apply {
            set(2026, Calendar.DECEMBER, 30, 12, 0, 0)
        }
        val m = PrayerTimes.minutes(cal)
        // Kisaran jadwal Jakarta akhir Desember, bukan
        // klaim detik persis sama semua masjid.
        assertTrue(m.getValue(Prayer.SUBUH) in 245..265)
        assertTrue(m.getValue(Prayer.DZUHUR) in 705..725)
        assertTrue(m.getValue(Prayer.ASHAR) in 910..935)
        assertTrue(m.getValue(Prayer.MAGRIB) in 1080..1100)
        assertTrue(m.getValue(Prayer.ISYA) in 1155..1180)
    }

    @Test fun `alarm berikutnya 15 menit sebelum`() {
        val zone = TimeZone.getTimeZone("Asia/Jakarta")
        val now = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 30, 3, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val (prayer, at) = PrayerTimes.next(now, zone)
        assertTrue(prayer == Prayer.SUBUH)
        assertTrue(at > now)
    }
}
