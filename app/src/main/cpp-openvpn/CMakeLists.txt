# Engine OpenVPN native Luwaklieuk (0.1.20) — libopenvpn3.so.
#
# Dibangun task Gradle buildOpenVpn3 (app/build.gradle.kts)
# dari source terpin yang diunduh saat build (biner + source
# hasil unduhan TIDAK di-commit):
#   OpenVPN3 release/3.11.8 (commit 4f3bdef7…, lisensi dipilih
#     MPL-2.0 dari dual AGPL-3.0-only OR MPL-2.0)
#   Asio 1.32.0 (Boost-1.0, header-only, ASIO_STANDALONE)
#   mbedTLS 3.6.8 (Apache-2.0 dipilih dari dual Apache/GPL)
#   LZ4 1.11.1 (BSD-2-Clause untuk lib)
# Path source diteruskan Gradle lewat -DOVPN3_DIR/-DASIO_DIR/
# -DMBEDTLS_DIR/-DLZ4_DIR (akar hasil ekstrak tarball).
# Wrapper ini adaptasi spike 2026-12-14 yang terbukti compile
# + link kedua ABI (arm64-v8a, armeabi-v7a, API 24, c++_static,
# MinSizeRel). Upstream OpenVPN3 tidak menyediakan target
# static ovpncli untuk Android (client/ hanya SWIG Python,
# test/ovpncli executable), jadi target ovpncli dirakit di
# sini dari client/ovpncli.cpp + data_epoch.cpp.
# Kode ics-openvpn (GPL) TIDAK dipakai dan TIDAK disalin;
# glue JNI (openvpn_jni.cpp) tulisan sendiri.
cmake_minimum_required(VERSION 3.16)
project(luwakopenvpn C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Sembunyikan simbol internal (mbedtls/LZ4/OpenVPN3) dari .so;
# hanya fungsi JNI (JNIEXPORT) yang diekspor. Berlaku juga
# untuk subdirektori mbedtls/lz4 yang ditambahkan di bawah.
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

foreach(var OVPN3_DIR ASIO_DIR MBEDTLS_DIR LZ4_DIR)
  if(NOT DEFINED ${var} OR NOT EXISTS "${${var}}")
    message(FATAL_ERROR
      "${var} tidak terisi/tidak ada ('${${var}}') — build lewat "
      "task Gradle buildOpenVpn3 yang mengunduh source terpin, "
      "atau teruskan -D${var}=<akar source> manual.")
  endif()
endforeach()

# mbedTLS: hanya library, tanpa program/test. FATAL_WARNINGS
# mati supaya warning compiler baru tidak menggagalkan build
# source terpin yang tidak kita ubah.
set(ENABLE_PROGRAMS OFF CACHE BOOL "" FORCE)
set(ENABLE_TESTING OFF CACHE BOOL "" FORCE)
set(MBEDTLS_FATAL_WARNINGS OFF CACHE BOOL "" FORCE)
add_subdirectory(${MBEDTLS_DIR} mbedtls-build EXCLUDE_FROM_ALL)

# LZ4: hanya library statis, tanpa CLI (program LZ4 berlisensi
# GPL-2.0 dan memang tidak dibangun).
set(LZ4_BUILD_CLI OFF CACHE BOOL "" FORCE)
set(LZ4_BUILD_LEGACY_LZ4C OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
add_subdirectory(${LZ4_DIR}/build/cmake lz4-build EXCLUDE_FROM_ALL)

# Preset visibility di atas ternyata tidak menembus target
# mbedtls/lz4 (simbol LZ4_* masih terekspos di .so hasil
# compile lokal 0.1.20) — paksa hidden per target deps.
foreach(dep mbedtls mbedx509 mbedcrypto lz4_static)
  target_compile_options(${dep} PRIVATE -fvisibility=hidden)
endforeach()

# mbedTLS 3.6.8 menolak handshake klien yang memverifikasi
# sertifikat tanpa expected hostname (MBEDTLS_ERR_SSL_
# CERTIFICATE_VERIFICATION_WITHOUT_HOSTNAME, bukti HP
# 2026-12-28). OpenVPN3 3.11.8 membuat sesi SSL lewat
# protostack ssl() TANPA hostname (sslctx.hpp: hostname
# nullptr, mbedtls_ssl_set_hostname tidak pernah dipanggil
# untuk jalur OpenVPN), jadi tanpa opsi ini SETIAP profil
# ber-CA gagal sebelum auth — verify-x509-name di profil
# tidak mengubahnya karena itu cek CN di verify callback
# OpenVPN3, bukan hostname mbedTLS.
# Opsi ini HANYA melewatkan cek hostname/SAN gaya web yang
# memang tidak pernah dilakukan OpenVPN; verifikasi rantai
# CA profil tetap wajib (VERIFY_REQUIRED) dan cek
# verify-x509-name/tls-remote/remote-cert-tls dari profil
# tetap ditegakkan verify callback OpenVPN3. Nama
# sertifikat TIDAK ditebak dari remote (CN server OpenVPN
# sering beda dari host remote, mis. wildcard/acak).
# Setara perbaikan upstream OpenVPN 2.6.14
# (mbedtls_ssl_set_hostname(NULL) untuk jalur ini).
target_compile_definitions(mbedtls PRIVATE
  MBEDTLS_SSL_CLI_ALLOW_WEAK_CERTIFICATE_VERIFICATION_WITHOUT_HOSTNAME)

# Core client OpenVPN3. HAVE_LZ4 = kompresi LZ4 jalan;
# LZO sengaja TIDAK dibangun (lzo2 GPL-2.0, konflik jalur
# MPL-2.0) — profil comp-lzo ditolak jujur di preflight
# Kotlin sebelum sampai sini. USE_MBEDTLS: BF-CBC tidak ada
# di mbedTLS, profil cipher BF-CBC juga ditolak preflight.
add_library(ovpncli STATIC
  ${OVPN3_DIR}/client/ovpncli.cpp
  ${OVPN3_DIR}/openvpn/crypto/data_epoch.cpp)
target_include_directories(ovpncli PUBLIC
  ${OVPN3_DIR}
  ${OVPN3_DIR}/client
  ${ASIO_DIR}/asio/include)
target_compile_definitions(ovpncli PUBLIC
  ASIO_STANDALONE
  USE_ASIO
  HAVE_LZ4
  USE_MBEDTLS
  OPENVPN_CORE_GIT_VERSION="release/3.11.8")
target_compile_options(ovpncli PRIVATE
  -Wall -Wno-unused-parameter
  -ffunction-sections -fdata-sections)
target_link_libraries(ovpncli PUBLIC
  mbedtls mbedx509 mbedcrypto lz4_static)

# Glue JNI Luwaklieuk. Nama output libopenvpn3.so (dimuat
# System.loadLibrary("openvpn3") di OpenVpnNative.kt).
# AGP men-strip .so jniLibs otomatis — JANGAN masukkan
# libopenvpn3.so ke keepDebugSymbols (beda dengan biner
# subprocess Hysteria/dnstt yang byte-nya harus persis).
add_library(openvpn3 SHARED openvpn_jni.cpp)
target_compile_options(openvpn3 PRIVATE
  -Wall -Wno-unused-parameter
  -ffunction-sections -fdata-sections)
target_link_libraries(openvpn3 PRIVATE ovpncli log)
# Version script: hanya simbol JNI yang diekspor. Visibility
# hidden saja tidak cukup — simbol libc++ statis (typeinfo/
# vtable weak) dari arsip prebuilt NDK tetap terekspos.
target_link_options(openvpn3 PRIVATE
  -Wl,--gc-sections
  -Wl,-z,max-page-size=16384
  -Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/openvpn3.exports)
