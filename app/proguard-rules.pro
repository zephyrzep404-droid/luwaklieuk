# Diet ukuran 0.1.27 — keep-rules wajib.
# JNI: nama kelas/metode native + callback dari C++ (OpenVPN3, hev).
-keep class com.luwaklieuk.tunnel.service.TProxyService { *; }
-keep class com.luwaklieuk.tunnel.core.openvpn.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
# libv2ray (gomobile): kelas go./libv2ray dipanggil lewat JNI Go.
-keep class go.** { *; }
-keep class libv2ray.** { *; }
# JSch memakai refleksi untuk cipher/kex.
-keep class com.jcraft.jsch.** { *; }
# Kotlin metadata untuk refleksi Compose/runtime.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# R8 run #50/#51: Missing class
# com.google.android.gms.internal.play_billing.* — dirujuk
# transitif oleh dependensi, app sendiri tidak memakai/
# mendeklarasikan billing. dontwarn hanya membungkam
# peringatan missing-class paket itu; minify/shrink tetap
# jalan penuh untuk semua kelas lain.
-dontwarn com.google.android.gms.internal.play_billing.**
# R8 run #50 (0.1.27 fix escape, commit 34941c0): 28 missing class,
# semuanya dependensi opsional JSch yang tidak dibundel dan tidak
# dipakai app di Android — Pageant/JNA win32, logger log4j/slf4j,
# Kerberos jgss, junixsocket. dontwarn hanya membungkam peringatan
# missing-class paket-paket itu; minify/shrink tetap jalan penuh.
-dontwarn com.sun.jna.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.ietf.jgss.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.slf4j.**

# 0.1.34 pertahanan crash startup: values()/valueOf enum
# dipakai parsing prefs/config tersimpan + restore state;
# jangan sampai R8 membuang/mengacaknya.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
# Application dipasang lewat manifest (pencatat crash).
-keep class com.luwaklieuk.tunnel.LuwakApplication { *; }
# 0.1.39: komponen manifest tidak boleh di-rename R8.
-keep class com.luwaklieuk.tunnel.MainActivity { *; }
-keep class com.luwaklieuk.tunnel.CrashActivity { *; }
-keep class com.luwaklieuk.tunnel.core.CrashLog { *; }

# 0.1.103 crash release: R8 me-rename interface+impl
# ServiceLoader coroutines (META-INF/services jadi n2.y/o2.a)
# sehingga Main dispatcher hilang dan app crash saat dibuka.
# Nama interface, impl, dan file services harus utuh.
-keep class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-keep class kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }

# Asisten digital Ganti IP (0.2.66): nama class disebut
# di manifest + res/xml/voice_interaction_service.xml,
# R8 tidak boleh mengganti namanya.
-keep class com.luwaklieuk.tunnel.service.LuwakAssistantService { *; }
-keep class com.luwaklieuk.tunnel.service.LuwakAssistantSessionService { *; }
-keep class com.luwaklieuk.tunnel.service.LuwakAssistantSession { *; }
-keep class com.luwaklieuk.tunnel.service.LuwakRecognitionService { *; }
