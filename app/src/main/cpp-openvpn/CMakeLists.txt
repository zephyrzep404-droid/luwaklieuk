# Engine OpenVPN native Luwaklieuk (0.1.20) — libopenvpn3.so.
#
# Dibangun task Gradle buildOpenVpn3 (app/build.gradle.kts)
# dari source terpin yang diunduh saat build (biner + source
# hasil unduhan TIDAK di-commit):
#   OpenVPN3 release/3.11.8 (commit 4f3bdef7…, lisensi dipilih
#     MPL-2.0 dari dual AGPL-3.0-only OR MPL-2.0)
#   Asio 1.32.0 (Boost-1.0, header-only, ASIO_STANDALONE)
#   OpenSSL 3.5.10 LTS (Apache-2.0, statis per ABI)
#   LZ4 1.11.1 (BSD-2-Clause untuk lib)
# Path source diteruskan Gradle lewat -DOVPN3_DIR/-DASIO_DIR/
# -DOPENSSL_DIR (prefix hasil install OpenSSL statis)
# /-DLZ4_DIR (akar hasil ekstrak tarball).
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

# Sembunyikan simbol internal (OpenSSL/LZ4/OpenVPN3) dari .so;
# hanya fungsi JNI (JNIEXPORT) yang diekspor. Berlaku juga
# untuk subdirektori lz4 yang ditambahkan di bawah.
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

foreach(var OVPN3_DIR ASIO_DIR OPENSSL_DIR LZ4_DIR)
  if(NOT DEFINED ${var} OR NOT EXISTS "${${var}}")
    message(FATAL_ERROR
      "${var} tidak terisi/tidak ada ('${${var}}') — build lewat "
      "task Gradle buildOpenVpn3 yang mengunduh source terpin, "
      "atau teruskan -D${var}=<akar source> manual.")
  endif()
endforeach()

# OpenSSL statis dibangun Gradle per ABI (Configure
# android-arm64/android-arm, API 24, no-shared/no-legacy)
# dan diimpor di sini. Backend TLS OpenVPN3 = OpenSSL
# (USE_OPENSSL) sejak 0.3.22, menggantikan mbedTLS yang
# data channel-nya berhenti di TUN masuk 56 B pada profil
# VPN Gate (bukti HP 2026-12-29, kontrol aplikasi resmi
# stabil). Belum terbukti sembuh sebelum tes HP.
add_library(openssl_ssl STATIC IMPORTED)
set_target_properties(openssl_ssl PROPERTIES
  IMPORTED_LOCATION ${OPENSSL_DIR}/lib/libssl.a)
add_library(openssl_crypto STATIC IMPORTED)
set_target_properties(openssl_crypto PROPERTIES
  IMPORTED_LOCATION ${OPENSSL_DIR}/lib/libcrypto.a)

# LZ4: hanya library statis, tanpa CLI (program LZ4 berlisensi
# GPL-2.0 dan memang tidak dibangun).
set(LZ4_BUILD_CLI OFF CACHE BOOL "" FORCE)
set(LZ4_BUILD_LEGACY_LZ4C OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
add_subdirectory(${LZ4_DIR}/build/cmake lz4-build EXCLUDE_FROM_ALL)

# Preset visibility di atas ternyata tidak menembus target
# lz4 (simbol LZ4_* masih terekspos di .so hasil compile
# lokal 0.1.20) — paksa hidden per target deps.
foreach(dep lz4_static)
  target_compile_options(${dep} PRIVATE -fvisibility=hidden)
endforeach()

# Core client OpenVPN3. HAVE_LZ4 = kompresi LZ4 jalan;
# LZO sengaja TIDAK dibangun (lzo2 GPL-2.0, konflik jalur
# MPL-2.0) — profil comp-lzo ditolak jujur di preflight
# Kotlin sebelum sampai sini. USE_OPENSSL tanpa legacy
# provider: BF-CBC/CAST5/RC2 tidak tersedia, profil
# cipher itu juga ditolak preflight.
add_library(ovpncli STATIC
  ${OVPN3_DIR}/client/ovpncli.cpp
  ${OVPN3_DIR}/openvpn/crypto/data_epoch.cpp)
target_include_directories(ovpncli PUBLIC
  ${OVPN3_DIR}
  ${OVPN3_DIR}/client
  ${ASIO_DIR}/asio/include
  ${OPENSSL_DIR}/include)
target_compile_definitions(ovpncli PUBLIC
  ASIO_STANDALONE
  USE_ASIO
  HAVE_LZ4
  USE_OPENSSL
  OPENVPN_CORE_GIT_VERSION="release/3.11.8")
target_compile_options(ovpncli PRIVATE
  -Wall -Wno-unused-parameter
  -ffunction-sections -fdata-sections)
target_link_libraries(ovpncli PUBLIC
  openssl_ssl openssl_crypto lz4_static dl)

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
