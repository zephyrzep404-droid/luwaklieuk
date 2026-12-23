package com.luwaklieuk.tunnel.core.ssh

import android.content.Context
import android.util.Base64
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.UserInfo
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.safeString
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Verifikasi host key SSH model TOFU (trust on first use),
 * pengganti StrictHostKeyChecking=no lama.
 *
 * Perilaku persis:
 *  - Connect PERTAMA ke satu identitas server: fingerprint
 *    SHA256 host key yang diterima server disimpan, di-log,
 *    connect lanjut seperti sebelumnya (config impor memang
 *    tidak membawa host key, jadi tidak ada yang bisa
 *    diverifikasi pada kontak pertama — itu batas TOFU).
 *  - Connect BERIKUTNYA: host key wajib sama persis dengan
 *    yang tersimpan. Beda = connect dibatalkan JSch SEBELUM
 *    password dikirim (checkHost berjalan sesudah key
 *    exchange, sebelum auth), pesan gagal menyebut kedua
 *    fingerprint + cara reset. Ini yang menutup MITM pada
 *    connect ke-2 dan seterusnya.
 *  - Server sah berganti host key (reinstall/rotasi):
 *    pengguna me-reset fingerprint identitas itu di drawer
 *    > Keamanan & Koneksi > Host Key SSH (dengan dialog
 *    konfirmasi), connect berikutnya TOFU ulang.
 *
 * Identitas = host:port config (host di-lowercase, IPv6
 * diberi kurung siku). Custom IP / Proxy / port hopping
 * tidak mengubah identitas: yang dipin adalah server SSH
 * tujuan config, bukan alamat TCP yang kebetulan di-dial.
 * Jalur SlowDNS: host/port config hanya info akun dan
 * sshd upstream ditentukan server DNSTT, jadi identitasnya
 * "slowdns|nameserver|host:port" — dua config SlowDNS
 * ber-host placeholder sama tapi nameserver beda tidak
 * saling menabrak fingerprint.
 *
 * Yang disimpan per identitas: fingerprint SHA256 (format
 * OpenSSH "SHA256:..." tanpa padding), tipe key, waktu
 * pertama terlihat, dan blob public key-nya (public key
 * bukan rahasia; menyimpan blob membuat perbandingan
 * eksak, bukan hanya fingerprint). SharedPreferences
 * MODE_PRIVATE terpisah "luwaklieuk_ssh_host_keys" —
 * tidak dienkripsi karena isinya public, tapi integritasnya
 * bergantung pada sandbox aplikasi (perangkat root /
 * malware dengan akses data aplikasi bisa mengubah pin;
 * sama seperti known_hosts di desktop).
 */
object SshHostKeyStore {

    const val PREFS_NAME = "luwaklieuk_ssh_host_keys"
    private const val KEY_PREFIX = "hk:"
    private const val VALUE_VERSION = "v1"

