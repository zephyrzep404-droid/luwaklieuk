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
        versionCode = 351
        versionName = "0.3.51" // latar awal polos tanpa aurora + diet aman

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
    // Batch 5 point 36 (0.2.49): singkatan task Gradle
    // lokal (mis. `gradle aR` = assembleRelease) lolos
    // dari cek nama task di atas karena nama yang
    // diketik bukan nama penuh. Cek kedua di task graph:
    // bila graph benar-benar memuat task pemaket release,
    // secret wajib lengkap, apa pun singkatan yang
    // diketik. CI memakai nama penuh dan sudah tertangkap
    // cek pertama; ini menutup celah lokal saja.
    // test/lint release tidak memuat task pemaket ini,
    // jadi tetap tidak butuh secret.
    gradle.taskGraph.whenReady {
        val packagingTasks = setOf(
            "assembleRelease", "bundleRelease",
            "packageRelease", "signRelease",
            "installRelease"
        )
        val inGraph = allTasks.any {
            it.project == project &&
                it.name in packagingTasks
        }
        if (inGraph) {
            val missing = releaseSigningEnv
                .filterValues { it.isNullOrBlank() }
                .keys
            if (missing.isNotEmpty()) {
                throw GradleException(
                    "Build release dibatalkan: secret " +
                        "signing belum lengkap, yang " +
                        "kosong: " +
                        missing.joinToString(", ") +
                        ". Task pemaket release ada di " +
                        "task graph (termasuk lewat " +
                        "singkatan task), jadi build " +
                        "dihentikan supaya tidak " +
                        "menghasilkan APK unsigned. " +
                        "Panduan docs/SIGNING_RILIS.md, " +
                        "atau build debug: assembleDebug."
                )
            }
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

    // Batch 5 point 41 (0.2.49): lint masuk CI sebagai
    // baseline laporan dulu, bukan gerbang merah:
    // abortOnError=false supaya temuan lama tidak
    // memblokir batch; laporan lint tetap dihasilkan
    // dan bisa dibaca. lintDebug diikat ke
    // testDebugUnitTest di bawah supaya CI yang ada
    // (test + assembleDebug) menjalankannya tanpa
    // edit workflow. checkReleaseBuilds=false: lint
    // release tidak memperlambat/menggagalkan rilis.
    lint {
        abortOnError = false
        warningsAsErrors = false
        checkReleaseBuilds = false
        checkDependencies = false
    }

    // Hysteria2 + SlowDNS memakai biner client sebagai
    // subprocess (libhysteria.so dibangun task buildHysteria,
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
        resources {
            // Diet v0.3.24: geoip-only-cn-private.dat dari
            // AAR Xray tidak dipakai (geoip.dat penuh tetap
            // ada); hemat 22.278 byte terkompresi per APK.
            excludes += listOf("assets/geoip-only-cn-private.dat", "**/geoip-only-cn-private.dat")
            // Diet v0.3.44 aman: metadata library yang
            // tidak dibaca runtime Android (manifest
            // OSGi multi-release + file .version
            // AndroidX/Kotlin untuk tooling). Lisensi
            // META-INF/LICENSE* tetap dipertahankan.
            excludes += listOf(
                "META-INF/versions/**",
                "META-INF/*.version",
                // Diet v0.3.45 aman: DebugProbes hanya
                // untuk debugging coroutine (system
                // property), tidak dibaca runtime
                // normal; hemat 782 byte terkompresi.
                "DebugProbesKt.bin",
                // Diet v0.3.48 aman: metadata AGP
                // untuk tooling, tidak dibaca runtime.
                "META-INF/com/android/build/gradle/" +
                    "app-metadata.properties"
            )
        }
        jniLibs {
            useLegacyPackaging = true
            // ARM saja (pengganti ndk abiFilters, lihat
            // catatan di defaultConfig): buang .so x86/
            // x86_64 dari AAR supaya universal tidak
            // membengkak. Split per ABI di atas yang
            // menentukan isi tiap APK split.
            excludes += listOf("lib/x86/**", "lib/x86_64/**")
            // libhysteria.so + libdnstt.so sudah di-strip
            // ldflags -s -w saat build dari source; jangan
            // di-strip ulang AGP.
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
            // libhysteria.so hasil build dari source terpin
            // (task buildHysteria di bawah, build/generated,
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

// Batch 5 point 34-35,37 (0.2.49): nama APK hasil
// build jelas versi + ABI + varian, tanpa duplikat
// universal bernama lama. Dulu universal disalin ke
// app-debug.apk/app-release.apk sehingga artefak
// berisi 4 APK dengan universal dobel dan nama tanpa
// versi — risiko salah ambil 32/64-bit. Workflow
// sudah mengambil wildcard *.apk, jadi nama lama
// tidak dibutuhkan lagi. File DIPINDAH (rename),
// bukan disalin, jadi tidak ada duplikat isi.
val appVersionNameForApk =
    android.defaultConfig.versionName ?: "0.0.0"
val appVersionCodeForApk =
    android.defaultConfig.versionCode ?: 0
for (variant in listOf("debug", "release")) {
    val variantCap =
        variant.replaceFirstChar { it.uppercaseChar() }
    val renameTask = tasks.register(
        "rename${variantCap}Apks"
    ) {
        description =
            "Renames $variant APKs to version+ABI names, prints sizes and SHA256"
        doLast {
            val outDir = File(
                layout.buildDirectory.get().asFile,
                "outputs/apk/$variant"
            )
            val apks = outDir.listFiles()
                ?.filter { it.name.endsWith(".apk") }
                ?.sortedBy { it.name }
                ?: emptyList()
            if (apks.isEmpty()) {
                throw GradleException(
                    "Tidak ada APK $variant di " +
                        outDir.absolutePath
                )
            }
            for (apk in apks) {
                val abi = when {
                    apk.name.contains("arm64-v8a") ->
                        "arm64-v8a"
                    apk.name.contains("armeabi-v7a") ->
                        "armeabi-v7a"
                    apk.name.contains("universal") ->
                        "universal"
                    else -> apk.name
                        .removePrefix("app-")
                        .removeSuffix("-$variant.apk")
                        .removeSuffix(".apk")
                }
                val target = File(
                    outDir,
                    "Luwaklieuk-v$appVersionNameForApk-" +
                        "$abi-$variant.apk"
                )
                if (apk.absolutePath !=
                    target.absolutePath
                ) {
                    if (target.exists()) target.delete()
                    if (!apk.renameTo(target)) {
                        apk.copyTo(target, overwrite = true)
                        apk.delete()
                    }
                }
                println(
                    "APK $variant ${target.name}: " +
                        "${target.length()} bytes " +
                        "sha256=${sha256Hex(target)}"
                )
            }
        }
    }
    tasks.matching {
        it.name == "assemble$variantCap"
    }.configureEach { finalizedBy(renameTask) }
}

// Batch 5 point 34+37 (0.2.49): verifikasi artefak
// release di dalam build sendiri, supaya workflow
// manual yang ada (assembleRelease) otomatis gagal
// merah bila artefak tidak layak rilis, tanpa edit
// workflow: apksigner verify lolos, sertifikat BUKAN
// debug, zipalign lolos, versionCode/Name cocok,
// ABI terbaca, tidak debuggable, ukuran + SHA256
// tiap file dicetak ke log (ukuran release terukur
// dari artefak release beneran, bukan tebakan debug).
val verifyReleaseArtifacts by tasks.registering {
    description =
        "Verifies release APK signing, alignment, version, ABI; prints size and SHA256"
    dependsOn("renameReleaseApks")
    doLast {
        val outDir = File(
            layout.buildDirectory.get().asFile,
            "outputs/apk/release"
        )
        val apks = outDir.listFiles()
            ?.filter { it.name.endsWith(".apk") }
            ?.sortedBy { it.name }
            ?: emptyList()
        if (apks.isEmpty()) {
            throw GradleException(
                "Verifikasi release gagal: tidak ada " +
                    "APK release di ${outDir.absolutePath}"
            )
        }
        val sdkDir = listOf(
            System.getenv("ANDROID_HOME"),
            System.getenv("ANDROID_SDK_ROOT")
        ).firstOrNull { !it.isNullOrBlank() }
            ?.let { File(it) }
            ?: File(
                System.getProperty("user.home"),
                "Android/Sdk"
            )
        val buildTools = File(sdkDir, "build-tools")
            .listFiles()
            ?.filter { it.isDirectory }
            ?.maxByOrNull { it.name }
            ?: throw GradleException(
                "Verifikasi release gagal: build-tools " +
                    "tidak ditemukan di $sdkDir"
            )
        fun tool(name: String): File {
            val f = File(buildTools, name)
            if (!f.exists()) {
                throw GradleException(
                    "Verifikasi release gagal: $name " +
                        "tidak ada di $buildTools"
                )
            }
            return f
        }
        fun runTool(
            vararg command: String
        ): Pair<Int, String> {
            val process = ProcessBuilder(*command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream
                .bufferedReader().readText()
            val exit = process.waitFor()
            return exit to output
        }
        for (apk in apks) {
            val (signExit, signOut) = runTool(
                tool("apksigner").absolutePath,
                "verify", "--verbose",
                "--print-certs", apk.absolutePath
            )
            if (signExit != 0) {
                throw GradleException(
                    "Verifikasi release gagal: " +
                        "apksigner menolak ${apk.name}\n" +
                        signOut
                )
            }
            if (signOut.contains(
                    "Android Debug", ignoreCase = true
                )
            ) {
                throw GradleException(
                    "Verifikasi release gagal: " +
                        "${apk.name} ditandatangani " +
                        "sertifikat DEBUG, bukan rilis"
                )
            }
            val (alignExit, alignOut) = runTool(
                tool("zipalign").absolutePath,
                "-c", "-p", "4", apk.absolutePath
            )
            if (alignExit != 0) {
                throw GradleException(
                    "Verifikasi release gagal: " +
                        "zipalign menolak ${apk.name}\n" +
                        alignOut
                )
            }
            val (badgeExit, badgeOut) = runTool(
                tool("aapt").absolutePath,
                "dump", "badging", apk.absolutePath
            )
            if (badgeExit != 0) {
                throw GradleException(
                    "Verifikasi release gagal: aapt " +
                        "tidak bisa membaca ${apk.name}\n" +
                        badgeOut
                )
            }
            if (badgeOut.contains(
                    "application-debuggable"
                )
            ) {
                throw GradleException(
                    "Verifikasi release gagal: " +
                        "${apk.name} debuggable"
                )
            }
            val versionOk = badgeOut.contains(
                "versionCode='$appVersionCodeForApk'"
            ) && badgeOut.contains(
                "versionName='$appVersionNameForApk'"
            )
            if (!versionOk) {
                throw GradleException(
                    "Verifikasi release gagal: versi " +
                        "${apk.name} tidak cocok " +
                        "$appVersionNameForApk/" +
                        "$appVersionCodeForApk\n" +
                        badgeOut.lineSequence()
                            .firstOrNull().orEmpty()
                )
            }
            val nativeLine = badgeOut.lineSequence()
                .firstOrNull {
                    it.startsWith("native-code:")
                } ?: ""
            println(
                "RELEASE TERverifikasi ${apk.name}: " +
                    "${apk.length()} bytes " +
                    "sha256=${sha256Hex(apk)} " +
                    nativeLine
            )
        }
    }
}
tasks.matching { it.name == "assembleRelease" }
    .configureEach {
        finalizedBy(verifyReleaseArtifacts)
    }

// Batch 5 point 41: lintDebug ikut jalan di CI lewat
// task test yang sudah dipanggil workflow.
tasks.matching { it.name == "testDebugUnitTest" }
    .configureEach { dependsOn("lintDebug") }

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
            .filter { it.isFile && (it.name.endsWith(".png.b64") || it.name.endsWith(".mp3.b64") || it.name.endsWith(".jpg.b64") || it.name.endsWith(".webp.b64")) }
            // Diet v0.3.5: ikon launcher PNG -> WebP lossless
            // (piksel identik terverifikasi). Bila .webp.b64
            // sepasang ada, .png.b64 lama dilewati supaya tidak
            // ada resource dobel; file PNG lama tetap di repo
            // sebagai sumber asli, tidak masuk APK.
            // Diet v0.3.23: launcher mdpi/hdpi/xhdpi
            // dilewati; Android menskala xxhdpi/xxxhdpi
            // ke bawah, tampilan sama, hemat terukur.
            // Diet v0.3.39: ikon launcher xxhdpi/xxxhdpi
            // WebP lossless -> WebP kualitas 80 (hemat
            // 55.386 byte mentah, zoom nyaris identik) +
            // audio Connected/Disconnected cewek/cowok
            // 70-77 kbps -> 48 kbps mono (hemat 12.851
            // byte, durasi sama). Logo tidak disentuh.
            .filter {
                !(it.parentFile.name in setOf(
                    "mipmap-mdpi", "mipmap-hdpi",
                    "mipmap-xhdpi"
                ) && it.name.endsWith(".webp.b64"))
            }
            .filter {
                !it.name.endsWith(".png.b64") ||
                    !File(
                        it.parentFile,
                        it.name.removeSuffix(".png.b64") + ".webp.b64"
                    ).exists()
            }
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
                // Diet v0.2.54: logo PNG -> WebP lossless
                // (piksel sama persis, -78.754 byte di APK).
                // Magic RIFF....WEBP dicek jujur.
                val isWebp = relative.endsWith(".webp") &&
                    bytes.size > 12 &&
                    bytes[0] == 0x52.toByte() &&
                    bytes[1] == 0x49.toByte() &&
                    bytes[2] == 0x46.toByte() &&
                    bytes[3] == 0x46.toByte() &&
                    bytes[8] == 0x57.toByte() &&
                    bytes[9] == 0x45.toByte() &&
                    bytes[10] == 0x42.toByte() &&
                    bytes[11] == 0x50.toByte()
                if (relative.endsWith(".webp") && !isWebp) {
                    throw GradleException(
                        "${b64File.path} hasil decode bukan WebP valid"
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

// sha256Hex dipakai task unduh/build di bawah (libv2ray,
// buildDnstt, buildHysteria, buildOpenVpn3).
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

// Client SlowDNS — DIBANGUN DARI SOURCE SAAT BUILD.
// 0.2.63: VayDNS (fork dnstt, COPYING = CC0 1.0 Universal,
// terverifikasi dari teks source commit terpin) menggantikan
// dnstt upstream yang hanya TXT. VayDNS punya -record-type
// txt/null dan -dnstt-compat (framing upstream, memaksa TXT),
// jadi record NULL/TXT eksplisit + fallback Otomatis bisa
// dijalankan jujur. Tidak ada biner Android resmi. Yang
// di-pin: commit source persis + toolchain Go persis (ukuran
// + SHA256 tarball). Hasil cross-compile dua ABI ditaruh
// sebagai jniLibs libdnstt.so (nama tetap, rollback = pin
// lama) di build/generated/dnsttJniLibs (di-gitignore lewat
// app/build/) supaya dipaketkan ke APK dan diekstrak
// installer ke nativeLibraryDir, tempat engine
// menjalankannya sebagai subprocess. JANGAN commit binernya.
// Dependensi Go VayDNS (flynn/noise, utls, kcp-go fork
// net2share, smux, ttlcache, logrus, x/crypto, x/net)
// berlisensi permisif dan diunduh `go build` dari module
// proxy sesuai go.mod/go.sum commit terpin itu.
val dnsttRepoUrl = "https://github.com/net2share/vaydns.git"
val dnsttCommit = "a0ff70110d5e96686ab8f4c8e1c44cd09be07a75"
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
        "Builds vaydns-client (SlowDNS, CC0) from pinned source for arm64/armv7"
    // Pin ikut jadi input: ganti commit/toolchain di file ini
    // = task jalan lagi, bukan memakai .so lama diam-diam.
    inputs.property("dnsttCommit", dnsttCommit)
    inputs.property("dnsttPatchVersion", "edns-limit-tcp-v2")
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

        // 2b. Patch lokal client terpin (0.2.91): flag
        // -edns-limit. Client terpin hardcoded OPT
        // EDNS class 4096 tanpa flag; profil referensi
        // memakai ednsLimit 0 (tanpa OPT). Patch
        // diterapkan dari source bersih tiap build dan
        // gagal jujur kalau anchor tidak ditemukan,
        // supaya tidak diam-diam build tanpa patch.
        runBuildCommand(
            "git checkout bersih file patch dnstt",
            srcDir,
            emptyMap(),
            listOf(
                "git", "-C", srcDir.absolutePath,
                "checkout", "--quiet", "--",
                "client/dns.go", "client/client.go",
                "vaydns-client/main.go"
            )
        )
        fun patchDnsttFile(path: String, pairs: List<Pair<String, String>>) {
            val file = File(srcDir, path)
            var text = file.readText()
            for ((old, new) in pairs) {
                if (!text.contains(old)) {
                    throw GradleException(
                        "Patch dnstt gagal: anchor tidak ditemukan di $path: " +
                            old.take(120)
                    )
                }
                text = text.replace(old, new)
            }
            file.writeText(text)
        }
        patchDnsttFile(
            "client/dns.go",
            listOf(
                "\t// maxNumLabels is the maximum number of data labels (0 = unlimited).\n\tmaxNumLabels int" to
                    "\t// maxNumLabels is the maximum number of data labels (0 = unlimited).\n\tmaxNumLabels int\n\t// ednsLimit is the EDNS UDP payload size; 0 = no OPT record.\n\tednsLimit int",
                "func NewDNSPacketConn(transport net.PacketConn, addr net.Addr, domain dns.Name, rateLimiter *RateLimiter, maxQnameLen int, maxNumLabels int, wireConfig turbotunnel.WireConfig, forgedStats *ForgedStats, rrType uint16, queueSize int, overflowMode turbotunnel.QueueOverflowMode) *DNSPacketConn {" to
                    "func NewDNSPacketConn(transport net.PacketConn, addr net.Addr, domain dns.Name, rateLimiter *RateLimiter, maxQnameLen int, maxNumLabels int, ednsLimit int, wireConfig turbotunnel.WireConfig, forgedStats *ForgedStats, rrType uint16, queueSize int, overflowMode turbotunnel.QueueOverflowMode) *DNSPacketConn {",
                "\t\tmaxQnameLen:     maxQnameLen,\n\t\tmaxNumLabels:    maxNumLabels," to
                    "\t\tmaxQnameLen:     maxQnameLen,\n\t\tmaxNumLabels:    maxNumLabels,\n\t\tednsLimit:       ednsLimit,",
                "\t\t// EDNS(0)\n\t\tAdditional: []dns.RR{\n\t\t\t{\n\t\t\t\tName:  dns.Name{},\n\t\t\t\tType:  dns.RRTypeOPT,\n\t\t\t\tClass: 4096, // requester's UDP payload size\n\t\t\t\tTTL:   0,    // extended RCODE and flags\n\t\t\t\tData:  []byte{},\n\t\t\t},\n\t\t},\n\t}" to
                    "\t}\n\tif c.ednsLimit > 0 {\n\t\t// EDNS(0) requester's UDP payload size.\n\t\tquery.Additional = []dns.RR{\n\t\t\t{\n\t\t\t\tName:  dns.Name{},\n\t\t\t\tType:  dns.RRTypeOPT,\n\t\t\t\tClass: uint16(c.ednsLimit),\n\t\t\t\tTTL:   0,\n\t\t\t\tData:  []byte{},\n\t\t\t},\n\t\t}\n\t}"
            )
        )
        patchDnsttFile(
            "client/client.go",
            listOf(
                "\t// RecordType selects the DNS record type for downstream data." to
                    "\t// EDNSLimit is the EDNS UDP payload size (0 = default 4096, negative = no OPT record).\n\tEDNSLimit int\n\n\t// RecordType selects the DNS record type for downstream data.",
                "// effectiveMaxQnameLen returns the max QNAME length, applying dnstt defaults." to
                    "// effectiveEDNSLimit returns the EDNS UDP payload size (0 = no OPT).\nfunc (ts *TunnelServer) effectiveEDNSLimit() int {\n\tif ts.EDNSLimit < 0 {\n\t\treturn 0\n\t}\n\tif ts.EDNSLimit == 0 {\n\t\treturn 4096\n\t}\n\tif ts.EDNSLimit > 65535 {\n\t\treturn 65535\n\t}\n\treturn ts.EDNSLimit\n}\n\n// effectiveMaxQnameLen returns the max QNAME length, applying dnstt defaults.",
                "t.dnsPacketConn = NewDNSPacketConn(t.resolverConn, t.remoteAddr, domain, rateLimiter, maxQnameLen, t.TunnelServer.MaxNumLabels, t.wireConfig, t.forgedStats, rrType, t.effectivePacketQueueSize(), t.effectiveQueueOverflowMode())" to
                    "t.dnsPacketConn = NewDNSPacketConn(t.resolverConn, t.remoteAddr, domain, rateLimiter, maxQnameLen, t.TunnelServer.MaxNumLabels, t.TunnelServer.effectiveEDNSLimit(), t.wireConfig, t.forgedStats, rrType, t.effectivePacketQueueSize(), t.effectiveQueueOverflowMode())",
                // 0.3.1 DNS TCP polos: ResolverTypeTCP,
                // length-prefix sama DoT tanpa TLS.
                "\tResolverTypeDOH ResolverType = \"doh\"" to
                    "\tResolverTypeDOH ResolverType = \"doh\"\n\tResolverTypeTCP ResolverType = \"tcp\"",
                "case ResolverTypeUDP, ResolverTypeDOT, ResolverTypeDOH:" to
                    "case ResolverTypeUDP, ResolverTypeDOT, ResolverTypeDOH, ResolverTypeTCP:",
                "\tcase ResolverTypeDOT:" to
                    "\tcase ResolverTypeDOT, ResolverTypeTCP:",
                "\t\tvar dialTLSContext func(ctx context.Context, network, addr string) (net.Conn, error)" to
                    "\t\tvar dialTLSContext func(ctx context.Context, network, addr string) (net.Conn, error)\n\t\tif r.ResolverType == ResolverTypeTCP {\n\t\t\tdialTLSContext = func(ctx context.Context, network, addr string) (net.Conn, error) {\n\t\t\t\tvar d net.Dialer\n\t\t\t\treturn d.DialContext(ctx, network, addr)\n\t\t\t}\n\t\t} else if false {\n\t\t} else"
            )
        )
        patchDnsttFile(
            "vaydns-client/main.go",
            listOf(
                "\tvar queueOverflowStr string" to
                    "\tvar queueOverflowStr string\n\tvar ednsLimit int",
                "flag.StringVar(&queueOverflowStr, \"queue-overflow\", string(turbotunnel.DefaultQueueOverflowMode), \"queue overflow behavior: drop or block\")" to
                    "flag.StringVar(&queueOverflowStr, \"queue-overflow\", string(turbotunnel.DefaultQueueOverflowMode), \"queue overflow behavior: drop or block\")\n\tflag.IntVar(&ednsLimit, \"edns-limit\", 4096, \"EDNS UDP payload size (0 = no OPT record)\")",
                "\tqueueOverflowMode, err := turbotunnel.ParseQueueOverflowMode(queueOverflowStr)" to
                    "\tif ednsLimit < 0 || ednsLimit > 65535 {\n\t\tfmt.Fprintf(os.Stderr, \"-edns-limit (%d) must be between 0 and 65535\\n\", ednsLimit)\n\t\tos.Exit(1)\n\t}\n\tqueueOverflowMode, err := turbotunnel.ParseQueueOverflowMode(queueOverflowStr)",
                "\tts.RecordType = recordTypeStr" to
                    "\tts.RecordType = recordTypeStr\n\tif ednsLimit == 0 {\n\t\tts.EDNSLimit = -1\n\t} else {\n\t\tts.EDNSLimit = ednsLimit\n\t}",
                "log.Infof(\"transport config: queue-size=%d kcp-window-size=%d queue-overflow=%s\", queueSize, kcpWindowSize, queueOverflowMode)" to
                    "log.Infof(\"transport config: queue-size=%d kcp-window-size=%d queue-overflow=%s edns-limit=%d\", queueSize, kcpWindowSize, queueOverflowMode, ednsLimit)",
                "\tvar udpAddr string" to
                    "\tvar udpAddr string\n\tvar tcpAddr string",
                "flag.StringVar(&udpAddr, \"udp\", \"\", \"address of UDP DNS resolver\")" to
                    "flag.StringVar(&udpAddr, \"udp\", \"\", \"address of UDP DNS resolver\")\n\tflag.StringVar(&tcpAddr, \"tcp\", \"\", \"address of TCP DNS resolver\")",
                "\tif udpAddr != \"\" {\n\t\tresolverType = client.ResolverTypeUDP\n\t\tresolverAddr = udpAddr\n\t\ttransportCount++\n\t}" to
                    "\tif udpAddr != \"\" {\n\t\tresolverType = client.ResolverTypeUDP\n\t\tresolverAddr = udpAddr\n\t\ttransportCount++\n\t}\n\tif tcpAddr != \"\" {\n\t\tresolverType = client.ResolverTypeTCP\n\t\tresolverAddr = tcpAddr\n\t\ttransportCount++\n\t}"
            )
        )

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
                "go build vaydns-client android/$goArch",
                srcDir,
                environment,
                listOf(
                    goBinary.absolutePath, "build",
                    "-trimpath", "-ldflags=-s -w",
                    "-o", outFile.absolutePath,
                    "./vaydns-client"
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

// Client Hysteria2 — DIBANGUN DARI SOURCE SAAT BUILD
// (0.3.12). Sebelumnya biner resmi v2.14.0 diunduh, tapi
// build resmi memakai clang android29 (hyperbole.py
// upstream), jadi binernya menuntut simbol
// android_get_device_api_level@LIBC_Q (API 29) dan gagal
// jalan di Android 9: "CANNOT LINK EXECUTABLE" terbukti di
// HP conk 2026-12-28. Sekarang source yang sama persis
// (tag app/v2.14.0, commit terpin di bawah, MIT) dibangun
// sendiri dengan clang NDK API 24 (minSdk 24), pola yang
// sama dengan buildDnstt yang terbukti jalan di Android 9.
// Hasilnya libhysteria.so per ABI di
// build/generated/hysteriaJniLibs. JANGAN commit binernya.
val hysteriaRepoUrl = "https://github.com/HyNetworks/hysteria.git"
val hysteriaCommit = "c2b181e0b0e72b077e4b0b7297735af14d1f9929"
val hysteriaVersion = "v2.14.0"
val hysteriaWorkDir = File(layout.buildDirectory.get().asFile, "hysteria-work")
val hysteriaJniLibsDir =
    File(layout.buildDirectory.get().asFile, "generated/hysteriaJniLibs")
val hysteriaArm64File = File(hysteriaJniLibsDir, "arm64-v8a/libhysteria.so")
val hysteriaArmv7File = File(hysteriaJniLibsDir, "armeabi-v7a/libhysteria.so")

val buildHysteria by tasks.registering {
    description =
        "Builds Hysteria v2.14.0 client from pinned source for arm64/armv7 (API 24)"
    inputs.property("hysteriaCommit", hysteriaCommit)
    inputs.property("goVersion", goVersion)
    inputs.property("goTarballSha256", goTarballSha256)
    outputs.files(hysteriaArm64File, hysteriaArmv7File)
    outputs.upToDateWhen {
        hysteriaArm64File.exists() && hysteriaArm64File.length() > 0 &&
            hysteriaArmv7File.exists() && hysteriaArmv7File.length() > 0
    }
    doLast {
        hysteriaWorkDir.mkdirs()
        hysteriaArm64File.parentFile.mkdirs()
        hysteriaArmv7File.parentFile.mkdirs()

        // 1. Toolchain Go terpin yang sama dengan buildDnstt
        // (tarball + pin ukuran/SHA256 yang sama).
        val goTarball = File(hysteriaWorkDir, goTarballName)
        val tarballOk = goTarball.exists() &&
            goTarball.length() == goTarballSize &&
            sha256Hex(goTarball) == goTarballSha256
        if (!tarballOk) {
            val tmpFile = File(hysteriaWorkDir, "$goTarballName.download")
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
        val goBinary = File(hysteriaWorkDir, "go/bin/go")
        if (!goBinary.exists()) {
            File(hysteriaWorkDir, "go").deleteRecursively()
            runBuildCommand(
                "Ekstrak toolchain Go (hysteria)",
                hysteriaWorkDir,
                emptyMap(),
                listOf("tar", "-xzf", goTarball.absolutePath, "-C", hysteriaWorkDir.absolutePath)
            )
        }
        if (!goBinary.exists()) {
            throw GradleException(
                "Toolchain Go tidak ada sesudah ekstrak: ${goBinary.absolutePath}"
            )
        }

        // 2. Source hysteria terpin: clone sekali, checkout
        // commit pin, verifikasi HEAD persis pin itu.
        val srcDir = File(hysteriaWorkDir, "hysteria-src")
        fun gitHead(): String = runBuildCommand(
            "git rev-parse HEAD hysteria",
            srcDir,
            emptyMap(),
            listOf("git", "-C", srcDir.absolutePath, "rev-parse", "HEAD")
        ).trim()
        if (File(srcDir, ".git").exists()) {
            if (gitHead() != hysteriaCommit) {
                runBuildCommand(
                    "git fetch hysteria",
                    srcDir,
                    emptyMap(),
                    listOf("git", "-C", srcDir.absolutePath, "fetch", "--quiet", "origin")
                )
                runBuildCommand(
                    "git checkout hysteria terpin",
                    srcDir,
                    emptyMap(),
                    listOf(
                        "git", "-C", srcDir.absolutePath,
                        "checkout", "--quiet", hysteriaCommit
                    )
                )
            }
        } else {
            srcDir.deleteRecursively()
            runBuildCommand(
                "git clone hysteria",
                hysteriaWorkDir,
                emptyMap(),
                listOf("git", "clone", "--quiet", hysteriaRepoUrl, srcDir.absolutePath)
            )
            runBuildCommand(
                "git checkout hysteria terpin",
                srcDir,
                emptyMap(),
                listOf(
                    "git", "-C", srcDir.absolutePath,
                    "checkout", "--quiet", hysteriaCommit
                )
            )
        }
        val head = gitHead()
        if (head != hysteriaCommit) {
            throw GradleException(
                "Source hysteria HEAD $head != commit terpin $hysteriaCommit — " +
                    "berhenti, jangan build source yang tidak terpin."
            )
        }

        // 3. Cross-compile dua ABI dengan clang NDK API 24
        // (minSdk 24) — BUKAN android29 seperti build resmi.
        // ldflags versi mengikuti hyperbole.py upstream,
        // termasuk -checklinkname=0 yang wajib di Android.
        val goPathDir = File(hysteriaWorkDir, "gopath")
        val goCacheDir = File(hysteriaWorkDir, "gocache")
        val cmdPkg = "github.com/apernet/hysteria/app/v2/cmd"
        val builds = listOf(
            Triple("arm64", "aarch64-linux-android24-clang", hysteriaArm64File),
            Triple("arm", "armv7a-linux-androideabi24-clang", hysteriaArmv7File)
        )
        for ((goArch, clangName, outFile) in builds) {
            val clang = findNdkClang(clangName)
            val appArch = if (goArch == "arm") "armv7" else goArch
            val ldflags = listOf(
                "-s", "-w", "-checklinkname=0",
                "-X", "$cmdPkg.appVersion=$hysteriaVersion",
                "-X", "$cmdPkg.appType=release",
                "-X", "$cmdPkg.appCommit=$hysteriaCommit",
                "-X", "$cmdPkg.appPlatform=android",
                "-X", "$cmdPkg.appArch=$appArch",
                "-X", "$cmdPkg.libVersion=$hysteriaVersion"
            ).joinToString(" ")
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
                "go build hysteria android/$goArch",
                srcDir,
                environment,
                listOf(
                    goBinary.absolutePath, "build",
                    "-trimpath", "-ldflags=$ldflags",
                    "-o", outFile.absolutePath,
                    "./app"
                )
            )
            if (!outFile.exists() || outFile.length() == 0L) {
                throw GradleException(
                    "go build hysteria android/$goArch tidak menghasilkan ${outFile.absolutePath}"
                )
            }
            outFile.setExecutable(true, false)
            println(
                "libhysteria.so android/$goArch: ${outFile.length()} bytes " +
                    "(${outFile.absolutePath})"
            )
        }
    }
}

// Engine OpenVPN native — DIBANGUN DARI SOURCE SAAT BUILD.
// OpenVPN3 release/3.11.8 (commit 4f3bdef7…, dual-license
// AGPL-3.0-only OR MPL-2.0; Luwaklieuk memilih MPL-2.0)
// + Asio 1.32.0 (Boost-1.0) + OpenSSL 3.5.10 LTS
// (Apache-2.0, statis per ABI) + LZ4 1.11.1 (BSD-2-Clause). Empat tarball
// diunduh dengan pin URL + ukuran + SHA256 penuh (pola
// buildHysteria/buildDnstt), diekstrak, lalu CMake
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
        "openssl-3.5.10.tar.gz",
        "https://github.com/openssl/openssl/releases/download/openssl-3.5.10/openssl-3.5.10.tar.gz",
        "53337293",
        "809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03",
        "openssl-3.5.10",
        "Configure"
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
        "Builds libopenvpn3.so (OpenVPN3 3.11.8 MPL-2.0 + Asio/OpenSSL/LZ4) from pinned source for arm64/armv7"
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
            // OpenSSL statis per ABI (API 24). Configure
            // android-arm64/android-arm butuh ANDROID_NDK_ROOT
            // + toolchain bin di PATH. no-legacy: cipher
            // BF-CBC/CAST5/RC2 tetap ditolak preflight jujur.
            val sslPrefix = File(openVpnWorkDir, "openssl-$abi")
            val sslLib = File(sslPrefix, "lib/libssl.a")
            val sslCrypto = File(sslPrefix, "lib/libcrypto.a")
            if (!sslLib.exists() || !sslCrypto.exists()) {
                val sslSrc = File(srcRoot, "openssl-3.5.10")
                val sslBuild = File(openVpnWorkDir, "openssl-build-$abi")
                sslBuild.deleteRecursively(); sslBuild.mkdirs()
                val target = if (abi == "arm64-v8a") {
                    "android-arm64"
                } else {
                    "android-arm"
                }
                val toolchainBin = clang.parentFile
                val sslEnv = mapOf(
                    "ANDROID_NDK_ROOT" to ndkDir.absolutePath,
                    "PATH" to toolchainBin.absolutePath + ":" +
                        (System.getenv("PATH") ?: "")
                )
                runBuildCommand(
                    "OpenSSL Configure $abi",
                    sslBuild,
                    sslEnv,
                    listOf(
                        "perl",
                        File(sslSrc, "Configure").absolutePath,
                        target,
                        "-D__ANDROID_API__=24",
                        "--prefix=" + sslPrefix.absolutePath,
                        "--openssldir=" + sslPrefix.absolutePath,
                        "no-shared", "no-tests", "no-apps",
                        "no-docs", "no-legacy", "no-module",
                        "no-dso", "no-engine", "-Os"
                    )
                )
                runBuildCommand(
                    "OpenSSL build $abi",
                    sslBuild,
                    sslEnv,
                    listOf("make", "-j4", "build_libs")
                )
                runBuildCommand(
                    "OpenSSL install $abi",
                    sslBuild,
                    sslEnv,
                    listOf("make", "install_dev")
                )
            }
            if (!sslLib.exists() || !sslCrypto.exists()) {
                throw GradleException(
                    "Build OpenSSL $abi tidak menghasilkan " +
                        "libssl.a/libcrypto.a di " +
                        sslPrefix.absolutePath
                )
            }
            println(
                "OpenSSL $abi: libssl.a " + sslLib.length() +
                    " bytes, libcrypto.a " + sslCrypto.length() +
                    " bytes"
            )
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
                    "-DOPENSSL_DIR=${sslPrefix.absolutePath}",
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
        decodeLogoResources, downloadLibV2ray, buildHysteria,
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


// Diet v0.3.28: packaging.resources.excludes terbukti tidak
// membuang aset AAR (geoip-only masih masuk APK v0.3.27),
// jadi file tak terpakai itu dihapus dari output mergeAssets.
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
    .configureEach {
        doLast {
            outputs.files.asFileTree
                .matching { include("**/geoip-only-cn-private.dat") }
                .forEach { it.delete() }
        }
    }

// merge*JniLibFolders membaca sourceSets jniLibs (termasuk dir
// generated Hysteria + dnstt + OpenVPN) — pastikan unduhan/build selesai
// sebelum merge, jangan hanya mengandalkan preBuild.
tasks.matching { it.name.contains("JniLibFolders") }
    .configureEach { dependsOn(buildHysteria, buildDnstt, buildOpenVpn3) }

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

// Diagnostik CI (0.2.66): log Actions tidak terbaca dari
// luar, jadi kegagalan build dicetak sebagai annotation
// GitHub (::error::) supaya sebab merah terbaca apa
// adanya, bukan ditebak. Tidak mengubah hasil build.
val ciErrorLines = mutableListOf<String>()
logging.addStandardErrorListener { line ->
    val text = line.toString()
    if ((".kt:" in text || "error" in text.lowercase()) &&
        ciErrorLines.size < 12
    ) {
        ciErrorLines += text.trim()
    }
}
logging.addStandardOutputListener { line ->
    val text = line.toString()
    if ((".kt:" in text || "error" in text.lowercase()) &&
        ciErrorLines.size < 12
    ) {
        ciErrorLines += text.trim()
    }
}
gradle.buildFinished {
    // Hasil unit test gagal dibaca dari XML supaya nama
    // test + sebabnya jadi annotation, bukan tebakan.
    runCatching {
        val resultsDir = File(
            layout.buildDirectory.get().asFile,
            "test-results/testDebugUnitTest"
        )
        val failures = mutableListOf<String>()
        resultsDir.listFiles()
            ?.filter { it.name.endsWith(".xml") }
            ?.forEach { xml ->
                val text = xml.readText()
                Regex(
                    "<testcase name=\"([^\"]+)\" " +
                        "classname=\"([^\"]+)\"[\\s\\S]*?" +
                        "<failure message=\"([^\"]*)\""
                ).findAll(text).forEach { m ->
                    failures += m.groupValues[2] + "." +
                        m.groupValues[1] + ": " +
                        m.groupValues[3]
                }
            }
        if (failures.isNotEmpty()) {
            val text = failures.take(6)
                .joinToString(" | ")
                .replace("%", "%25")
                .replace("\n", "%0A")
                .replace("\r", "%0D")
                .take(1500)
            println("::error::TESTFAIL $text")
        }
    }
    if (ciErrorLines.isNotEmpty()) {
        val text = ciErrorLines.joinToString(" | ")
            .replace("%", "%25")
            .replace("\n", "%0A")
            .replace("\r", "%0D")
            .take(1500)
        println("::error::KOTLINERR $text")
    }
    val failure = this.failure
    if (failure != null) {
        var cause: Throwable? = failure
        val parts = mutableListOf<String>()
        while (cause != null && parts.size < 4) {
            parts += cause.javaClass.simpleName + ": " +
                (cause.message ?: "")
            cause = cause.cause
        }
        val text = parts.joinToString(" <- ")
            .replace("%", "%25")
            .replace("\n", "%0A")
            .replace("\r", "%0D")
            .take(1500)
        println("::error::BUILDFAIL $text")
    }
}
