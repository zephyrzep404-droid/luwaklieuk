import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import org.gradle.api.GradleException

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Logo/launcher PNG disimpan sebagai teks Base64 di
// src/main/logo-b64/**.png.b64 (pola debug.keystore.b64):
// snapshot push GitHub hanya membawa UTF-8, jadi PNG biner
// di res/ tidak pernah sampai GitHub dan AAPT2 gagal
// (run #51: drawable/luwak_logo not found). Task
// decodeLogoResources di bawah men-decode-nya ke
// build/generated/logoRes yang didaftarkan sebagai res
// source dir. JANGAN taruh PNG biner lagi di res/.
val logoB64Dir = layout.projectDirectory.dir("src/main/logo-b64").asFile
val generatedLogoResDir =
    File(layout.buildDirectory.get().asFile, "generated/logoRes")
// Suara notifikasi MP3 0.2.21 sama pola base64.
val soundB64Dir = layout.projectDirectory.dir("src/main/sound-b64").asFile

android {
    namespace = "com.luwaklieuk.tunnel"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.luwaklieuk.tunnel"
        minSdk = 24
        targetSdk = 34
        // 0.1.46 diet aman: teks aplikasi Indonesia hardcoded;
        // resource library cukup en+in, locale lain dibuang.
        resConfigs("en", "in")
        // 0.2.0 (versionCode 200): lompatan versi atas
        // minta conk, install-over aman dari 0.1.114.
        // (coba build lagi: CI merah layanan cache)
        versionCode = 247
        versionName = "0.2.47" // Batch 3 tampilan point 13-22,43 (coba build lagi, run 264/265 merah layanan cache)

        // Hanya ABI ARM yang dipaketkan ke APK. Alasannya:
        // libv2ray.aar membawa .so Go untuk 4 ABI (~140MB total);
        // x86/x86_64 hanya dipakai emulator. Helio P dan Snapdragon
        // (syarat user) semuanya ARM — armeabi-v7a + arm64-v8a
        // sudah mencakup semua HP Android. Ini memangkas APK
        // dari ~155MB menjadi ~90MB. Kalau nanti perlu emulator
        // x86, hapus filter ini (dan terima APK yang jauh lebih
        // besar).
        // 0.1.109: ndk abiFilters DIHAPUS karena bentrok
        // dengan splits.abi di bawah (AGP menolak keduanya
        // bersamaan, run #144 merah). Pembatasan ARM saja
        // sekarang lewat splits include + packaging
        // jniLibs excludes x86/x86_64 di bawah, supaya
        // universal tetap ARM saja.
    }

    // Fixed debug keystore (Base64 text in app/debug.keystore.b64,
    // standard debug credentials android/android): every debug APK
    // is signed with the SAME key, so a new debug APK installs
    // over the previous one instead of failing with a signature
    // mismatch. GitHub Actions signs each run with a fresh
    // throwaway keystore otherwise. DEBUG ONLY — never use this
    // approach for release signing.
    val debugKeystoreFile = project.layout.buildDirectory.file("debug.keystore").get().asFile
    if (!debugKeystoreFile.exists()) {
        debugKeystoreFile.parentFile.mkdirs()
        val b64 = file("debug.keystore.b64").readText().trim()
        debugKeystoreFile.writeBytes(Base64.getDecoder().decode(b64))
    }

    // Signing rilis rahasia (0.1.83): keystore TIDAK pernah
    // di-commit. CI membaca secret LUWAK_KEYSTORE_B64
    // (file .jks dalam Base64) + LUWAK_KEYSTORE_PASSWORD +
    // LUWAK_KEY_ALIAS + LUWAK_KEY_PASSWORD.
    // 0.2.42 fail-fast (batch 4 point 2): build yang
    // memaketkan/menandatangani release tanpa keempat
    // secret lengkap GAGAL KERAS di awal, supaya tidak
    // pernah lagi menghasilkan APK release unsigned
    // senyap yang bisa terdistribusi. Build debug dan
    // task non-paket (test/lint release) tidak terpengaruh.
    // Panduan: docs/SIGNING_RILIS.md.
    val releaseSigningEnv = linkedMapOf(
        "LUWAK_KEYSTORE_B64" to System.getenv("LUWAK_KEYSTORE_B64"),
        "LUWAK_KEYSTORE_PASSWORD" to
            System.getenv("LUWAK_KEYSTORE_PASSWORD"),
        "LUWAK_KEY_ALIAS" to System.getenv("LUWAK_KEY_ALIAS"),
        "LUWAK_KEY_PASSWORD" to System.getenv("LUWAK_KEY_PASSWORD")
    )
    val releaseKeystoreB64 = releaseSigningEnv["LUWAK_KEYSTORE_B64"]
    val requestedTaskNames = gradle.startParameter.taskNames.map {
        it.substringAfterLast(':').lowercase()
    }
    // assemble/build tanpa varian ikut memaketkan release,
    // jadi ikut wajib secret. assembleDebug tidak.
    val releasePackagingRequested = requestedTaskNames.any { task ->
        task == "assemble" || task == "build" ||
            (task.endsWith("release") &&
                (task.startsWith("assemble") ||
                    task.startsWith("bundle") ||
                    task.startsWith("package") ||
                    task.startsWith("sign") ||
                    task.startsWith("install")))
    }
    if (releasePackagingRequested) {
        val missingSecrets = releaseSigningEnv
            .filterValues { it.isNullOrBlank() }
            .keys
        if (missingSecrets.isNotEmpty()) {
            throw GradleException(
                "Build release dibatalkan: secret signing " +
                    "belum lengkap, yang kosong: " +
                    missingSecrets.joinToString(", ") +
                    ". Tanpa secret lengkap APK release " +
                    "tidak ditandatangani kunci rilis, " +
                    "jadi build dihentikan supaya tidak " +
                    "menghasilkan APK unsigned. Isi " +
                    "keempat secret LUWAK_* (panduan " +
                    "docs/SIGNING_RILIS.md), atau build " +
                    "debug saja: assembleDebug."
            )
        }
    }
    val releaseKeystoreFile =
        project.layout.buildDirectory.file("release.keystore").get().asFile
    if (!releaseKeystoreB64.isNullOrBlank()) {
        val keystoreBytes = try {
            Base64.getDecoder().decode(releaseKeystoreB64.trim())
        } catch (e: IllegalArgumentException) {
            throw GradleException(
                "Build dibatalkan: LUWAK_KEYSTORE_B64 " +
                    "bukan Base64 yang valid. Periksa " +
                    "secret itu (panduan " +
                    "docs/SIGNING_RILIS.md); nilainya " +
                    "tidak ditampilkan di log.",
                e
            )
        }
        releaseKeystoreFile.parentFile.mkdirs()
        releaseKeystoreFile.writeBytes(keystoreBytes)
    }

    signingConfigs {
        create("release") {
            if (!releaseKeystoreB64.isNullOrBlank()) {
                storeFile = releaseKeystoreFile
                storePassword =
                    releaseSigningEnv["LUWAK_KEYSTORE_PASSWORD"]
                keyAlias = releaseSigningEnv["LUWAK_KEY_ALIAS"]
                keyPassword = releaseSigningEnv["LUWAK_KEY_PASSWORD"]
            }
        }
        getByName("debug") {
            storeFile = debugKeystoreFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            // 0.1.39 ISOLASI crash startup: R8 minify+shrink
            // DIMATIKAN di debug. 0.1.29 (R8) bisa dibuka,
            // 0.1.33+ crash sebelum splash; mematikan R8 di
            // build yang dites user membuktikan/menyingkirkan
            // R8 sebagai penyebab. Harga jujurnya: APK debug
            // lebih besar sementara. Release tetap minify.
            // 0.1.57 diet langkah 1: R8 shrink saja,
            // tanpa rename (proguard-debug.pro).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-debug.pro"
            )
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    // Split APK per ABI 0.1.109 (diet unduhan publik/Sfile,
    // disetujui conk): assemble menghasilkan APK arm64-v8a
    // + armeabi-v7a terpisah (unduhan jauh lebih kecil dari
    // universal) PLUS universal tetap dibuat. Salah pilih
    // ABI ditolak installer secara jujur, fungsi tidak
    // berubah. CATATAN workflow: artifact upload saat ini
    // hanya mengambil app-debug.apk/app-release.apk, jadi
    // task copyUniversal* di bawah menyalin universal ke
    // nama lama supaya CI tetap hijau; file split baru
    // ikut ter-upload sesudah path workflow diubah manual
    // jadi wildcard *.apk (API tidak punya izin workflow).
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // Hysteria2 + SlowDNS memakai biner client sebagai
    // subprocess (libhysteria.so diunduh task downloadHysteria,
    // libdnstt.so dibangun dari source task buildDnstt, keduanya
    // di bawah). Supaya biner itu bisa DIEKSEKUSI, installer
    // harus mengekstrak .so ke nativeLibraryDir:
    // useLegacyPackaging=true = extractNativeLibs=true.
    // (Exec langsung dari APK tidak bisa, dan W^X melarang
    // exec dari filesDir pada targetSdk 34.)
    // Dampak jujur: .so di dalam APK jadi terkompresi sehingga
    // file APK yang diunduh lebih kecil, tapi saat install
    // semua .so (libv2ray, hev, hysteria) diekstrak ke storage
    // perangkat — ruang terpakai sesudah install lebih besar
    // daripada mode tanpa ekstraksi.
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // ARM saja (pengganti ndk abiFilters, lihat
            // catatan di defaultConfig): buang .so x86/
            // x86_64 dari AAR supaya universal tidak
            // membengkak. Split per ABI di atas yang
            // menentukan isi tiap APK split.
            excludes += listOf("lib/x86/**", "lib/x86_64/**")
            // Jangan strip biner Hysteria: byte yang dipaketkan
            // harus persis byte rilis resmi yang di-pin SHA256.
            // libdnstt.so sudah di-strip ldflags -s -w saat
            // build; jangan di-strip ulang AGP.
            // libopenvpn3.so (engine OpenVPN native, dibangun
            // task buildOpenVpn3) SENGAJA tidak masuk daftar
            // ini: AGP men-strip-nya otomatis, dan itu yang
            // diinginkan (ukuran APK turun, simbol debug tidak
            // dibutuhkan di perangkat).
            keepDebugSymbols += listOf("**/libhysteria.so", "**/libdnstt.so")
        }
    }

    sourceSets {
        getByName("main") {
            // PNG logo/launcher hasil decode Base64 (task
            // decodeLogoResources) — MENAMBAH res bawaan.
            res.srcDir(generatedLogoResDir)
            // libhysteria.so hasil unduhan (build/generated,
            // di-gitignore lewat app/build/) — JANGAN commit
            // binernya ke repo. srcDir ini MENAMBAH, bukan
            // mengganti, jniLibs bawaan src/main/jniLibs.
            jniLibs.srcDir(
                File(layout.buildDirectory.get().asFile, "generated/hysteriaJniLibs")
            )
            // libdnstt.so hasil build dari source dnstt terpin
            // (task buildDnstt di bawah, build/generated —
            // di-gitignore lewat app/build/). JANGAN commit
            // binernya ke repo.
            jniLibs.srcDir(
                File(layout.buildDirectory.get().asFile, "generated/dnsttJniLibs")
            )
            // libopenvpn3.so hasil build dari source OpenVPN3
            // terpin (task buildOpenVpn3 di bawah,
            // build/generated — di-gitignore lewat app/build/).
            // JANGAN commit binernya ke repo.
            jniLibs.srcDir(
                File(layout.buildDirectory.get().asFile, "generated/openvpnJniLibs")
            )
        }
    }

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/jni/Android.mk")
        }
    }

    ndkVersion = "27.2.12479018"
}