    /** Satu pin host key tersimpan. */
    data class Entry(
        val identity: String,
        val fingerprint: String,
        val keyType: String,
        val firstSeenMillis: Long,
        /** Blob public key SSH (wire format), untuk banding eksak. */
        val keyBlob: ByteArray
    ) {
        /** Label ramah pengguna untuk log/UI. */
        val displayTarget: String
            get() = SshHostKeyStore.displayTarget(identity)

        // ByteArray di data class: equals/hashCode manual
        // supaya tidak membandingkan referensi array.
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Entry) return false
            return identity == other.identity &&
                fingerprint == other.fingerprint &&
                keyType == other.keyType &&
                firstSeenMillis == other.firstSeenMillis &&
                keyBlob.contentEquals(other.keyBlob)
        }

        override fun hashCode(): Int {
            var result = identity.hashCode()
            result = 31 * result + fingerprint.hashCode()
            result = 31 * result + keyType.hashCode()
            result = 31 * result + firstSeenMillis.hashCode()
            result = 31 * result + keyBlob.contentHashCode()
            return result
        }
    }

    /**
     * Identitas pin untuk satu config. [slowDnsNameserver]
     * terisi hanya bila SSH benar-benar jalan di atas DNSTT.
     */
    fun identityFor(
        host: String,
        port: Int,
        slowDnsNameserver: String? = null
    ): String {
        val normalized = host.trim().lowercase(Locale.ROOT)
            .removeSurrounding("[", "]")
            .ifBlank { "(host-kosong)" }
        val hostPart = if (normalized.contains(':')) {
            "[$normalized]"
        } else {
            normalized
        }
        val base = "$hostPart:$port"
        val nameserver = slowDnsNameserver?.trim()
            ?.lowercase(Locale.ROOT)?.removeSuffix(".")
        return if (nameserver.isNullOrBlank()) {
            base
        } else {
            "slowdns|$nameserver|$base"
        }
    }

    /** "slowdns|ns|host:port" -> "host:port via SlowDNS (ns)". */
    fun displayTarget(identity: String): String {
        val parts = identity.split("|")
        return if (parts.size == 3 && parts[0] == "slowdns") {
            "${parts[2]} via SlowDNS (${parts[1]})"
        } else {
            identity
        }
    }

    /** Fingerprint format OpenSSH: SHA256:<base64 tanpa padding>. */
    fun fingerprintOf(keyBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(keyBlob)
        val encoded = Base64.encodeToString(digest, Base64.NO_WRAP)
            .trimEnd('=')
        return "SHA256:$encoded"
    }

    /**
     * Tipe key dari blob SSH: 4 byte panjang big-endian lalu
     * string tipe ("ssh-ed25519", "ssh-rsa", "ecdsa-...").
     * Blob rusak/asing -> "tidak dikenal", bukan crash.
     */
    fun keyTypeOf(keyBlob: ByteArray): String {
        if (keyBlob.size < 4) return "tidak dikenal"
        val length = ((keyBlob[0].toInt() and 0xff) shl 24) or
            ((keyBlob[1].toInt() and 0xff) shl 16) or
            ((keyBlob[2].toInt() and 0xff) shl 8) or
            (keyBlob[3].toInt() and 0xff)
        if (length <= 0 || length > keyBlob.size - 4 || length > 64) {
            return "tidak dikenal"
        }
        val type = String(
            keyBlob, 4, length, Charsets.US_ASCII
        )
        return type.ifBlank { "tidak dikenal" }
    }

    @Synchronized
    fun read(context: Context, identity: String): Entry? {
        val raw = context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .safeString(KEY_PREFIX + identity, null)
            ?: return null
        return parse(identity, raw)
    }

    /**
     * True bila ada nilai tersimpan untuk identitas ini tapi
     * tidak bisa dibaca (rusak/format asing). Keadaan ini
     * TIDAK boleh diperlakukan sebagai kontak pertama:
     * menimpa pin rusak dengan key apa pun yang datang
     * membuka MITM. Pemanggil menggagalkan connect dan
     * menyuruh reset eksplisit.
     */
    @Synchronized
    fun hasCorruptEntry(context: Context, identity: String): Boolean {
        val prefs = context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
        return prefs.contains(KEY_PREFIX + identity) &&
            read(context, identity) == null
    }

    /** Semua pin tersimpan, urut label tampil. Untuk UI reset. */
    @Synchronized
    fun loadAll(context: Context): List<Entry> {
        val prefs = context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
        val entries = mutableListOf<Entry>()
        for ((key, value) in prefs.all) {
            if (!key.startsWith(KEY_PREFIX)) continue
            val identity = key.removePrefix(KEY_PREFIX)
            val raw = value as? String
            val parsed = raw?.let { parse(identity, it) }
            // Pin rusak tetap ditampilkan (sebagai rusak)
            // supaya bisa di-reset dari UI; menyembunyikannya
            // membuat connect gagal tanpa jalan keluar.
            entries.add(
                parsed ?: Entry(
                    identity = identity,
                    fingerprint = "(pin rusak/tidak terbaca)",
                    keyType = "-",
                    firstSeenMillis = 0L,
                    keyBlob = ByteArray(0)
                )
            )
        }
        return entries.sortedBy { it.displayTarget }
    }

    /**
     * Simpan pin. commit() sinkron (bukan apply): pin harus
     * sudah persisten sebelum auth lanjut, kalau tidak
     * proses yang mati di tengah membuat TOFU tidak berarti.
     * False = gagal simpan, pemanggil menggagalkan connect.
     */
    @Synchronized
    fun save(context: Context, entry: Entry): Boolean {
        val value = listOf(
            VALUE_VERSION,
            entry.fingerprint,
            entry.keyType,
            entry.firstSeenMillis.toString(),
            Base64.encodeToString(entry.keyBlob, Base64.NO_WRAP)
        ).joinToString("|")
        return runCatching {
            context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            ).edit()
                .putString(KEY_PREFIX + entry.identity, value)
                .commit()
        }.getOrDefault(false)
    }

    /** Hapus pin satu identitas (reset sah). True bila ada yang terhapus. */
    @Synchronized
    fun reset(context: Context, identity: String): Boolean {
        val prefs = context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
        if (!prefs.contains(KEY_PREFIX + identity)) return false
        return runCatching {
            prefs.edit().remove(KEY_PREFIX + identity).commit()
        }.getOrDefault(false)
    }

    private fun parse(identity: String, raw: String): Entry? {
        val parts = raw.split("|")
        if (parts.size != 5 || parts[0] != VALUE_VERSION) return null
        val keyBlob = runCatching {
            Base64.decode(parts[4], Base64.DEFAULT)
        }.getOrNull() ?: return null
        if (keyBlob.isEmpty()) return null
        return Entry(
            identity = identity,
            fingerprint = parts[1],
            keyType = parts[2],
            firstSeenMillis = parts[3].toLongOrNull() ?: 0L,
            keyBlob = keyBlob
        )
    }

    internal fun formatFirstSeen(millis: Long): String {
        if (millis <= 0L) return "waktu tidak tercatat"
        return SimpleDateFormat("dd MMM yyyy HH:mm", Locale("in", "ID"))
            .format(Date(millis))
    }
}

