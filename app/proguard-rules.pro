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