// Salin APK universal hasil split ke nama lama yang
// diambil workflow (app-debug.apk / app-release.apk) dan
// cetak ukuran tiap split ke log CI sebagai bukti split
// benar-benar dihasilkan, walau artifact upload belum
// mengambil file split-nya (perlu edit workflow manual).
for (variant in listOf("debug", "release")) {
    val copyTask = tasks.register("copyUniversal${variant.replaceFirstChar { it.uppercaseChar() }}Apk") {
        description = "Copies universal $variant APK to legacy workflow name, prints split sizes"
        doLast {
            val outDir = File(
                layout.buildDirectory.get().asFile,
                "outputs/apk/$variant"
            )
            val universal = File(outDir, "app-universal-$variant.apk")
            if (!universal.exists()) {
                throw GradleException(
                    "APK universal tidak ditemukan: " +
                        universal.absolutePath + " isi folder: " +
                        (outDir.list()?.joinToString(", ") ?: "-")
                )
            }
            universal.copyTo(
                File(outDir, "app-$variant.apk"), overwrite = true
            )
            outDir.listFiles()
                ?.filter { it.name.endsWith(".apk") }
                ?.sortedBy { it.name }
                ?.forEach {
                    println("APK $variant ${it.name}: ${it.length()} bytes")
                }
        }
    }
    tasks.matching {
        it.name == "assemble${variant.replaceFirstChar { c -> c.uppercaseChar() }}"
    }.configureEach { finalizedBy(copyTask) }
}

