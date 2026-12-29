package com.luwaklieuk.tunnel.core.openvpn

/**
 * Jembatan JNI ke libopenvpn3.so — OpenVPN3 release/3.11.8
 * (commit 4f3bdef7…, lisensi dipilih MPL-2.0) + Asio 1.32.0
 * + OpenSSL 3.5.10 + LZ4 1.11.1, dibangun dari source terpin
 * saat build Gradle (task buildOpenVpn3, lihat
 * app/build.gradle.kts + app/src/main/cpp-openvpn/).
 * Glue C++ tulisan sendiri; kode ics-openvpn (GPL) tidak
 * dipakai.
 *
 * Semua string menyeberang JNI sebagai ByteArray UTF-8
 * (bukan jstring/modified UTF-8). Callback core ke Kotlin
 * lewat [OpenVpnHost].
 *
 * Satu [Session] = satu client OpenVPN3 = satu connect.
 * Urutan wajib upstream: eval -> provideCreds -> connect.
 * connect() core BLOKING, jadi [Session.connect] menjalankannya
 * di thread native dan selesai/gagal dilaporkan lewat
 * [OpenVpnHost.onConnectFinished]. [Session.stop] aman dari
 * thread mana pun. [Session.destroy] menunggu thread connect
 * benar-benar selesai — panggil dari thread latar, jangan
 * dari main thread (risiko ANR bila core lambat berhenti).
 */
object OpenVpnNative {

    @Volatile
    private var loadError: String? = null

    @Volatile
    private var loaded = false

    /**
     * Muat libopenvpn3.so sekali. Mengembalikan null bila
     * berhasil, atau pesan gagal jujur (mis. .so tidak ada di
     * APK / ABI tidak cocok) — engine mengubahnya jadi
     * EngineResult.Failed, bukan crash.
     */
    @Synchronized
    fun ensureLoaded(): String? {
        if (loaded) return null
        loadError?.let { return it }
        return try {
            System.loadLibrary("openvpn3")
            loaded = true
            null
        } catch (e: Throwable) {
            val message = "libopenvpn3.so gagal dimuat: " +
                (e.message ?: e.javaClass.simpleName)
            loadError = message
            message
        }
    }

    /** Hasil eval_config core (profil diparse OpenVPN3). */
    data class EvalResult(
        val error: Boolean,
        val message: String,
        val userlockedUsername: String,
        val profileName: String,
        val friendlyName: String,
        /** True: tidak perlu username/password. */
        val autologin: Boolean,
        /** True: profil External PKI (cert/key di Keystore). */
        val externalPki: Boolean,
        val staticChallenge: String,
        val staticChallengeEcho: Boolean,
        val privateKeyPasswordRequired: Boolean,
        val remoteHost: String,
        val remotePort: String,
        val remoteProto: String
    )

    /** Status provide_creds / connect core. */
    data class NativeStatus(
        val error: Boolean,
        val status: String,
        val message: String
    )

    /** Info koneksi sesudah event CONNECTED (connection_info). */
    data class ConnectionInfo(
        val defined: Boolean,
        val serverHost: String,
        val serverPort: String,
        val serverProto: String,
        val serverIp: String,
        val vpnIp4: String,
        val vpnIp6: String,
        val vpnMtu: String,
        val gw4: String,
        val gw6: String,
        val clientIp: String,
        val tunName: String
    )

    /**
     * Statistik native mentah. Arah TUN (komentar inversion
     * ovpncli.cpp): [tunBytesIn] = ditulis ke TUN = download
     * ke perangkat, [tunBytesOut] = dibaca dari TUN = upload.
     * Transport = byte terenkripsi di socket ke server.
     */
    data class Stats(
        val tunBytesIn: Long,
        val tunPacketsIn: Long,
        val tunErrorsIn: Long,
        val tunBytesOut: Long,
        val tunPacketsOut: Long,
        val tunErrorsOut: Long,
        val transportBytesIn: Long,
        val transportBytesOut: Long,
        val transportPacketsIn: Long,
        val transportPacketsOut: Long,
        /** Ms sejak paket terakhir diterima; -1 = tidak tahu. */
        val lastPacketReceivedMs: Long
    )

    /**
     * Buat sesi native untuk [host]. Null bila library gagal
     * dimuat atau method host tidak lengkap di sisi native
     * (signature berubah) — [ensureLoaded] membedakan sebab
     * pertama.
     */
    fun createSession(host: OpenVpnHost): Session? {
        if (ensureLoaded() != null) return null
        val handle = try {
            nativeCreate(host)
        } catch (e: Throwable) {
            0L
        }
        return if (handle != 0L) Session(handle) else null
    }

    class Session internal constructor(private var handle: Long) {

        val isAlive: Boolean
            get() = handle != 0L

