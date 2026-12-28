package com.luwaklieuk.tunnel.core.config

/**
 * Config OpenVPN: fondasi 0.1.15 + engine native 0.1.20.
 *
 * Keputusan riset lisensi: OpenVPN3 kini dual-license
 * AGPLv3 ATAU MPL-2.0 (sejak Sep 2024). Jalur bersih untuk
 * Luwaklieuk closed-source adalah memilih MPL-2.0: engine
 * dibangun dari source OpenVPN3 terpin (release/3.11.8)
 * + JNI sendiri (core/openvpn/, cpp-openvpn/). Kode
 * ics-openvpn (GPL) TIDAK dipakai dan TIDAK disalin.
 *
 * File ini: parse ringan profil (importer/editor/ringkasan/
 * preflight engine) + sanitasi. Validasi profil
 * sesungguhnya dilakukan OpenVPN3 (eval_config) di engine.
 *
 * Sanitasi: direktif yang bisa menjalankan perintah /
 * membuka kanal kontrol di client OpenVPN klasik
 * (script-security, up, down, route-up, ipchange, plugin,
 * management, tls-verify, auth-user-pass-verify,
 * client-connect, client-disconnect) tidak boleh sampai
 * ke engine. Importer `.ovpn` membuang baris itu dan
 * mencatatnya; engine native WAJIB menjalankan [sanitize]
 * sebelum teks diserahkan ke OpenVPN3 (dan melakukannya).
 */
object OpenVpn {

    /** Catatan impor/editor: engine native + batas jujurnya. */
    const val ENGINE_NOTE: String =
        "Engine OpenVPN native (OpenVPN3 3.11.8, lisensi " +
            "MPL-2.0, JNI sendiri) sudah terpasang sejak " +
            "0.1.20 — CONNECT memakai profil .ovpn ini apa " +
            "adanya. Belum terverifikasi di perangkat/server " +
            "asli; profil comp-lzo, cipher BF-CBC, dev tap, " +
            "atau cert/key file eksternal akan ditolak jujur."

    /**
     * Pesan gagal generik bila engine native tidak bisa
     * jalan sama sekali (mis. libopenvpn3.so gagal dimuat
     * ditambah alasannya oleh engine).
     */
    const val ENGINE_FAIL_REASON: String =
        "OpenVPN engine native tidak bisa dimulai"

    /** Port default OpenVPN bila baris remote tanpa port. */
    const val DEFAULT_PORT: Int = 1194

    /** Direktif berbahaya: menjalankan script/plugin/kanal kontrol. */
    private val DANGEROUS_DIRECTIVES = setOf(
        "script-security", "up", "down", "route-up",
        "route-pre-down", "ipchange", "plugin", "management",
        "tls-verify", "auth-user-pass-verify",
        "client-connect", "client-disconnect", "learn-address"
    )

    /** Direktif yang bisa menunjuk file eksternal (tidak ikut .ovpn). */
    private val FILE_REF_DIRECTIVES = setOf(
        "cert", "key", "pkcs12", "tls-auth", "tls-crypt",
        "tls-crypt-v2", "extra-certs", "crl-verify"
    )