val decodeLogoResources by tasks.registering {
    description =
        "Decodes Base64 logo/launcher PNGs (src/main/logo-b64) into generated res"
    inputs.dir(logoB64Dir)
    inputs.dir(soundB64Dir)
    outputs.dir(generatedLogoResDir)
    doLast {
        generatedLogoResDir.deleteRecursively()
        var decoded = 0
        (logoB64Dir.walkTopDown().toList() +
            soundB64Dir.walkTopDown().toList())
            .filter { it.isFile && (it.name.endsWith(".png.b64") || it.name.endsWith(".mp3.b64") || it.name.endsWith(".jpg.b64")) }
            .forEach { b64File ->
                val baseDir = if (b64File.path.startsWith(soundB64Dir.path)) soundB64Dir else logoB64Dir
                val relative = b64File.relativeTo(baseDir).path
                    .removeSuffix(".b64")
                val outFile = File(generatedLogoResDir, relative)
                outFile.parentFile.mkdirs()
                val bytes = Base64.getMimeDecoder()
                    .decode(b64File.readText())
                // Tanda tangan PNG: gagal jujur kalau .b64 rusak,
                // jangan biarkan AAPT2 yang menebak.
                val pngMagic = byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47,
                    0x0D, 0x0A, 0x1A, 0x0A
                )
                val isPng = relative.endsWith(".png")
                val isMp3 = relative.endsWith(".mp3") &&
                    bytes.size > 3 &&
                    ((bytes[0] == 0x49.toByte() && bytes[1] == 0x44.toByte() && bytes[2] == 0x33.toByte()) ||
                     (bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0))
                if (isPng && (bytes.size < pngMagic.size ||
                    !bytes.copyOfRange(0, pngMagic.size)
                        .contentEquals(pngMagic))
                ) {
                    throw GradleException(
                        "${b64File.path} hasil decode bukan PNG valid"
                    )
                }
                val isJpg = relative.endsWith(".jpg") &&
                    bytes.size > 2 &&
                    bytes[0] == 0xFF.toByte() &&
                    bytes[1] == 0xD8.toByte()
                if (relative.endsWith(".jpg") && !isJpg) {
                    throw GradleException(
                        "${b64File.path} hasil decode bukan JPG valid"
                    )
                }
                if (relative.endsWith(".mp3") && !isMp3) {
                    throw GradleException(
                        "${b64File.path} hasil decode bukan MP3 valid"
                    )
                }
                outFile.writeBytes(bytes)
                decoded++
            }
        if (decoded == 0) {
            throw GradleException(
                "Tidak ada *.png.b64 di ${logoB64Dir.absolutePath} — " +
                    "logo/launcher tidak bisa dibuat"
            )
        }
        println("decodeLogoResources: $decoded PNG -> $generatedLogoResDir")
    }
}

// libv2ray (Xray-core, dipakai engine V2Ray) — DIUNDUH SAAT BUILD.
// Alasannya: file .aar (62MB, biner) TIDAK BISA lewat push GitHub
// snapshot (hanya teks UTF-8), dan file workflow
// .github/workflows/ tidak bisa diubah lewat API, jadi AAR tidak
// bisa di-commit ke repo. Solusinya: Gradle mengunduhnya dari
// rilis GitHub resmi yang di-pin, SEKALI saja (kalau file sudah
// ada dengan ukuran yang benar, task di-skip).
// Sumber: 2dust/AndroidLibXrayLite — repo yang sama dengan yang
// dipakai v2rayNG sendiri di CI-nya (workflow build.yml mereka
// mengunduh libv2ray.aar dari repo ini, tag yang sama dengan
// rilis v2rayNG). Tag di-pin: v26.12.11. URL sudah diverifikasi
// (HTTP 200, 61.990.203 byte) — lihat docs/V2RAY_CORE.md.
// File hasil unduhan ada di build/ (di-gitignore, tidak ikut push).
val libV2rayUrl = "https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.12.11/libv2ray.aar"
val libV2rayExpectedSize = 61990203L
// Pin SHA256 0.1.66 (audit): ukuran saja tidak cukup untuk
// biner terbesar; hash dihitung dari rilis resmi v26.12.11
// yang ukurannya cocok pin di atas.
val libV2raySha256 =
    "228e169a49c44a7f49474c8eff900201c035f2e1abe16088dfeeaee491544d20"
// File biasa (bukan Provider<RegularFile> — Provider tidak punya
// .asFile langsung, harus .get().asFile).
val libV2rayFile = File(layout.projectDirectory.asFile, "build/libs/libv2ray.aar")


/**
 * Unduh satu file dengan coba-ulang terbatas (0.2.0):
 * CI merah beruntun run #158-161, langkah gradle gagal
 * di tengah build saat layanan cache GitHub terganggu
 * (anotasi cache 400 / services aren't available) dan
 * build dingin harus mengunduh ulang semua biner/tarball
 * terpin dari jaringan. Satu kegagalan jaringan sesaat
 * tidak boleh membunuh seluruh build: coba maks 4 kali
 * berjeda, verifikasi pin ukuran+SHA256 tetap di
 * pemanggil sesudah unduhan selesai.
 */
fun downloadWithRetry(url: String, outFile: File) {
    var lastError: Exception? = null
    for (attempt in 1..4) {
        try {
            val connection = URL(url).openConnection()
            connection.setRequestProperty(
                "User-Agent", "LuwaklieukTunnelVPN"
            )
            connection.connectTimeout = 30_000
            connection.readTimeout = 300_000
            connection.getInputStream().use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return
        } catch (e: Exception) {
            lastError = e
            outFile.delete()
            if (attempt < 4) {
                Thread.sleep(attempt * 10_000L)
            }
        }
    }
    throw GradleException(
        "Unduh gagal 4 kali: $url (" +
            (lastError?.message ?: lastError?.javaClass?.simpleName) +
            ")"
    )
}

