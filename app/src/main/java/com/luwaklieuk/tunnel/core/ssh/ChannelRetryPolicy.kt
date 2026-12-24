package com.luwaklieuk.tunnel.core.ssh

/**
 * Kebijakan coba ulang channel direct-tcpip (0.2.68).
 *
 * Bukti HP conk 2026-12-24: Chrome DNS aman direset
 * karena satu channel SSH ditolak server dan app langsung
 * membalas SOCKS refused tanpa coba ulang. Penolakan
 * channel yang cepat (batas channel bersamaan sesaat)
 * layak dicoba ulang; kegagalan yang lama (timeout
 * jaringan) tidak — mengulanginya hanya menahan Chrome
 * lebih lama tanpa peluang lebih baik.
 */
object ChannelRetryPolicy {

    /** Total percobaan termasuk yang pertama. */
    const val MAX_ATTEMPTS = 3

    /** Jeda sebelum percobaan ke-2 dan ke-3. */
    val DELAYS_MS = listOf(300L, 700L)

    /**
     * Kegagalan yang lebih lama dari ini dianggap timeout
     * jaringan, bukan penolakan channel sesaat.
     */
    const val FAST_FAIL_LIMIT_MS = 4_000L

    /**
     * Boleh coba lagi sesudah percobaan ke-[attempt]
     * (1-based) gagal dalam [elapsedMs]?
     * [stillRunning] false (DISCONNECT/batal user) selalu
     * menang — tidak ada percobaan baru.
     */
    fun shouldRetry(
        attempt: Int,
        elapsedMs: Long,
        stillRunning: Boolean
    ): Boolean =
        stillRunning &&
            attempt in 1 until MAX_ATTEMPTS &&
            elapsedMs <= FAST_FAIL_LIMIT_MS

    /** Jeda sebelum percobaan berikutnya sesudah [attempt]. */
    fun delayAfter(attempt: Int): Long =
        DELAYS_MS.getOrElse(attempt - 1) { DELAYS_MS.last() }
}
