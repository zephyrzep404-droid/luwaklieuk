# Luwaklieuk: build hev-socks5-tunnel (vendored) sebagai shared library JNI.
# hev-jni.c mendaftarkan native method ke class Kotlin kita lewat
# PKGNAME/CLSNAME (lihat Application.mk):
#   com.luwaklieuk.tunnel.service.TProxyService
#     TProxyStartService(String, int), TProxyStopService(),
#     TProxyIsRunning(), TProxyGetStats()
# Library hasil: libhev-socks5-tunnel.so (System.loadLibrary("hev-socks5-tunnel")).
LOCAL_PATH := $(call my-dir)
include $(LOCAL_PATH)/hev-socks5-tunnel/Android.mk