val downloadLibV2ray by tasks.registering {
    description = "Downloads libv2ray.aar (Xray-core v26.12.11) for the V2Ray engine"
    outputs.file(libV2rayFile)
    // Skip kalau sudah ada dengan ukuran yang benar.
    outputs.upToDateWhen {
        libV2rayFile.exists() &&
            libV2rayFile.length() == libV2rayExpectedSize &&
            sha256Hex(libV2rayFile) == libV2raySha256
    }
    doLast {
        val outFile = libV2rayFile
        outFile.parentFile.mkdirs()
        downloadWithRetry(libV2rayUrl, outFile)
        if (outFile.length() != libV2rayExpectedSize ||
            sha256Hex(outFile) != libV2raySha256
        ) {
            val got = outFile.length()
            val gotSha = if (outFile.exists()) sha256Hex(outFile) else "-"
            outFile.delete()
            throw GradleException(
                "libv2ray.aar pin mismatch: expected " +
                    "$libV2rayExpectedSize bytes sha256 $libV2raySha256, " +
                    "got $got bytes sha256 $gotSha. " +
                    "URL mungkin sudah tidak valid — lihat docs/V2RAY_CORE.md."
            )
        }
    }
}

// Biner client Hysteria resmi v2.14.0 (MIT, HyNetworks/hysteria)
// untuk engine Hysteria2 — DIUNDUH SAAT BUILD, pola yang sama
// dengan libv2ray di atas, ditambah verifikasi SHA256.
// Ditaruh sebagai jniLibs libhysteria.so per ABI di
// build/generated/hysteriaJniLibs (sudah di-gitignore lewat
// app/build/) supaya dipaketkan ke APK dan diekstrak installer
// ke nativeLibraryDir, tempat engine menjalankannya sebagai
// subprocess. JANGAN commit binernya.
val hysteriaBaseUrl =
    "https://github.com/HyNetworks/hysteria/releases/download/app%2Fv2.14.0"
val hysteriaJniLibsDir =
    File(layout.buildDirectory.get().asFile, "generated/hysteriaJniLibs")
val hysteriaArm64File = File(hysteriaJniLibsDir, "arm64-v8a/libhysteria.so")
val hysteriaArmv7File = File(hysteriaJniLibsDir, "armeabi-v7a/libhysteria.so")
val hysteriaArm64Size = 23342384L
val hysteriaArm64Sha256 =
    "7d3c67ed4e2e537d72006b06d17019db5ee0edbda566141b14cf575eeeecd9eb"
val hysteriaArmv7Size = 24279212L
val hysteriaArmv7Sha256 =
    "610e9730285621837c3cbd3486f40cd51a3b53cd06c46ca948db8a5dfe4bdddf"

fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

fun hysteriaFileOk(file: File, expectedSize: Long, expectedSha256: String): Boolean =
    file.exists() && file.length() == expectedSize &&
        sha256Hex(file) == expectedSha256

fun downloadHysteriaAsset(
    assetName: String,
    outFile: File,
    expectedSize: Long,
    expectedSha256: String
) {
    if (hysteriaFileOk(outFile, expectedSize, expectedSha256)) return
    outFile.parentFile.mkdirs()
    // Unduh ke file sementara dulu; hanya file yang lolos pin
    // ukuran + SHA256 yang boleh jadi libhysteria.so.
    val tmpFile = File(outFile.parentFile, outFile.name + ".download")
    downloadWithRetry("$hysteriaBaseUrl/$assetName", tmpFile)
    if (tmpFile.length() != expectedSize || sha256Hex(tmpFile) != expectedSha256) {
        val gotSize = tmpFile.length()
        val gotSha = if (tmpFile.exists()) sha256Hex(tmpFile) else "-"
        tmpFile.delete()
        throw GradleException(
            "$assetName pin mismatch: expected $expectedSize bytes " +
                "sha256 $expectedSha256, got $gotSize bytes sha256 $gotSha. " +
                "URL/rilis Hysteria v2.14.0 mungkin sudah berubah."
        )
    }
    if (outFile.exists()) outFile.delete()
    if (!tmpFile.renameTo(outFile)) {
        tmpFile.copyTo(outFile, overwrite = true)
        tmpFile.delete()
    }
    outFile.setExecutable(true, false)
}

val downloadHysteria by tasks.registering {
    description =
        "Downloads official Hysteria v2.14.0 client binaries (arm64/armv7) for the Hysteria2 engine"
    outputs.files(hysteriaArm64File, hysteriaArmv7File)
    // Skip kalau kedua biner sudah ada dan lolos pin.
    outputs.upToDateWhen {
        hysteriaFileOk(hysteriaArm64File, hysteriaArm64Size, hysteriaArm64Sha256) &&
            hysteriaFileOk(hysteriaArmv7File, hysteriaArmv7Size, hysteriaArmv7Sha256)
    }
    doLast {
        downloadHysteriaAsset(
            "hysteria-android-arm64",
            hysteriaArm64File,
            hysteriaArm64Size,
            hysteriaArm64Sha256
        )
        downloadHysteriaAsset(
            "hysteria-android-armv7",
            hysteriaArmv7File,
            hysteriaArmv7Size,
            hysteriaArmv7Sha256
        )
    }
}

// Client dnstt (SlowDNS) — DIBANGUN DARI SOURCE SAAT BUILD.
// dnstt resmi David Fifield berlisensi CC0-1.0 (public domain)
// dan TIDAK menyediakan biner Android resmi, jadi tidak ada
// biner rilis yang bisa diunduh seperti Hysteria. Yang di-pin:
// commit source persis + toolchain Go persis (ukuran + SHA256
// tarball). Hasil cross-compile dua ABI ditaruh sebagai
// jniLibs libdnstt.so di build/generated/dnsttJniLibs
// (di-gitignore lewat app/build/) supaya dipaketkan ke APK dan
// diekstrak installer ke nativeLibraryDir, tempat engine
// menjalankannya sebagai subprocess. JANGAN commit binernya.
// Dependensi Go dnstt (flynn/noise, utls, kcp-go, smux)
// berlisensi permisif dan diunduh `go build` dari module
// proxy sesuai go.mod/go.sum commit terpin itu.
val dnsttRepoUrl = "https://www.bamsoftware.com/git/dnstt.git"
val dnsttCommit = "0c5c52a57d899c05428c116898941761a2ed83c2"
val goVersion = "1.26.12"
val goTarballName = "go$goVersion.linux-amd64.tar.gz"
val goTarballUrl = "https://go.dev/dl/$goTarballName"
val goTarballSize = 67114759L
val goTarballSha256 =
    "625e6b3f7170876645a980a9c5813c1bba8b3182ba2d06f002b8dcbb599b9f1f"