        /**
         * Parse + validasi profil oleh core. Wajib sebelum
         * [provideCreds]/[connect]. [connTimeoutSec] 0 = core
         * retry tanpa batas (engine membatasi connect pertama
         * dengan latch-nya sendiri).
         */
        fun eval(
            profileContent: String,
            guiVersion: String,
            connTimeoutSec: Int = 0,
            compressionMode: String = "no"
        ): EvalResult {
            val fields = nativeEval(
                handle,
                profileContent.toByteArray(Charsets.UTF_8),
                guiVersion.toByteArray(Charsets.UTF_8),
                connTimeoutSec,
                compressionMode.toByteArray(Charsets.UTF_8)
            ).map { String(it, Charsets.UTF_8) }
            fun field(index: Int): String = fields.getOrElse(index) { "" }
            fun flag(index: Int): Boolean = field(index) == "true"
            return EvalResult(
                error = flag(0),
                message = field(1),
                userlockedUsername = field(2),
                profileName = field(3),
                friendlyName = field(4),
                autologin = flag(5),
                externalPki = flag(6),
                staticChallenge = field(7),
                staticChallengeEcho = flag(8),
                privateKeyPasswordRequired = flag(9),
                remoteHost = field(10),
                remotePort = field(11),
                remoteProto = field(12)
            )
        }

        /** Berikan kredensial sebelum [connect]. */
        fun provideCreds(
            username: String,
            password: String,
            proxyUsername: String = "",
            proxyPassword: String = "",
            challengeResponse: String = ""
        ): NativeStatus {
            val fields = nativeProvideCreds(
                handle,
                username.toByteArray(Charsets.UTF_8),
                password.toByteArray(Charsets.UTF_8),
                proxyUsername.toByteArray(Charsets.UTF_8),
                proxyPassword.toByteArray(Charsets.UTF_8),
                challengeResponse.toByteArray(Charsets.UTF_8)
            ).map { String(it, Charsets.UTF_8) }
            return NativeStatus(
                error = fields.getOrElse(0) { "true" } == "true",
                status = fields.getOrElse(1) { "" },
                message = fields.getOrElse(2) { "" }
            )
        }

        /**
         * Mulai connect blocking core di thread native.
         * False = sesi mati / connect sudah pernah dimulai.
         * Selesai (sukses berhenti normal maupun gagal)
         * dilaporkan lewat [OpenVpnHost.onConnectFinished].
         */
        fun connect(): Boolean =
            handle != 0L && nativeConnect(handle)

        /** Minta core berhenti; aman dari thread mana pun. */
        fun stop() {
            if (handle != 0L) nativeStop(handle)
        }

        /** Statistik native; null bila sesi sudah dihancurkan. */
        fun stats(): Stats? {
            if (handle == 0L) return null
            val values = nativeStats(handle)
            if (values.size < 11) return null
            return Stats(
                tunBytesIn = values[0],
                tunPacketsIn = values[1],
                tunErrorsIn = values[2],
                tunBytesOut = values[3],
                tunPacketsOut = values[4],
                tunErrorsOut = values[5],
                transportBytesIn = values[6],
                transportBytesOut = values[7],
                transportPacketsIn = values[8],
                transportPacketsOut = values[9],
                lastPacketReceivedMs = values[10]
            )
        }

        fun connectionInfo(): ConnectionInfo {
            val fields = if (handle == 0L) {
                emptyList()
            } else {
                nativeConnectionInfo(handle)
                    .map { String(it, Charsets.UTF_8) }
            }
            fun field(index: Int): String = fields.getOrElse(index) { "" }
            return ConnectionInfo(
                defined = field(0) == "true",
                serverHost = field(1),
                serverPort = field(2),
                serverProto = field(3),
                serverIp = field(4),
                vpnIp4 = field(5),
                vpnIp6 = field(6),
                vpnMtu = field(7),
                gw4 = field(8),
                gw6 = field(9),
                clientIp = field(10),
                tunName = field(11)
            )
        }

        /**
         * Hentikan core, tunggu thread connect selesai, bebaskan
         * sesi native + global ref host. BLOKING sampai core
         * berhenti — panggil dari thread latar. Idempoten.
         */
        @Synchronized
        fun destroy() {
            val current = handle
            if (current == 0L) return
            handle = 0L
            nativeDestroy(current)
        }
    }

    // --- JNI (nama + signature kontrak openvpn_jni.cpp) ---
    private external fun nativeCreate(host: OpenVpnHost): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeEval(
        handle: Long,
        content: ByteArray,
        guiVersion: ByteArray,
        connTimeoutSec: Int,
        compressionMode: ByteArray
    ): Array<ByteArray>

    private external fun nativeProvideCreds(
        handle: Long,
        username: ByteArray,
        password: ByteArray,
        proxyUsername: ByteArray,
        proxyPassword: ByteArray,
        response: ByteArray
    ): Array<ByteArray>

    private external fun nativeConnect(handle: Long): Boolean
    private external fun nativeStop(handle: Long)
    private external fun nativeStats(handle: Long): LongArray
    private external fun nativeConnectionInfo(
        handle: Long
    ): Array<ByteArray>
}
