package com.luwaklieuk.tunnel.core.config

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cadangkan / pulihkan SEMUA konfig (0.2.24, poin 6
 * referensi). Satu file berisi seluruh daftar server
 * (termasuk favorit, waktu tambah, hasil ping terakhir)
 * + id konfig aktif, memakai serialisasi yang sama persis
 * dengan penyimpanan daftar (ServerListStore.toJson/
 * fromJson) supaya tidak ada field yang hilang diam-diam.
 *
 * Dua bentuk:
 * - Polos: JSON penanda luwaklieuk_backup. Berisi
 *   kredensial apa adanya — UI WAJIB memperingatkan
 *   sebelum file dibuat, sama seperti ekspor .lwk polos.
 * - Terkunci kata sandi (opsional): seluruh JSON polos
 *   dienkripsi AES-256-GCM, kunci PBKDF2-HMAC-SHA256
 *   600.000 iterasi, kata sandi minimum 8, header terikat
 *   AAD — parameter sama dengan ekspor terkunci
 *   (LockedExport). Kata sandi salah = gagal jujur,
 *   tidak ada jalan pintas, kata sandi lupa tidak bisa
 *   dipulihkan.
 *
 * Batas anti file jahat: maksimum [MAX_SERVERS] konfig;
 * batas ukuran file ditegakkan pemanggil sebelum parse.
 */
object ConfigBackup {

    const val MAX_SERVERS = 500
    const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

    private const val MARKER = "luwaklieuk_backup"
    private const val LOCKED_MARKER = "luwaklieuk_backup_locked"
    private const val VERSION = 1
    private const val ITERATIONS = 600_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val MIN_PASSWORD = 8

    data class BackupData(
        val servers: List<StoredServer>,
        val activeId: String?,
        val createdAtMillis: Long,
        /**
         * Deskripsi entri cadangan yang dilewati saat baca:
         * konfig mode terhapus (UDP Custom/Psiphon), mode
         * tak dikenal, field mode terhapus yang diabaikan.
         * UI WAJIB menampilkannya sesudah pemulihan supaya
         * penolakan itu jelas, bukan hilang diam-diam.
         * Kosong = semua entri terbaca utuh.
         */
        val skippedUnsupported: List<String> = emptyList()
    )

    sealed interface ParseResult {
        data class Plain(val data: BackupData) : ParseResult
        data object Locked : ParseResult
        data class Invalid(val reason: String) : ParseResult
    }

    /** True bila bytes adalah file cadangan (polos/terkunci). */
    fun isBackup(bytes: ByteArray): Boolean = runCatching {
        val root = JSONObject(bytes.decodeToString())
        root.optInt(MARKER, 0) == VERSION ||
            root.optInt(LOCKED_MARKER, 0) == VERSION
    }.getOrDefault(false)

    /**
     * Buat isi file cadangan. [password] null/kosong =
     * polos; terisi = terkunci (minimum 8 karakter sesudah
     * trim, sama dengan ekspor terkunci).
     */
    fun create(
        servers: List<StoredServer>,
        activeId: String?,
        password: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        require(servers.isNotEmpty()) {
            "Belum ada konfig untuk dicadangkan."
        }
        require(servers.size <= MAX_SERVERS) {
            "Daftar konfig melebihi batas cadangan " +
                "$MAX_SERVERS konfig."
        }
        val plain = JSONObject()
            .put(MARKER, VERSION)
            .put("created_at", nowMillis)
            .put("active_id", activeId ?: JSONObject.NULL)
            .put(
                "servers",
                JSONArray(ServerListStore.toJson(servers))
            )
            .toString(2)
        val trimmed = password?.trim().orEmpty()
        if (trimmed.isEmpty()) return plain
        require(trimmed.length >= MIN_PASSWORD) {
            "Kata sandi cadangan minimal $MIN_PASSWORD karakter."
        }
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(trimmed, salt, ITERATIONS),
            GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(aad(ITERATIONS, saltB64, ivB64))
        val cipherText = cipher.doFinal(
            plain.toByteArray(Charsets.UTF_8)
        )
        return JSONObject()
            .put(LOCKED_MARKER, VERSION)
            .put("kdf", "PBKDF2WithHmacSHA256")
            .put("iterations", ITERATIONS)
            .put("salt", saltB64)
            .put("iv", ivB64)
            .put(
                "private",
                Base64.encodeToString(cipherText, Base64.NO_WRAP)
            )
            .toString(2)
    }