    /**
     * Hasil parse ringan teks .ovpn — hanya yang dibutuhkan
     * importer/editor/ringkasan/log. Bukan parser OpenVPN
     * penuh; validasi config sesungguhnya urusan OpenVPN3
     * di batch engine.
     */
    data class Parsed(
        /** Host remote pertama; kosong bila tidak ada remote. */
        val remoteHost: String = "",
        /** Port remote pertama (default 1194 bila tak ditulis). */
        val remotePort: Int = DEFAULT_PORT,
        /** True bila port remote tertulis tapi bukan 1-65535. */
        val remotePortInvalid: Boolean = false,
        /** Jumlah baris remote (yang dipakai ringkasan: pertama). */
        val remoteCount: Int = 0,
        /** "udp"/"tcp" eksplisit; null = tidak ditulis. */
        val proto: String? = null,
        /** Nilai proto tertulis yang tidak dikenal, bila ada. */
        val invalidProto: String = "",
        /** dev/dev-type tap (L2) — Android VpnService hanya TUN. */
        val isTap: Boolean = false,
        /** Blok <ca>...</ca> inline tidak kosong. */
        val hasInlineCa: Boolean = false,
        /** Direktif `ca <file>` eksternal (file tidak ikut). */
        val hasExternalCa: Boolean = false,
        /** Direktif auth-user-pass ada (butuh username/password). */
        val hasAuthUserPass: Boolean = false,
        /** auth-user-pass menunjuk file kredensial eksternal. */
        val authUserPassFile: Boolean = false,
        /** verify-x509-name/tls-remote aktif di profil. */
        val hasVerifyX509Name: Boolean = false,
        /** Direktif berbahaya yang ditemukan (nama saja). */
        val dangerousDirectives: List<String> = emptyList(),
        /** Direktif file eksternal lain (cert/key/dll). */
        val externalFileRefs: List<String> = emptyList(),
        /**
         * Kompresi LZO diminta profil (comp-lzo / compress
         * lzo). Engine tidak membangun LZO (lzo2 GPL-2.0,
         * konflik jalur MPL-2.0) — preflight menolak jujur.
         * Kompresi LZ4 (compress lz4) didukung.
         */
        val usesCompLzo: Boolean = false,
        /**
         * Cipher profil yang tidak ada di mbedTLS (BF-CBC,
         * CAST5-*, RC2-*): engine menolak jujur sebelum
         * connect, bukan gagal misterius di handshake.
         */
        val unsupportedCiphers: List<String> = emptyList()
    ) {
        /** Proto efektif: tertulis, atau default OpenVPN udp. */
        val effectiveProto: String
            get() = proto ?: "udp"

        val hasRemote: Boolean
            get() = remoteHost.isNotBlank()
    }

    /**
     * Ringkasan satu baris hasil parse untuk editor +
     * catatan impor: remote, proto (bawaan disebut apa
     * adanya bila tidak ditulis di file), CA inline,
     * auth-user-pass. SELALU menyebut keempatnya
     * (0.2.40 point 8) — dulu ringkasan editor dirangkai
     * `+ if (proto == null) ... else ... + CA/auth`,
     * dan cabang else menelan info CA/auth persis saat
     * proto bawaan. Dirangkai dari daftar supaya tidak
     * ada cabang yang bisa menelan potongan lain.
     */
    fun parseSummary(parsed: Parsed): String {
        val remoteText = if (parsed.hasRemote) {
            "Remote: ${parsed.remoteHost}:" +
                "${parsed.remotePort}" +
                if (parsed.remoteCount > 1) {
                    " (+${parsed.remoteCount - 1} " +
                        "remote lain)"
                } else {
                    ""
                }
        } else {
            "Remote: tidak terbaca (butuh baris " +
                "remote host port)"
        }
        val protoText = if (parsed.proto == null) {
            "Proto: " +
                parsed.effectiveProto.uppercase() +
                " (bawaan, tidak ditulis di file)"
        } else {
            "Proto: " + parsed.proto.uppercase()
        }
        val caText = if (parsed.hasInlineCa) {
            "CA inline: terbaca"
        } else {
            "CA inline: TIDAK ADA"
        }
        val authText = if (parsed.hasAuthUserPass) {
            "auth-user-pass: terbaca"
        } else {
            "auth-user-pass: tidak ada"
        }
        return listOf(remoteText, protoText, caText, authText)
            .joinToString(" • ")
    }

    /** Hasil sanitasi: teks bersih + apa yang dibuang/diubah. */
    data class Sanitized(
        val text: String,
        val removedDirectives: List<String>,
        val authFileRemoved: Boolean
    )