val dnsttWorkDir = File(layout.buildDirectory.get().asFile, "dnstt-work")
val dnsttJniLibsDir =
    File(layout.buildDirectory.get().asFile, "generated/dnsttJniLibs")
val dnsttArm64File = File(dnsttJniLibsDir, "arm64-v8a/libdnstt.so")
val dnsttArmv7File = File(dnsttJniLibsDir, "armeabi-v7a/libdnstt.so")
val projectRootDir = rootProject.projectDir

/**
 * Jalankan perintah eksternal (git/tar/go) dan gagal jujur
 * dengan ekor output-nya kalau exit code bukan 0. Sengaja
 * ProcessBuilder langsung, bukan exec {} DSL, supaya
 * environment + working dir eksplisit dan tidak ada kejutan
 * sintaks Gradle Kotlin DSL. Output dibaca sampai habis
 * SEBELUM waitFor supaya pipe tidak deadlock.
 */
fun runBuildCommand(
    description: String,
    workingDir: File,
    envVars: Map<String, String>,
    command: List<String>
): String {
    workingDir.mkdirs()
    val process = try {
        ProcessBuilder(command)
            .directory(workingDir)
            .redirectErrorStream(true)
            .apply { environment().putAll(envVars) }
            .start()
    } catch (e: Exception) {
        throw GradleException(
            "$description gagal dijalankan (${command.firstOrNull()}): " +
                (e.message ?: e.javaClass.simpleName) +
                " — perintah itu harus ada di PATH mesin build"
        )
    }
    val output = process.inputStream.bufferedReader().readText()
    val exitCode = process.waitFor()
    if (exitCode != 0) {
        throw GradleException(
            "$description gagal (exit $exitCode): " +
                command.joinToString(" ") + "\n" + output.takeLast(4000)
        )
    }
    return output
}

/**
 * Cari clang NDK API 24 untuk satu target. Urutan: env
 * ANDROID_NDK_HOME/ANDROID_NDK_ROOT, local.properties
 * (ndk.dir, lalu sdk.dir/ndk/27.2.12479018), env
 * ANDROID_HOME/ANDROID_SDK_ROOT (ndk/27.2.12479018, lalu
 * versi ndk lain apa pun yang terpasang), terakhir lokasi
 * default Android Studio. Tidak ketemu = gagal jujur dengan
 * daftar lokasi yang dicari, bukan diam-diam melewatkan ABI.
 */
fun findNdkClang(clangName: String): File {
    val ndkCandidates = mutableListOf<File>()
    for (envName in listOf("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT")) {
        System.getenv(envName)?.takeIf { it.isNotBlank() }
            ?.let { ndkCandidates.add(File(it)) }
    }
    val localProps = File(projectRootDir, "local.properties")
    if (localProps.exists()) {
        for (rawLine in localProps.readLines()) {
            val line = rawLine.trim()
            when {
                line.startsWith("ndk.dir=") ->
                    ndkCandidates.add(File(line.removePrefix("ndk.dir=").trim()))
                line.startsWith("sdk.dir=") -> {
                    val sdkDir = File(line.removePrefix("sdk.dir=").trim())
                    ndkCandidates.add(File(sdkDir, "ndk/27.2.12479018"))
                }
            }
        }
    }
    for (envName in listOf("ANDROID_HOME", "ANDROID_SDK_ROOT")) {
        val sdkPath = System.getenv(envName)?.takeIf { it.isNotBlank() }
            ?: continue
        val sdkDir = File(sdkPath)
        ndkCandidates.add(File(sdkDir, "ndk/27.2.12479018"))
        File(sdkDir, "ndk").listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            ?.let { ndkCandidates.addAll(it) }
    }
    ndkCandidates.add(
        File(System.getProperty("user.home"), "Android/Sdk/ndk/27.2.12479018")
    )
    for (ndkDir in ndkCandidates) {
        val prebuiltDir = File(ndkDir, "toolchains/llvm/prebuilt")
        val hostDirs = prebuiltDir.listFiles()
            ?.filter { it.isDirectory } ?: continue
        for (hostDir in hostDirs) {
            val clang = File(hostDir, "bin/$clangName")
            if (clang.exists()) return clang
        }
    }
    throw GradleException(
        "NDK clang $clangName tidak ditemukan — install " +
            "ndk;27.2.12479018 (sdkmanager) atau set " +
            "ANDROID_NDK_HOME. Dicari di: " +
            ndkCandidates.joinToString(", ") { it.absolutePath }
    )
}