/**
 * HostKeyRepository JSch untuk SATU percobaan connect.
 * Dipasang bersama StrictHostKeyChecking=yes: check() di
 * sini yang melakukan TOFU (simpan + OK pada kontak
 * pertama, OK bila sama), dan mengembalikan CHANGED bila
 * beda/gagal simpan — dengan "yes" dan tanpa UserInfo,
 * JSch lalu melempar JSchException sebelum auth.
 * [failureReason] membawa pesan jelas Bahasa Indonesia
 * untuk menggantikan pesan generik JSch di log/Failed.
 *
 * Parameter host dari JSch sengaja tidak dipakai sebagai
 * kunci: JSch mengirim "host" (port 22) atau "[host]:port",
 * sedangkan identitas pin harus stabil mengikuti config
 * (termasuk varian SlowDNS) — lihat SshHostKeyStore.
 */
class TofuHostKeyRepository(
    context: Context,
    private val identity: String,
    private val onLog: (LogLine) -> Unit
) : HostKeyRepository {

    private val appContext = context.applicationContext
    private val displayTarget =
        SshHostKeyStore.displayTarget(identity)

    /** Pesan gagal jelas bila check() menolak; dibaca engine. */
    @Volatile
    var failureReason: String? = null
        private set

    // Semua parameter override di kelas ini nullable:
    // interface Java JSch boleh mengirim null (terbukti di
    // perangkat: getHostKey dipanggil dengan type=null dan
    // parameter non-null Kotlin melempar
    // "Parameter specified as non-null is null").
    override fun check(host: String?, key: ByteArray?): Int {
        if (key == null || key.isEmpty()) {
            failureReason =
                "Host key SSH untuk $displayTarget kosong — " +
                    "connect dibatalkan sebelum password dikirim."
            return HostKeyRepository.CHANGED
        }
        // Satu kunci untuk baca-banding-simpan: dua connect
        // bersamaan ke identitas sama tidak boleh balapan
        // menimpa pin, dan reset dari UI tidak menyela di
        // tengah perbandingan.
        synchronized(SshHostKeyStore) {
            val fingerprint = SshHostKeyStore.fingerprintOf(key)
            val keyType = SshHostKeyStore.keyTypeOf(key)
            val stored = SshHostKeyStore.read(appContext, identity)
            if (stored == null &&
                SshHostKeyStore.hasCorruptEntry(appContext, identity)
            ) {
                // Pin ada tapi rusak: gagal tertutup, jangan
                // TOFU ulang diam-diam menimpa pin.
                failureReason =
                    "Pin fingerprint host key SSH untuk " +
                        "$displayTarget rusak/tidak terbaca — " +
                        "connect dibatalkan sebelum password " +
                        "dikirim. Reset fingerprint di tab " +
                        "Pengaturan > " +
                        "Keamanan & Koneksi > Host Key SSH, lalu " +
                        "CONNECT lagi (fingerprint baru akan " +
                        "disimpan apa adanya, jadi pastikan " +
                        "jaringan/server bisa dipercaya)."
                return HostKeyRepository.CHANGED
            }
            if (stored == null) {
                val entry = SshHostKeyStore.Entry(
                    identity = identity,
                    fingerprint = fingerprint,
                    keyType = keyType,
                    firstSeenMillis = System.currentTimeMillis(),
                    keyBlob = key.copyOf()
                )
                if (!SshHostKeyStore.save(appContext, entry)) {
                    failureReason =
                        "Fingerprint host key SSH untuk " +
                            "$displayTarget tidak bisa disimpan — " +
                            "connect dibatalkan sebelum password " +
                            "dikirim, karena tanpa pin tersimpan " +
                            "verifikasi berikutnya tidak berarti. " +
                            "Periksa ruang penyimpanan perangkat, " +
                            "lalu CONNECT lagi."
                    return HostKeyRepository.CHANGED
                }
                onLog(
                    LogLine(
                        "Host key SSH pertama kali untuk " +
                            "$displayTarget: $fingerprint " +
                            "($keyType) — fingerprint disimpan " +
                            "(TOFU), connect berikutnya wajib sama.",
                        LogKind.CYAN
                    )
                )
                return HostKeyRepository.OK
            }
            val sameKey = MessageDigest.isEqual(
                stored.keyBlob, key
            ) && stored.fingerprint == fingerprint
            if (sameKey) {
                onLog(
                    LogLine(
                        // Log ringkas: fingerprint penuh
                        // tidak diulang tiap connect;
                        // pertama kali + BERUBAH tetap
                        // menampilkan fingerprint penuh.
                        "Host key SSH cocok untuk $displayTarget " +
                            "— sama dengan yang tersimpan sejak " +
                            SshHostKeyStore.formatFirstSeen(
                                stored.firstSeenMillis
                            ) + ".",
                        LogKind.CYAN
                    )
                )
                return HostKeyRepository.OK
            }
            failureReason =
                "Host key SSH BERUBAH untuk $displayTarget — " +
                    "connect DIBATALKAN sebelum password dikirim " +
                    "(anti-MITM). Tersimpan: ${stored.fingerprint} " +
                    "(${stored.keyType}, sejak " +
                    SshHostKeyStore.formatFirstSeen(
                        stored.firstSeenMillis
                    ) +
                    "). Diterima sekarang: $fingerprint " +
                    "($keyType). Kalau server sah berganti/" +
                    "reinstall, reset fingerprint di tab " +
                    "Pengaturan > " +
                    "Keamanan & Koneksi > Host Key SSH, lalu " +
                    "CONNECT lagi. Kalau tidak merasa mengganti " +
                    "server, JANGAN reset — bisa jadi penyadapan " +
                    "(MITM), periksa jaringan/server dulu."
            return HostKeyRepository.CHANGED
        }
    }

    /**
     * JSch hanya memanggil add() pada jalur NOT_INCLUDED;
     * check() di atas tidak pernah mengembalikan itu (TOFU
     * ditangani di check). Tetap diimplementasikan jujur
     * untuk berjaga bila perilaku JSch berubah: simpan pin
     * dari HostKey yang diberikan, di bawah identitas ini.
     */
    override fun add(hostkey: HostKey?, ui: UserInfo?) {
        val encoded = hostkey?.key ?: return
        val keyBlob = runCatching {
            Base64.decode(encoded, Base64.DEFAULT)
        }.getOrNull() ?: return
        if (keyBlob.isEmpty()) return
        synchronized(SshHostKeyStore) {
            if (SshHostKeyStore.read(appContext, identity) == null) {
                SshHostKeyStore.save(
                    appContext,
                    SshHostKeyStore.Entry(
                        identity = identity,
                        fingerprint = SshHostKeyStore
                            .fingerprintOf(keyBlob),
                        keyType = SshHostKeyStore.keyTypeOf(keyBlob),
                        firstSeenMillis = System.currentTimeMillis(),
                        keyBlob = keyBlob
                    )
                )
            }
        }
    }

    override fun remove(host: String?, type: String?) {
        synchronized(SshHostKeyStore) {
            val stored = SshHostKeyStore.read(appContext, identity)
            if (stored != null &&
                (type.isNullOrBlank() || stored.keyType == type)
            ) {
                SshHostKeyStore.reset(appContext, identity)
            }
        }
    }

    override fun remove(host: String?, type: String?, key: ByteArray?) {
        if (key == null) return
        synchronized(SshHostKeyStore) {
            val stored = SshHostKeyStore.read(appContext, identity)
            if (stored != null &&
                MessageDigest.isEqual(stored.keyBlob, key)
            ) {
                SshHostKeyStore.reset(appContext, identity)
            }
        }
    }

    override fun getKnownHostsRepositoryID(): String =
        "Luwaklieuk TOFU ($displayTarget)"

    override fun getHostKey(): Array<HostKey> {
        val stored = SshHostKeyStore.read(appContext, identity)
            ?: return emptyArray()
        return runCatching {
            arrayOf(
                HostKey(
                    stored.identity.substringAfterLast('|'),
                    stored.keyBlob
                )
            )
        }.getOrDefault(emptyArray())
    }

    override fun getHostKey(
        host: String?,
        type: String?
    ): Array<HostKey> {
        val stored = SshHostKeyStore.read(appContext, identity)
            ?: return emptyArray()
        if (!type.isNullOrBlank() && stored.keyType != type) {
            return emptyArray()
        }
        return getHostKey()
    }
}
