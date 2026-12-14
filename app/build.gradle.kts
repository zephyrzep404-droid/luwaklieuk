import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import org.gradle.api.GradleException

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.luwaklieuk.tunnel"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.luwaklieuk.tunnel"
        minSdk = 24
        targetSdk = 34
        versionCode = 12
        versionName = "0.1.11"

        // Hanya ABI ARM yang dipaketkan ke APK. Alasannya:
        // libv2ray.aar membawa .so Go untuk 4 ABI (~140MB total);
        // x86/x86_64 hanya dipakai emulator. Helio P dan Snapdragon
        // (syarat user) semuanya ARM — armeabi-v7a + arm64-v8a
        // sudah mencakup semua HP Android. Ini memangkas APK
        // dari ~155MB menjadi ~90MB. Kalau nanti perlu emulator
        // x86, hapus filter ini (dan terima APK yang jauh lebih
        // besar).
        ndk {
            // Kotlin DSL: abiFilters itu properti MutableSet<String>,
            // bukan fungsi — bentuk pemanggilan abiFilters(...) gagal
            // compile (run #15). Bentuk yang benar:
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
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

    signingConfigs {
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
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    // Hysteria2 memakai biner client resmi sebagai subprocess
    // (libhysteria.so di jniLibs, diunduh task downloadHysteria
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
            // Jangan strip biner Hysteria: byte yang dipaketkan
            // harus persis byte rilis resmi yang di-pin SHA256.
            keepDebugSymbols += "**/libhysteria.so"
        }
    }

    sourceSets {
        getByName("main") {
            // libhysteria.so hasil unduhan (build/generated,
            // di-gitignore lewat app/build/) — JANGAN commit
            // binernya ke repo. srcDir ini MENAMBAH, bukan
            // mengganti, jniLibs bawaan src/main/jniLibs.
            jniLibs.srcDir(
                File(layout.buildDirectory.get().asFile, "generated/hysteriaJniLibs")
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
// File biasa (bukan Provider<RegularFile> — Provider tidak punya
// .asFile langsung, harus .get().asFile).
val libV2rayFile = File(layout.projectDirectory.asFile, "build/libs/libv2ray.aar")

val downloadLibV2ray by tasks.registering {
    description = "Downloads libv2ray.aar (Xray-core v26.12.11) for the V2Ray engine"
    outputs.file(libV2rayFile)
    // Skip kalau sudah ada dengan ukuran yang benar.
    outputs.upToDateWhen {
        libV2rayFile.exists() && libV2rayFile.length() == libV2rayExpectedSize
    }
    doLast {
        val outFile = libV2rayFile
        outFile.parentFile.mkdirs()
        // URL di-import di atas — JANGAN tulis java.net.URL di sini:
        // di Gradle Kotlin DSL `java` ter-shadow (pelajaran run #5).
        val connection = URL(libV2rayUrl).openConnection()
        connection.setRequestProperty("User-Agent", "LuwaklieukTunnelVPN")
        connection.connectTimeout = 30_000
        connection.readTimeout = 300_000
        connection.getInputStream().use { input ->
            outFile.outputStream().use { output -> input.copyTo(output) }
        }
        if (outFile.length() != libV2rayExpectedSize) {
            val got = outFile.length()
            outFile.delete()
            throw GradleException(
                "libv2ray.aar size mismatch: expected $libV2rayExpectedSize bytes, got $got. " +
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
    val connection = URL("$hysteriaBaseUrl/$assetName").openConnection()
    connection.setRequestProperty("User-Agent", "LuwaklieukTunnelVPN")
    connection.connectTimeout = 30_000
    connection.readTimeout = 300_000
    connection.getInputStream().use { input ->
        tmpFile.outputStream().use { output -> input.copyTo(output) }
    }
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

// preBuild jalan sebelum semua task kompilasi — jadi AAR pasti
// sudah ada saat compileKotlin / mergeNativeLibs membutuhkannya.
tasks.named("preBuild") { dependsOn(downloadLibV2ray, downloadHysteria) }

// merge*JniLibFolders membaca sourceSets jniLibs (termasuk dir
// generated Hysteria) — pastikan unduhan selesai sebelum merge,
// jangan hanya mengandalkan preBuild.
tasks.matching { it.name.contains("JniLibFolders") }
    .configureEach { dependsOn(downloadHysteria) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.0")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.5")
    // JSch: com.jcraft:jsch:0.2.18 does NOT exist on Maven Central (404);
    // 0.2.x lives under the maintained mwiede fork, same com.jcraft.jsch API.
    implementation("com.github.mwiede:jsch:0.2.18")
    // libv2ray (Xray-core, engine V2Ray) — diunduh task downloadLibV2ray
    // di atas ke build/libs/libv2ray.aar; file() mentolerir file yang
    // belum ada saat konfigurasi, dan preBuild memastikan file itu
    // sudah terunduh sebelum kompilasi.
    implementation(files("build/libs/libv2ray.aar"))
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
