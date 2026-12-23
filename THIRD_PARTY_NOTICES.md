# Third-Party Notices — Luwaklieuk Tunnel VPN

Luwaklieuk's own code is MIT (see `LICENSE`). The APK also
contains the third-party components below. Each component
keeps its own license; this file names the exact version or
pin that enters the APK and where its corresponding source
can be checked. Pins are enforced at build time in
`app/build.gradle.kts` (URL + size + SHA256 for downloaded
binaries/tarballs); a mismatch fails the build.

## Corresponding source (MPL-2.0 / LGPL / GPL components)

- **OpenVPN3 3.11.8** — MPL-2.0 (chosen from dual
  AGPL-3.0-only OR MPL-2.0). Built at build time from the
  exact pinned tarball
  `https://github.com/OpenVPN/openvpn3/archive/refs/tags/release/3.11.8.tar.gz`
  (SHA256
  `ae9849055aabf9ac70885097c14aa7abbe00e80fc7703944fb0f7f0c5bfe425f`).
  No upstream OpenVPN3 file is modified; the only added code
  is Luwaklieuk's own JNI glue in `app/src/main/cpp-openvpn/`
  in this repository. Corresponding source = that tarball +
  that glue.
- **Xray-core (via libv2ray AAR)** — MPL-2.0. The AAR is
  AndroidLibXrayLite release **v26.12.11**,
  `https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.12.11/libv2ray.aar`
  (SHA256
  `228e169a49c44a7f49474c8eff900201c035f2e1abe16088dfeeaee491544d20`),
  downloaded at build time, unmodified. Its `go.mod` pins
  Xray-core
  `v1.260327.1-0.20261109052709-676eaf66f8f0`
  (https://github.com/XTLS/Xray-core). Corresponding source =
  the AndroidLibXrayLite v26.12.11 tag + that Xray-core pin.
- **AndroidLibXrayLite** itself — LGPL-3.0
  (https://github.com/2dust/AndroidLibXrayLite, tag v26.12.11
  as above).
- **REALITY** (`github.com/xtls/reality`, inside Xray-core) —
  MPL-2.0, https://github.com/XTLS/REALITY; exact version is
  the one pinned in Xray-core's `go.mod` at the pin above.
- **Geo data** (`geoip.dat`, `geosite.dat`,
  `geoip-only-cn-private.dat`, inside the AAR assets) —
  bundled by AndroidLibXrayLite from
  Loyalsoldier/v2ray-rules-dat and Loyalsoldier/geoip
  (GPL-3.0; includes GeoLite2 data created by MaxMind,
  available from https://www.maxmind.com). The exact files
  are the ones inside the pinned AAR above.

## Native engines and libraries

| Component | Version / pin | License | Source |
|---|---|---|---|
| Asio | 1.32.0 (`asio-1-32-0.tar.gz`, SHA256 `f1b94b80eeb00bb63a3c8cef5047d4e409df4d8a3fe502305976965827d95672`) | Boost Software License 1.0 | https://github.com/chriskohlhoff/asio |
| mbedTLS | 3.6.8 (SHA256 `bc54b818e87f49c0b3281dd85d24adaede0e63b4e822e3fbd49c005a38b9595b`) | Apache-2.0 (chosen from dual Apache-2.0 OR GPL-2.0-or-later) | https://github.com/Mbed-TLS/mbedtls |
| LZ4 (library only, CLI not built) | 1.11.1 (SHA256 `683fed08a844ad012196381e40badf80c0bbe4962959761416d41c9e67d77ec7`) | BSD-2-Clause | https://github.com/lz4/lz4 |
| Hysteria client | v2.14.0 official binary, SHA256-pinned per ABI in `app/build.gradle.kts` | MIT | https://github.com/HyNetworks/hysteria |
| VayDNS client (dnstt fork, SlowDNS) | commit `a0ff70110d5e96686ab8f4c8e1c44cd09be07a75`, built from source at build time | CC0 1.0 Universal | https://github.com/net2share/vaydns |
| hev-socks5-tunnel | 2.21.0, commit `74a76b9eca60f34b72f333f8664d353a0c9adf20`, vendored in `app/src/main/jni/hev-socks5-tunnel/` | MIT (copyright hev) | https://github.com/heiher/hev-socks5-tunnel |
| lwIP (inside hev) | vendored in `app/src/main/jni/hev-socks5-tunnel/third-part/lwip/` | BSD-3-Clause (Swedish Institute of Computer Science) | https://savannah.nongnu.org/projects/lwip/ |
| yaml (hev fork, inside hev) | vendored in `third-part/yaml/` | MIT (copyright hev) | https://github.com/heiher/yaml |
| hev-task-system (inside hev) | vendored in `third-part/hev-task-system/` | MIT (copyright hev) | https://github.com/heiher/hev-task-system |

The vendored hev tree keeps its upstream `LICENSE` files in
place (`hev-socks5-tunnel/LICENSE` and one per `third-part/`
component); those texts are part of this repository.

## Go modules inside the Go-built cores

The Go cores (Xray-core/libv2ray, Hysteria, VayDNS) statically
include their Go module dependencies. The full, exact module
list for each core is its upstream `go.mod`/`go.sum` at the
pin named above; the notable ones are:

- `github.com/xtls/reality` — MPL-2.0 (above).
- `golang.zx2c4.com/wireguard` (wireguard-go, Xray outbound)
  — MIT.
- VayDNS dependencies: `github.com/flynn/noise` (MIT),
  `github.com/refraction-networking/utls` (BSD-3-Clause),
  kcp-go via the `net2share/kcp-go` replace fork (MIT),
  `github.com/xtaci/smux` (MIT),
  `github.com/jellydator/ttlcache` (MIT),
  `github.com/sirupsen/logrus` (MIT),
  `golang.org/x/crypto` and `golang.org/x/net`
  (BSD-3-Clause).
- Go standard library — BSD-3-Clause (The Go Authors).

## JVM / Android libraries

| Component | Version | License |
|---|---|---|
| JSch (mwiede fork) | 0.2.18 | BSD-style JSch license (full text in https://github.com/mwiede/jsch) |
| ZXing core + ZXing Android Embedded | 4.3.0 (embedded) | Apache-2.0 |
| AndroidX core-ktx | 1.13.1 | Apache-2.0 |
| AndroidX activity-compose | 1.9.2 | Apache-2.0 |
| AndroidX lifecycle viewmodel | 2.8.5 | Apache-2.0 |
| Jetpack Compose (BOM) | 2024.09.00 | Apache-2.0 |
| Kotlin standard library | 2.0.20 | Apache-2.0 |
| kotlinx-coroutines (transitive via lifecycle/Compose) | resolved by the pins above | Apache-2.0 |

## Build-only (not in the APK)

- Go toolchain 1.26.12 (BSD-3-Clause) — builds VayDNS.
- JUnit 4.13.2 (EPL-1.0) and org.json 20240303 (JSON
  License) — unit tests only.
- Android Gradle Plugin / Gradle / NDK — build tools only.

## Honest limits

- This file names every component known to enter the APK and
  its exact pin. It is a notice, not legal advice, and it
  does not by itself prove license compliance for every
  distribution channel.
- Transitive Go modules beyond the notable ones above are
  enumerated by the upstream `go.mod` files at the pins
  named here, not re-listed one by one in this file.
