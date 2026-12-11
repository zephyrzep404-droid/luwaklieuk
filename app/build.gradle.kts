import java.util.Base64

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
        versionCode = 2
        versionName = "0.1.1"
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

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/jni/Android.mk")
        }
    }

    ndkVersion = "27.2.12479018"
}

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
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