    private fun normalizeProto(raw: String): String? {
        val value = raw.trim().lowercase()
        return when {
            value == "udp" || value.startsWith("udp4") ||
                value.startsWith("udp6") -> "udp"
            value == "tcp" || value.startsWith("tcp4") ||
                value.startsWith("tcp6") ||
                value.startsWith("tcp-client") ||
                value.startsWith("tcp-server") -> "tcp"
            else -> null
        }
    }

    /** Token direktif satu baris; kosong untuk komentar/kosong. */
    private fun directiveTokens(line: String): List<String> {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#") ||
            trimmed.startsWith(";")
        ) {
            return emptyList()
        }
        return trimmed.split(Regex("\\s+"))
            .map { it.trim('"', '\'') }
            .filter { it.isNotEmpty() }
    }

    private fun directiveName(tokens: List<String>): String =
        tokens.firstOrNull()?.lowercase()?.removePrefix("--") ?: ""

    /**
     * Parse ringan. Isi blok inline (<ca>, <cert>, <key>,
     * <tls-auth>, ...) dilewati — baris Base64 sertifikat
     * tidak boleh terbaca sebagai direktif.
     */
    fun parse(text: String): Parsed {
        var remoteHost = ""
        var remotePort = DEFAULT_PORT
        var remotePortInvalid = false
        var remoteCount = 0
        var proto: String? = null
        var invalidProto = ""
        var isTap = false
        var hasInlineCa = false
        var hasExternalCa = false
        var hasAuthUserPass = false
        var authUserPassFile = false
        var hasVerifyX509Name = false
        val dangerous = mutableListOf<String>()
        val externalRefs = mutableListOf<String>()
        var usesCompLzo = false
        val unsupportedCiphers = mutableListOf<String>()
        var inlineBlock: String? = null
        var inlineHasContent = false

        for (rawLine in text.removePrefix("\uFEFF").lineSequence()) {
            val trimmed = rawLine.trim()
            val openTag = Regex("""^<([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())?.groupValues?.get(1)
            val closeTag = Regex("""^</([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())?.groupValues?.get(1)
            if (inlineBlock != null) {
                if (closeTag == inlineBlock) {
                    if (inlineBlock == "ca" && inlineHasContent) {
                        hasInlineCa = true
                    }
                    inlineBlock = null
                    inlineHasContent = false
                } else if (trimmed.isNotEmpty()) {
                    inlineHasContent = true
                }
                continue
            }
            if (openTag != null) {
                inlineBlock = openTag
                inlineHasContent = false
                continue
            }
            val tokens = directiveTokens(rawLine)
            if (tokens.isEmpty()) continue
            val name = directiveName(tokens)
            val arg = tokens.getOrNull(1) ?: ""
            when {
                name in DANGEROUS_DIRECTIVES -> {
                    if (name !in dangerous) dangerous.add(name)
                }
                name == "remote" && arg.isNotBlank() -> {
                    remoteCount++
                    if (remoteCount == 1) {
                        remoteHost = arg
                        val portToken = tokens.getOrNull(2) ?: ""
                        val protoToken = tokens.getOrNull(3) ?: ""
                        when {
                            portToken.isEmpty() -> Unit
                            normalizeProto(portToken) != null -> {
                                // remote host udp (tanpa port)
                                proto = normalizeProto(portToken)
                            }
                            else -> {
                                val port = portToken.toIntOrNull()
                                if (port == null || port !in 1..65535) {
                                    remotePortInvalid = true
                                } else {
                                    remotePort = port
                                }
                            }
                        }
                        if (protoToken.isNotEmpty()) {
                            val normalized = normalizeProto(protoToken)
                            if (normalized != null) {
                                proto = normalized
                            } else if (invalidProto.isEmpty()) {
                                invalidProto = protoToken
                            }
                        }
                    }
                }
                name == "proto" && arg.isNotBlank() -> {
                    val normalized = normalizeProto(arg)
                    if (normalized != null) {
                        // Proto di baris remote pertama menang;
                        // proto global hanya mengisi bila kosong.
                        if (proto == null) proto = normalized
                    } else if (invalidProto.isEmpty()) {
                        invalidProto = arg
                    }
                }
                name == "dev" || name == "dev-type" -> {
                    if (arg.lowercase().startsWith("tap")) isTap = true
                }
                name == "ca" -> hasExternalCa = true
                name == "auth-user-pass" -> {
                    hasAuthUserPass = true
                    if (arg.isNotBlank()) authUserPassFile = true
                }
                name == "verify-x509-name" ||
                    name == "tls-remote" -> {
                    if (arg.isNotBlank()) hasVerifyX509Name = true
                }
                name in FILE_REF_DIRECTIVES && arg.isNotBlank() -> {
                    if (name !in externalRefs) externalRefs.add(name)
                }
                name == "comp-lzo" -> {
                    // comp-lzo [yes|no|adaptive]: hanya "no"
                    // yang berarti LZO dimatikan.
                    if (arg.lowercase() != "no") usesCompLzo = true
                }
                name == "compress" -> {
                    if (arg.lowercase() == "lzo") usesCompLzo = true
                }
                name == "cipher" || name == "data-ciphers" ||
                    name == "data-ciphers-fallback" -> {
                    // Daftar cipher bisa dipisah ':' (data-ciphers).
                    for (cipher in arg.split(':')) {
                        val normalized = cipher.trim().uppercase()
                        if ((normalized.startsWith("BF-") ||
                                normalized.startsWith("CAST5-") ||
                                normalized.startsWith("RC2-")) &&
                            normalized !in unsupportedCiphers
                        ) {
                            unsupportedCiphers.add(normalized)
                        }
                    }
                }
            }
        }
        return Parsed(
            remoteHost = remoteHost,
            remotePort = remotePort,
            remotePortInvalid = remotePortInvalid,
            remoteCount = remoteCount,
            proto = proto,
            invalidProto = invalidProto,
            isTap = isTap,
            hasInlineCa = hasInlineCa,
            hasExternalCa = hasExternalCa,
            hasAuthUserPass = hasAuthUserPass,
            authUserPassFile = authUserPassFile,
            hasVerifyX509Name = hasVerifyX509Name,
            dangerousDirectives = dangerous,
            externalFileRefs = externalRefs,
            usesCompLzo = usesCompLzo,
            unsupportedCiphers = unsupportedCiphers
        )
    }

    /**
     * Teks ini terlihat seperti profil .ovpn? Syarat: ada
     * baris remote DAN penanda profil client (client/dev/
     * dev-type/proto/ca/<ca>). Payload/teks bebas yang
     * kebetulan mengandung kata remote tidak ikut teralihkan.
     */
    fun looksLikeOvpn(text: String): Boolean {
        if (text.trimStart().startsWith("{")) return false
        val parsed = parse(text)
        if (!parsed.hasRemote) return false
        if (parsed.hasInlineCa || parsed.hasExternalCa ||
            parsed.proto != null
        ) {
            return true
        }
        var inlineBlock: String? = null
        for (rawLine in text.lineSequence()) {
            val trimmed = rawLine.trim().lowercase()
            if (inlineBlock != null) {
                if (trimmed == "</$inlineBlock>") inlineBlock = null
                continue
            }
            val openTag = Regex("""^<([a-z0-9-]+)>$""")
                .matchEntire(trimmed)?.groupValues?.get(1)
            if (openTag != null) {
                inlineBlock = openTag
                continue
            }
            val name = directiveName(directiveTokens(rawLine))
            if (name == "client" || name == "dev" ||
                name == "dev-type" || name == "tls-client" ||
                name == "auth-user-pass" || name == "cert" ||
                name == "key" || name == "tls-auth" ||
                name == "resolv-retry" || name == "nobind" ||
                name == "persist-key" || name == "persist-tun"
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Buang baris direktif berbahaya dan ubah
     * `auth-user-pass <file>` menjadi `auth-user-pass`
     * polos (file kredensial eksternal tidak ikut; username/
     * password diisi di editor). Isi blok inline tidak
     * disentuh. Yang dibuang dicatat untuk catatan impor/log.
     */
    fun sanitize(text: String): Sanitized {
        val removed = mutableListOf<String>()
        var authFileRemoved = false
        var inlineBlock: String? = null
        val kept = mutableListOf<String>()
        for (rawLine in text.removePrefix("\uFEFF").lineSequence()) {
            val trimmed = rawLine.trim()
            val openTag = Regex("""^<([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())?.groupValues?.get(1)
            val closeTag = Regex("""^</([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())?.groupValues?.get(1)
            if (inlineBlock != null) {
                kept.add(rawLine)
                if (closeTag == inlineBlock) inlineBlock = null
                continue
            }
            if (openTag != null) {
                inlineBlock = openTag
                kept.add(rawLine)
                continue
            }
            val tokens = directiveTokens(rawLine)
            val name = directiveName(tokens)
            when {
                name in DANGEROUS_DIRECTIVES -> {
                    if (name !in removed) removed.add(name)
                }
                name == "auth-user-pass" && tokens.size > 1 -> {
                    authFileRemoved = true
                    kept.add("auth-user-pass")
                }
                else -> kept.add(rawLine)
            }
        }
        return Sanitized(
            text = kept.joinToString("\n").trim() + "\n",
            removedDirectives = removed,
            authFileRemoved = authFileRemoved
        )
    }

    /** Hasil persiapan runtime profil untuk core. */
    data class Prepared(
        val text: String,
        val removedDirectives: List<String>,
        val authFileRemoved: Boolean,
        val addedAuthUserPass: Boolean,
        /** verb profil >1 diturunkan runtime ke 1. */
        val cappedVerbosity: Boolean = false,
        /** Cipher CBC profil dinegosiasikan ulang AEAD. */
        val cipherUpgradedFromCbc: Boolean = false
    )

    /**
     * Siapkan teks profil RUNTIME untuk core (profil
     * tersimpan user tidak diubah):
     * 1. Sanitasi direktif berbahaya (sanitize).
     * 2. Bila editor punya username+password tapi profil
     *    tidak punya auth-user-pass aktif (mis. terkomentar
     *    #auth-user-pass), tambahkan auth-user-pass supaya
     *    core tidak menganggap autologin dan mengabaikan
     *    kredensial editor (bukti HP 2026-12-28:
     *    Creds UsernameEmpty/PasswordEmpty).
     * verify-x509-name TIDAK ditambahkan/ditebak dari
     * remote: CN sertifikat server OpenVPN sering beda
     * dari host remote (wildcard/acak), dan error mbedTLS
     * "without an expected hostname" (HP 2026-12-28)
     * bukan soal direktif ini — OpenVPN3 tidak pernah
     * meneruskan hostname ke mbedTLS, diperbaiki di
     * build native (CMakeLists cpp-openvpn). Cek nama
     * dari profil sendiri (verify-x509-name/tls-remote/
     * remote-cert-tls) diteruskan apa adanya ke core.
     */
    fun prepareForEngine(
        text: String,
        hasEditorCredentials: Boolean
    ): Prepared {
        val sanitized = sanitize(text)
        val parsed = parse(sanitized.text)
        val additions = mutableListOf<String>()
        var addedAuth = false
        if (hasEditorCredentials && !parsed.hasAuthUserPass) {
            additions.add("auth-user-pass")
            addedAuth = true
        }
        // Bukti HP 2026-12-28 (dua server publik SoftEther):
        // cipher AES-128-CBC + auth SHA1 dari profil
        // ternegosiasi, TUN naik, tapi download 0,
        // KEEPALIVE_TIMEOUT ~10 detik (UDP) dan
        // DECRYPT_ERROR seketika (TCP). data-ciphers di
        // profil diabaikan core build ini (log core:
        // unsupported option), jadi satu-satunya tuas
        // negosiasi yang sampai ke core adalah direktif
        // cipher. Profil CBC-only dinegosiasikan ulang ke
        // AEAD CHACHA20-POLY1305 saat runtime (profil
        // tersimpan tidak diubah, di-log engine). Server
        // yang benar-benar hanya CBC akan gagal jujur di
        // negosiasi, bukan CONNECTED tanpa trafik.
        // Profil yang sudah AEAD tidak disentuh.
        val ciphers = profileCiphers(sanitized.text)
        val upgradeCbc = ciphers.isNotEmpty() &&
            ciphers.all { it.endsWith("-CBC") }
        // verb 3 di profil contoh SoftEther membuat core
        // men-dump sertifikat VERIFY OK depth 0-3 tiap
        // reconnect (log penuh, keluhan conk 2026-12-28).
        // Runtime dibatasi verb 1; sebab gagal/CONNECTED
        // tetap di-log core + engine.
        var cappedVerb = false
        val kept = mutableListOf<String>()
        var inlineBlock: String? = null
        for (rawLine in sanitized.text.lineSequence()) {
            val trimmed = rawLine.trim()
            val openTag = Regex("""^<([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())
                ?.groupValues?.get(1)
            val closeTag = Regex("""^</([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())
                ?.groupValues?.get(1)
            if (inlineBlock != null) {
                kept.add(rawLine)
                if (closeTag == inlineBlock) inlineBlock = null
                continue
            }
            if (openTag != null) {
                inlineBlock = openTag
                kept.add(rawLine)
                continue
            }
            val tokens = directiveTokens(rawLine)
            val name = directiveName(tokens)
            when {
                upgradeCbc && (name == "cipher" ||
                    name == "data-ciphers" ||
                    name == "data-ciphers-fallback" ||
                    name == "keysize") -> Unit
                name == "verb" &&
                    (tokens.getOrNull(1)?.toIntOrNull() ?: 0) > 1 -> {
                    cappedVerb = true
                }
                else -> kept.add(rawLine)
            }
        }
        if (upgradeCbc) additions.add("cipher CHACHA20-POLY1305")
        if (cappedVerb) additions.add("verb 1")
        val baseText = kept.joinToString("\n").trim() + "\n"
        val preparedText = if (additions.isEmpty()) {
            baseText
        } else {
            baseText.trimEnd() + "\n" +
                additions.joinToString("\n") + "\n"
        }
        return Prepared(
            text = preparedText,
            removedDirectives = sanitized.removedDirectives,
            authFileRemoved = sanitized.authFileRemoved,
            addedAuthUserPass = addedAuth,
            cappedVerbosity = cappedVerb,
            cipherUpgradedFromCbc = upgradeCbc
        )
    }

    /** Semua cipher tertulis di profil (cipher/data-ciphers). */
    private fun profileCiphers(text: String): List<String> {
        val result = mutableListOf<String>()
        var inlineBlock: String? = null
        for (rawLine in text.lineSequence()) {
            val trimmed = rawLine.trim()
            val openTag = Regex("""^<([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())
                ?.groupValues?.get(1)
            val closeTag = Regex("""^</([a-z0-9-]+)>$""")
                .matchEntire(trimmed.lowercase())
                ?.groupValues?.get(1)
            if (inlineBlock != null) {
                if (closeTag == inlineBlock) inlineBlock = null
                continue
            }
            if (openTag != null) {
                inlineBlock = openTag
                continue
            }
            val tokens = directiveTokens(rawLine)
            val name = directiveName(tokens)
            if (name == "cipher" || name == "data-ciphers" ||
                name == "data-ciphers-fallback"
            ) {
                val arg = tokens.getOrNull(1) ?: continue
                for (cipher in arg.split(':')) {
                    val normalized = cipher.trim().uppercase()
                    if (normalized.isNotEmpty() &&
                        normalized != "NONE"
                    ) {
                        result.add(normalized)
                    }
                }
            }
        }
        return result
    }
}