val buildDnstt by tasks.registering {
    description =
        "Builds dnstt-client (SlowDNS, CC0) from pinned source for arm64/armv7"
    // Pin ikut jadi input: ganti commit/toolchain di file ini
    // = task jalan lagi, bukan memakai .so lama diam-diam.
    inputs.property("dnsttCommit", dnsttCommit)
    inputs.property("goVersion", goVersion)
    inputs.property("goTarballSha256", goTarballSha256)
    outputs.files(dnsttArm64File, dnsttArmv7File)
    // Skip kalau kedua .so hasil build sebelumnya masih ada.
    outputs.upToDateWhen {
        dnsttArm64File.exists() && dnsttArm64File.length() > 0 &&
            dnsttArmv7File.exists() && dnsttArmv7File.length() > 0
    }
    doLast {
        dnsttWorkDir.mkdirs()
        dnsttArm64File.parentFile.mkdirs()
        dnsttArmv7File.parentFile.mkdirs()

        // 1. Toolchain Go terpin: unduh tarball hanya kalau
        // belum ada / tidak lolos pin ukuran + SHA256.
        val goTarball = File(dnsttWorkDir, goTarballName)
        val tarballOk = goTarball.exists() &&
            goTarball.length() == goTarballSize &&
            sha256Hex(goTarball) == goTarballSha256
        if (!tarballOk) {
            val tmpFile = File(dnsttWorkDir, "$goTarballName.download")
            downloadWithRetry(goTarballUrl, tmpFile)
            if (tmpFile.length() != goTarballSize ||
                sha256Hex(tmpFile) != goTarballSha256
            ) {
                val gotSize = tmpFile.length()
                val gotSha = if (tmpFile.exists()) sha256Hex(tmpFile) else "-"
                tmpFile.delete()
                throw GradleException(
                    "$goTarballName pin mismatch: expected $goTarballSize " +
                        "bytes sha256 $goTarballSha256, got $gotSize bytes " +
                        "sha256 $gotSha. URL/rilis Go $goVersion mungkin berubah."
                )
            }
            if (goTarball.exists()) goTarball.delete()
            if (!tmpFile.renameTo(goTarball)) {
                tmpFile.copyTo(goTarball, overwrite = true)
                tmpFile.delete()
            }
        }
        // Ekstrak hanya kalau biner go belum ada (tarball
        // berisi folder go/ di akarnya).
        val goBinary = File(dnsttWorkDir, "go/bin/go")
        if (!goBinary.exists()) {
            File(dnsttWorkDir, "go").deleteRecursively()
            runBuildCommand(
                "Ekstrak toolchain Go",
                dnsttWorkDir,
                emptyMap(),
                listOf("tar", "-xzf", goTarball.absolutePath, "-C", dnsttWorkDir.absolutePath)
            )
        }
        if (!goBinary.exists()) {
            throw GradleException(
                "Toolchain Go tidak ada sesudah ekstrak: ${goBinary.absolutePath}"
            )
        }

        // 2. Source dnstt terpin: clone sekali, checkout
        // commit pin, verifikasi HEAD persis pin itu.
        val srcDir = File(dnsttWorkDir, "dnstt-src")
        fun gitHead(): String = runBuildCommand(
            "git rev-parse HEAD dnstt",
            srcDir,
            emptyMap(),
            listOf("git", "-C", srcDir.absolutePath, "rev-parse", "HEAD")
        ).trim()
        if (File(srcDir, ".git").exists()) {
            if (gitHead() != dnsttCommit) {
                runBuildCommand(
                    "git fetch dnstt",
                    srcDir,
                    emptyMap(),
                    listOf("git", "-C", srcDir.absolutePath, "fetch", "--quiet", "origin")
                )
                runBuildCommand(
                    "git checkout dnstt terpin",
                    srcDir,
                    emptyMap(),
                    listOf(
                        "git", "-C", srcDir.absolutePath,
                        "checkout", "--quiet", dnsttCommit
                    )
                )
            }
        } else {
            srcDir.deleteRecursively()
            runBuildCommand(
                "git clone dnstt",
                dnsttWorkDir,
                emptyMap(),
                listOf("git", "clone", "--quiet", dnsttRepoUrl, srcDir.absolutePath)
            )
            runBuildCommand(
                "git checkout dnstt terpin",
                srcDir,
                emptyMap(),
                listOf(
                    "git", "-C", srcDir.absolutePath,
                    "checkout", "--quiet", dnsttCommit
                )
            )
        }
        val head = gitHead()
        if (head != dnsttCommit) {
            throw GradleException(
                "Source dnstt HEAD $head != commit terpin $dnsttCommit — " +
                    "berhenti, jangan build source yang tidak terpin."
            )
        }

        // 3. Cross-compile dua ABI dengan clang NDK API 24
        // (minSdk 24). CGO_ENABLED=1 wajib untuk android/arm.
        val goPathDir = File(dnsttWorkDir, "gopath")
        val goCacheDir = File(dnsttWorkDir, "gocache")
        val builds = listOf(
            Triple("arm64", "aarch64-linux-android24-clang", dnsttArm64File),
            Triple("arm", "armv7a-linux-androideabi24-clang", dnsttArmv7File)
        )
        for ((goArch, clangName, outFile) in builds) {
            val clang = findNdkClang(clangName)
            val environment = mutableMapOf(
                "PATH" to goBinary.parentFile.absolutePath +
                    File.pathSeparator + (System.getenv("PATH") ?: ""),
                "GOPATH" to goPathDir.absolutePath,
                "GOCACHE" to goCacheDir.absolutePath,
                "GOTOOLCHAIN" to "local",
                "CGO_ENABLED" to "1",
                "GOOS" to "android",
                "GOARCH" to goArch,
                "CC" to clang.absolutePath
            )
            if (goArch == "arm") environment["GOARM"] = "7"
            runBuildCommand(
                "go build dnstt-client android/$goArch",
                srcDir,
                environment,
                listOf(
                    goBinary.absolutePath, "build",
                    "-trimpath", "-ldflags=-s -w",
                    "-o", outFile.absolutePath,
                    "./dnstt-client"
                )
            )
            if (!outFile.exists() || outFile.length() == 0L) {
                throw GradleException(
                    "go build android/$goArch tidak menghasilkan ${outFile.absolutePath}"
                )
            }
            outFile.setExecutable(true, false)
            println(
                "libdnstt.so android/$goArch: ${outFile.length()} bytes " +
                    "(${outFile.absolutePath})"
            )
        }
    }
}

// Engine OpenVPN native — DIBANGUN DARI SOURCE SAAT BUILD.
// OpenVPN3 release/3.11.8 (commit 4f3bdef7…, dual-license
// AGPL-3.0-only OR MPL-2.0; Luwaklieuk memilih MPL-2.0)
// + Asio 1.32.0 (Boost-1.0) + mbedTLS 3.6.8 (Apache-2.0
// dipilih) + LZ4 1.11.1 (BSD-2-Clause). Empat tarball
// diunduh dengan pin URL + ukuran + SHA256 penuh (pola
// downloadHysteria/buildDnstt), diekstrak, lalu CMake
// (app/src/main/cpp-openvpn/, glue JNI tulisan sendiri,
// tanpa kode ics-openvpn/GPL) membangun libopenvpn3.so per
// ABI dengan NDK yang sama seperti findNdkClang. Hasilnya
// ke build/generated/openvpnJniLibs (di-gitignore lewat
// app/build/) — JANGAN commit biner/source hasil unduhan.
// Catatan pin: arsip codeload GitHub (openvpn3/asio)
// hash-nya tidak dijamin stabil selamanya; commit/tag pin
// adalah jangkarnya dan mismatch SHA256 = gagal jujur,
// update pin harus sadar (lihat docs/OPENVPN_CORE.md).
val openVpnWorkDir = File(layout.buildDirectory.get().asFile, "openvpn-work")
val openVpnJniLibsDir =
    File(layout.buildDirectory.get().asFile, "generated/openvpnJniLibs")