    /** Baca file cadangan tanpa kata sandi. */
    fun parse(bytes: ByteArray): ParseResult {
        val root = runCatching {
            JSONObject(bytes.decodeToString())
        }.getOrNull() ?: return ParseResult.Invalid(
            "File bukan cadangan Luwaklieuk yang terbaca."
        )
        return when {
            root.optInt(LOCKED_MARKER, 0) == VERSION ->
                ParseResult.Locked
            root.optInt(MARKER, 0) == VERSION ->
                parsePlain(root)
            else -> ParseResult.Invalid(
                "File bukan cadangan Luwaklieuk — pilih file " +
                    "hasil Cadangkan Semua."
            )
        }
    }

    /**
     * Buka cadangan terkunci. Null = kata sandi salah /
     * file rusak. Spasi ujung kata sandi ditoleransi sama
     * seperti ekspor terkunci (keyboard HP).
     */
    fun unlock(bytes: ByteArray, password: String): BackupData? {
        unlockExact(bytes, password)?.let { return it }
        val trimmed = password.trim()
        return if (trimmed != password) {
            unlockExact(bytes, trimmed)
        } else {
            null
        }
    }

    private fun unlockExact(
        bytes: ByteArray,
        password: String
    ): BackupData? = runCatching {
        val root = JSONObject(bytes.decodeToString())
        require(root.optInt(LOCKED_MARKER, 0) == VERSION)
        require(root.optString("kdf") == "PBKDF2WithHmacSHA256")
        val iterations = root.optInt("iterations", 0)
        require(iterations in ITERATIONS..MAX_ITERATIONS)
        val saltB64 = root.getString("salt")
        val ivB64 = root.getString("iv")
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        require(salt.size in 16..64)
        require(iv.size == 12)
        val cipherText = Base64.decode(
            root.getString("private"), Base64.NO_WRAP
        )
        require(cipherText.isNotEmpty())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password, salt, iterations),
            GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(aad(iterations, saltB64, ivB64))
        val plain = cipher.doFinal(cipherText).decodeToString()
        val inner = JSONObject(plain)
        require(inner.optInt(MARKER, 0) == VERSION)
        (parsePlain(inner) as? ParseResult.Plain)?.data
            ?: error("isi cadangan tidak valid")
    }.getOrNull()

    private fun parsePlain(root: JSONObject): ParseResult {
        val array = root.optJSONArray("servers")
            ?: return ParseResult.Invalid(
                "Cadangan tidak berisi daftar konfig."
            )
        if (array.length() == 0) {
            return ParseResult.Invalid(
                "Cadangan kosong — tidak ada konfig di dalamnya."
            )
        }
        if (array.length() > MAX_SERVERS) {
            return ParseResult.Invalid(
                "Cadangan berisi lebih dari $MAX_SERVERS " +
                    "konfig — ditolak."
            )
        }
        val servers = ServerListStore.fromJson(array.toString())
        val skipped = ServerListStore.skippedOnLastFromJson
        if (servers.isEmpty()) {
            return ParseResult.Invalid(
                if (skipped.isNotEmpty()) {
                    "Cadangan ditolak: " +
                        skipped.joinToString("; ") +
                        ". Tidak ada konfig mode yang masih " +
                        "didukung di cadangan itu, dan konfig " +
                        "mode terhapus tidak diubah jadi " +
                        "mode lain."
                } else {
                    "Tidak ada konfig terbaca di cadangan itu."
                }
            )
        }
        val activeId = root.optString("active_id")
            .takeIf { id -> servers.any { it.id == id } }
        return ParseResult.Plain(
            BackupData(
                servers = servers,
                activeId = activeId,
                createdAtMillis = root.optLong("created_at", 0L),
                skippedUnsupported = skipped
            )
        )
    }

    data class MergeResult(
        val servers: List<StoredServer>,
        val activeId: String?,
        val added: Int,
        val skippedDuplicates: Int
    )

    /**
     * Gabung cadangan ke daftar sekarang: entri yang kunci
     * dedup-nya sama dengan yang sudah ada (atau sama
     * dengan entri cadangan lain yang baru masuk) dilewati,
     * sisanya ditambahkan dengan id baru bila id-nya
     * bertabrakan. Konfig aktif sekarang dipertahankan;
     * bila belum ada yang aktif, aktif cadangan dipakai
     * (dipetakan ke id hasil gabung).
     */
    fun merge(
        current: List<StoredServer>,
        currentActiveId: String?,
        backup: BackupData
    ): MergeResult {
        val seenKeys = HashSet<String>()
        for (server in current) {
            ServerListStore.dedupKey(server.config)
                ?.let { seenKeys.add(it) }
        }
        val usedIds = current.map { it.id }.toHashSet()
        val result = current.toMutableList()
        val idMap = HashMap<String, String>()
        var added = 0
        var skipped = 0
        for (entry in backup.servers) {
            val key = ServerListStore.dedupKey(entry.config)
            if (key != null && key in seenKeys) {
                skipped++
                continue
            }
            val newId = if (entry.id in usedIds) {
                ServerListStore.newId()
            } else {
                entry.id
            }
            usedIds.add(newId)
            idMap[entry.id] = newId
            result.add(entry.copy(id = newId))
            if (key != null) seenKeys.add(key)
            added++
        }
        val sorted = ServerListStore.sortServers(result)
        val activeId = when {
            currentActiveId != null &&
                sorted.any { it.id == currentActiveId } ->
                currentActiveId
            backup.activeId != null ->
                idMap[backup.activeId]
                    ?: sorted.firstOrNull()?.id
            else -> sorted.firstOrNull()?.id
        }
        return MergeResult(sorted, activeId, added, skipped)
    }

    /**
     * Timpa daftar sekarang dengan isi cadangan apa adanya.
     * Id dipertahankan (daftar lama hilang seluruhnya,
     * jadi tidak ada tabrakan); aktif dari cadangan,
     * fallback entri pertama sesudah urutan tampilan.
     */
    fun replace(backup: BackupData): MergeResult {
        val sorted = ServerListStore.sortServers(backup.servers)
        val activeId = backup.activeId
            ?.takeIf { id -> sorted.any { it.id == id } }
            ?: sorted.firstOrNull()?.id
        return MergeResult(
            servers = sorted,
            activeId = activeId,
            added = sorted.size,
            skippedDuplicates = 0
        )
    }

    private fun aad(
        iterations: Int,
        saltB64: String,
        ivB64: String
    ): ByteArray =
        ("luwaklieuk-backup-v1\u0000$VERSION\u0000" +
            "PBKDF2WithHmacSHA256\u0000$iterations\u0000" +
            "$saltB64\u0000$ivB64")
            .toByteArray(Charsets.UTF_8)

    private fun deriveKey(
        password: String,
        salt: ByteArray,
        iterations: Int
    ): SecretKeySpec = SecretKeySpec(
        pbkdf2HmacSha256(
            password.toByteArray(Charsets.UTF_8),
            salt, iterations, 32
        ),
        "AES"
    )

    // PBKDF2-HMAC-SHA256 manual, sama seperti LockedExport:
    // deterministik UTF-8 dan jalan di Android 7 (API 24).
    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLength: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hashLength = mac.macLength
        val blocks = (keyLength + hashLength - 1) / hashLength
        val derived = ByteArray(blocks * hashLength)
        for (block in 1..blocks) {
            mac.update(salt)
            mac.update(
                byteArrayOf(
                    (block ushr 24).toByte(),
                    (block ushr 16).toByte(),
                    (block ushr 8).toByte(),
                    block.toByte()
                )
            )
            var u = mac.doFinal()
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) {
                    t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
                }
            }
            System.arraycopy(
                t, 0, derived, (block - 1) * hashLength, hashLength
            )
        }
        return derived.copyOf(keyLength)
    }
}
