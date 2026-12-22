package com.luwaklieuk.tunnel.core.net

/**
 * Point 12: hasil Ping Semua terikat host saat ping
 * dimulai. Bila host baris itu diedit di tengah jalan,
 * hasil host lama TIDAK boleh menempel ke host baru —
 * hasil baris itu dikosongkan.
 */
object PingResultBinding {
    fun shouldApply(snapshotHost: String, currentHost: String): Boolean =
        snapshotHost == currentHost
}