val openVpnArm64File = File(openVpnJniLibsDir, "arm64-v8a/libopenvpn3.so")
val openVpnArmv7File = File(openVpnJniLibsDir, "armeabi-v7a/libopenvpn3.so")
val openVpnCppDir = File(layout.projectDirectory.asFile, "src/main/cpp-openvpn")

// nama file, URL, ukuran, SHA256, folder hasil ekstrak,
// file penanda ekstrak utuh.
val openVpnTarballs = listOf(
    listOf(
        "openvpn3-release-3.11.8.tar.gz",
        "https://github.com/OpenVPN/openvpn3/archive/refs/tags/release/3.11.8.tar.gz",
        "2329444",
        "ae9849055aabf9ac70885097c14aa7abbe00e80fc7703944fb0f7f0c5bfe425f",
        "openvpn3-release-3.11.8",
        "client/ovpncli.hpp"
    ),
    listOf(
        "asio-asio-1-32-0.tar.gz",
        "https://github.com/chriskohlhoff/asio/archive/refs/tags/asio-1-32-0.tar.gz",
        "2857719",
        "f1b94b80eeb00bb63a3c8cef5047d4e409df4d8a3fe502305976965827d95672",
        "asio-asio-1-32-0",
        "asio/include/asio.hpp"
    ),
    listOf(
        "mbedtls-3.6.8.tar.bz2",
        "https://github.com/Mbed-TLS/mbedtls/releases/download/mbedtls-3.6.8/mbedtls-3.6.8.tar.bz2",
        "5558127",
        "bc54b818e87f49c0b3281dd85d24adaede0e63b4e822e3fbd49c005a38b9595b",
        "mbedtls-3.6.8",
        "include/mbedtls/ssl.h"
    ),
    listOf(
        "lz4-1.11.1.tar.gz",
        "https://github.com/lz4/lz4/releases/download/v1.11.1/lz4-1.11.1.tar.gz",
        "553363",
        "683fed08a844ad012196381e40badf80c0bbe4962959761416d41c9e67d77ec7",
        "lz4-1.11.1",
        "build/cmake/CMakeLists.txt"
    )
)

val buildOpenVpn3 by tasks.registering {
    description =
        "Builds libopenvpn3.so (OpenVPN3 3.11.8 MPL-2.0 + Asio/mbedTLS/LZ4) from pinned source for arm64/armv7"
    // Pin + glue sendiri ikut jadi input: ganti pin/CMake/
    // JNI di repo = task jalan lagi, bukan memakai .so lama
    // diam-diam.
    inputs.property(
        "openVpnPins",
        openVpnTarballs.joinToString(";") { it.joinToString("|") }
    )
    inputs.files(
        File(openVpnCppDir, "CMakeLists.txt"),
        File(openVpnCppDir, "openvpn_jni.cpp"),
        File(openVpnCppDir, "openvpn3.exports")
    )
    outputs.files(openVpnArm64File, openVpnArmv7File)
    // Skip kalau kedua .so hasil build sebelumnya masih ada
    // (dan input di atas tidak berubah).
    outputs.upToDateWhen {
        openVpnArm64File.exists() && openVpnArm64File.length() > 0 &&
            openVpnArmv7File.exists() && openVpnArmv7File.length() > 0
    }
    doLast {
        openVpnWorkDir.mkdirs()
        openVpnArm64File.parentFile.mkdirs()
        openVpnArmv7File.parentFile.mkdirs()

        // 1. Unduh + verifikasi pin + ekstrak empat tarball.
        val srcRoot = File(openVpnWorkDir, "src")
        srcRoot.mkdirs()
        for (tarball in openVpnTarballs) {
            val fileName = tarball[0]
            val url = tarball[1]
            val expectedSize = tarball[2].toLong()
            val expectedSha256 = tarball[3]
            val extractedDir = File(srcRoot, tarball[4])
            val marker = File(extractedDir, tarball[5])
            val tarballFile = File(openVpnWorkDir, fileName)
            val tarballOk = tarballFile.exists() &&
                tarballFile.length() == expectedSize &&
                sha256Hex(tarballFile) == expectedSha256
            if (!tarballOk) {
                val tmpFile = File(openVpnWorkDir, "$fileName.download")
                downloadWithRetry(url, tmpFile)
                if (tmpFile.length() != expectedSize ||
                    sha256Hex(tmpFile) != expectedSha256
                ) {
                    val gotSize = tmpFile.length()
                    val gotSha = if (tmpFile.exists()) {
                        sha256Hex(tmpFile)
                    } else {
                        "-"
                    }
                    tmpFile.delete()
                    throw GradleException(
                        "$fileName pin mismatch: expected " +
                            "$expectedSize bytes sha256 " +
                            "$expectedSha256, got $gotSize bytes " +
                            "sha256 $gotSha. Rilis/arsip upstream " +
                            "mungkin berubah — update pin sadar, " +
                            "lihat docs/OPENVPN_CORE.md."
                    )
                }
                if (tarballFile.exists()) tarballFile.delete()
                if (!tmpFile.renameTo(tarballFile)) {
                    tmpFile.copyTo(tarballFile, overwrite = true)
                    tmpFile.delete()
                }
            }
            if (!marker.exists()) {
                extractedDir.deleteRecursively()
                // tar -xf mendeteksi gzip/bzip2 dari isi file.
                // --no-same-owner: jangan warisi uid pembuat
                // arsip (runner bukan root, ekstrak bisa gagal).
                runBuildCommand(
                    "Ekstrak $fileName",
                    srcRoot,
                    emptyMap(),
                    listOf(
                        "tar", "--no-same-owner",
                        "-xf", tarballFile.absolutePath,
                        "-C", srcRoot.absolutePath
                    )
                )
            }
            if (!marker.exists()) {
                throw GradleException(
                    "Ekstrak $fileName tidak menghasilkan " +
                        "${marker.absolutePath} — struktur arsip " +
                        "berubah dari pin."
                )
            }
        }

        // 2. NDK dari clang yang sama dengan buildDnstt:
        // <ndk>/toolchains/llvm/prebuilt/<host>/bin/<clang>.
        val clang = findNdkClang("aarch64-linux-android24-clang")
        val ndkDir = clang.parentFile.parentFile.parentFile
            .parentFile.parentFile.parentFile
        val toolchainFile =
            File(ndkDir, "build/cmake/android.toolchain.cmake")
        if (!toolchainFile.exists()) {
            throw GradleException(
                "android.toolchain.cmake tidak ditemukan di " +
                    "${toolchainFile.absolutePath} (diturunkan " +
                    "dari clang ${clang.absolutePath}) — " +
                    "install ndk;27.2.12479018 atau set " +
                    "ANDROID_NDK_HOME."
            )
        }

        // 3. CMake per ABI (API 24 = minSdk, c++_static,
        // MinSizeRel — konfigurasi spike yang terbukti
        // compile kedua ABI). CMAKE_POLICY_VERSION_MINIMUM
        // pengaman untuk CMake 4.x di runner (CMakeLists
        // deps lama).
        val builds = listOf(
            "arm64-v8a" to openVpnArm64File,
            "armeabi-v7a" to openVpnArmv7File
        )
        for ((abi, outFile) in builds) {
            val buildDir = File(openVpnWorkDir, "build-$abi")
            runBuildCommand(
                "CMake configure OpenVPN3 $abi",
                openVpnWorkDir,
                emptyMap(),
                listOf(
                    "cmake",
                    "-S", openVpnCppDir.absolutePath,
                    "-B", buildDir.absolutePath,
                    "-DCMAKE_TOOLCHAIN_FILE=${toolchainFile.absolutePath}",
                    "-DANDROID_ABI=$abi",
                    "-DANDROID_PLATFORM=android-24",
                    "-DANDROID_STL=c++_static",
                    "-DCMAKE_BUILD_TYPE=MinSizeRel",
                    "-DCMAKE_POLICY_VERSION_MINIMUM=3.5",
                    "-DOVPN3_DIR=${File(srcRoot, "openvpn3-release-3.11.8").absolutePath}",
                    "-DASIO_DIR=${File(srcRoot, "asio-asio-1-32-0").absolutePath}",
                    "-DMBEDTLS_DIR=${File(srcRoot, "mbedtls-3.6.8").absolutePath}",
                    "-DLZ4_DIR=${File(srcRoot, "lz4-1.11.1").absolutePath}"
                )
            )
            runBuildCommand(
                "CMake build OpenVPN3 $abi",
                openVpnWorkDir,
                emptyMap(),
                listOf(
                    "cmake", "--build", buildDir.absolutePath, "-j4"
                )
            )
            val builtSo = File(buildDir, "libopenvpn3.so")
            if (!builtSo.exists() || builtSo.length() == 0L) {
                throw GradleException(
                    "Build OpenVPN3 $abi tidak menghasilkan " +
                        builtSo.absolutePath
                )
            }
            builtSo.copyTo(outFile, overwrite = true)
            println(
                "libopenvpn3.so $abi: ${outFile.length()} bytes " +
                    "(${outFile.absolutePath})"
            )
        }
    }
}

// preBuild jalan sebelum semua task kompilasi — jadi AAR pasti
// sudah ada saat compileKotlin / mergeNativeLibs membutuhkannya.
tasks.named("preBuild") {
    dependsOn(
        decodeLogoResources, downloadLibV2ray, downloadHysteria,
        buildDnstt, buildOpenVpn3
    )
}

// merge*/process*Resources membaca res source dir generated
// logo — pastikan decode selesai sebelum merge/link AAPT2,
// jangan hanya mengandalkan preBuild.
tasks.matching {
    (it.name.startsWith("merge") || it.name.startsWith("process")) &&
        it.name.contains("Resources")
}.configureEach { dependsOn(decodeLogoResources) }

// merge*JniLibFolders membaca sourceSets jniLibs (termasuk dir
// generated Hysteria + dnstt + OpenVPN) — pastikan unduhan/build selesai
// sebelum merge, jangan hanya mengandalkan preBuild.
tasks.matching { it.name.contains("JniLibFolders") }
    .configureEach { dependsOn(downloadHysteria, buildDnstt, buildOpenVpn3) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    // 0.1.49 diet: material-icons-extended dihapus, ikon
    // vektor sendiri di ui/theme/LuwakIcons.kt (31 ikon).
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.5")
    // JSch: com.jcraft:jsch:0.2.18 does NOT exist on Maven Central (404);
    // 0.2.x lives under the maintained mwiede fork, same com.jcraft.jsch API.
    implementation("com.github.mwiede:jsch:0.2.18")
    // 0.2.23 QR konfig: pindai kamera + buat/baca QR.
    // minSdk library 24 = minSdk aplikasi; lisensi Apache-2.0
    // dicatat di halaman Lisensi.
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // libv2ray (Xray-core, engine V2Ray) — diunduh task downloadLibV2ray
    // di atas ke build/libs/libv2ray.aar; file() mentolerir file yang
    // belum ada saat konfigurasi, dan preBuild memastikan file itu
    // sudah terunduh sebelum kompilasi.
    implementation(files("build/libs/libv2ray.aar"))

    // Unit test JVM (app/src/test): parser impor + kripto
    // .lwk. JUnit 4.13.2 + org.json asli dari Maven Central
    // (settings.gradle.kts sudah mavenCentral()) — org.json
    // bawaan android.jar unit test hanya stub yang melempar,
    // jadi implementasi aslinya ditarik khusus test.
    // testImplementation TIDAK masuk APK. android.util.Base64
    // diganti shadow test di src/test/java/android/util/.
    // Jalankan: gradle testDebugUnitTest (workflow CI
    // menjalankannya sebelum assembleDebug sejak 0.2.13).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    // 0.1.46 diet aman: ui-tooling/ui-test-manifest dihapus —
    // hanya untuk preview IDE, tidak ada @Preview di aplikasi,
    // tapi ikut masuk APK debug yang dites user.
}
