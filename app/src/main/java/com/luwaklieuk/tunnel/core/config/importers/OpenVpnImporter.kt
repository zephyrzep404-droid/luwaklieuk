package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn

/**
 * Profil OpenVPN (.ovpn) — fondasi config batch 1 (0.1.15),
 * engine native OpenVPN3 (MPL-2.0) sejak 0.1.20.
 *
 * Yang divalidasi jujur saat impor:
 * - ada baris `remote host [port] [proto]` pertama yang
 *   valid (host/port ringkasan diambil dari situ; remote
 *   berikutnya tetap ada di teks tersimpan);
 * - proto udp/tcp (tcp-client dsb dinormalisasi; tidak
 *   ditulis = default OpenVPN udp, dicatat);
 * - CA inline `<ca>...</ca>` wajib ada — `ca file.crt`
 *   eksternal ditolak karena file-nya tidak ikut;
 * - `dev tap` ditolak: Android VpnService hanya TUN (L3),
 *   tap (L2) tidak bisa jalan di Android tanpa root.
 *
 * Sanitasi: direktif berbahaya (script-security, up, down,
 * plugin, management, dst — lihat OpenVpn.kt) DIBUANG dari
 * teks tersimpan dan dicatat di catatan impor; tidak ada
 * yang dieksekusi. `auth-user-pass <file>` diubah jadi
 * polos: username/password tidak ada di file .ovpn dan
 * diisi user di editor (field sshUsername/sshPassword).
 */
class OpenVpnImporter : ConfigImporter {
    override val format = ConfigFormat.OPEN_VPN

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val text = bytes.decodeToString().removePrefix("\uFEFF")
        if (text.isBlank()) {
            return ImportResult.Failure(
                fileName,
                "File .ovpn kosong. Ekspor ulang profil OpenVPN-nya, " +
                    "atau paste isinya manual di editor OpenVPN."
            )
        }
        val parsed = OpenVpn.parse(text)
        if (parsed.isTap) {
            return ImportResult.Failure(
                fileName,
                "Profil OpenVPN ini memakai dev tap (layer 2) — " +
                    "Android VpnService hanya mendukung TUN " +
                    "(layer 3), jadi profil tap tidak bisa jalan " +
                    "di Luwaklieuk. Minta profil dev tun ke " +
                    "penyedia server-nya."
            )
        }
        if (!parsed.hasRemote) {
            return ImportResult.Failure(
                fileName,
                "File .ovpn tidak punya baris remote yang terbaca " +
                    "(format: remote host port). Periksa isi " +
                    "profilnya, atau paste manual di editor OpenVPN."
            )
        }
        if (parsed.remotePortInvalid) {
            return ImportResult.Failure(
                fileName,
                "Port remote di file .ovpn tidak valid (harus " +
                    "angka 1-65535). Perbaiki baris remote-nya, " +
                    "atau paste manual di editor OpenVPN."
            )
        }
        if (parsed.invalidProto.isNotEmpty()) {
            return ImportResult.Failure(
                fileName,
                "Proto '${parsed.invalidProto}' di file .ovpn " +
                    "tidak dikenal — OpenVPN hanya udp atau tcp. " +
                    "Perbaiki direktif proto-nya."
            )
        }
        if (!parsed.hasInlineCa) {
            return ImportResult.Failure(
                fileName,
                if (parsed.hasExternalCa) {
                    "Profil .ovpn ini menunjuk CA eksternal " +
                        "(ca <file>) yang tidak ikut di dalam " +
                        "file — Luwaklieuk butuh CA inline " +
                        "<ca>...</ca>. Ekspor profil versi " +
                        "inline/embedded dari penyedia server-nya."
                } else {
                    "Profil .ovpn ini tidak punya CA inline " +
                        "<ca>...</ca> — tanpa CA server tidak " +
                        "bisa diverifikasi. Ekspor profil versi " +
                        "inline/embedded dari penyedia server-nya."
                }
            )
        }

        val sanitized = OpenVpn.sanitize(text)
        val notes = mutableListOf(OpenVpn.ENGINE_NOTE)
        // Ringkasan parse selalu disebut (0.2.40
        // point 8): proto bawaan apa adanya + CA/auth
        // yang terbaca, tidak hilang saat proto tidak
        // ditulis di file.
        notes.add(OpenVpn.parseSummary(parsed) + ".")
        if (sanitized.removedDirectives.isNotEmpty()) {
            notes.add(
                "Direktif berbahaya dibuang dari profil tersimpan " +
                    "dan tidak akan dieksekusi: " +
                    sanitized.removedDirectives.joinToString(", ") + "."
            )
        }
        if (parsed.hasAuthUserPass) {
            notes.add(
                "Profil memakai auth-user-pass: username/password " +
                    "tidak ada di file .ovpn — isi di editor " +
                    "OpenVPN sebelum CONNECT." +
                    if (sanitized.authFileRemoved) {
                        " File kredensial eksternal yang ditunjuk " +
                            "auth-user-pass tidak ikut dan rujukannya " +
                            "dibuang."
                    } else {
                        ""
                    }
            )
        }
        if (parsed.remoteCount > 1) {
            notes.add(
                "Profil punya ${parsed.remoteCount} baris remote; " +
                    "ringkasan memakai remote pertama " +
                    "(${parsed.remoteHost}:${parsed.remotePort}), " +
                    "semua remote tetap ada di teks tersimpan."
            )
        }
        if (parsed.externalFileRefs.isNotEmpty()) {
            notes.add(
                "Profil menunjuk file eksternal (" +
                    parsed.externalFileRefs.joinToString(", ") +
                    ") yang tidak ikut di dalam .ovpn — engine " +
                    "nanti butuh versi inline-nya."
            )
        }

        val name = fileName.substringBeforeLast('.')
            .ifBlank { "OpenVPN" }
        val config = LuwakConfig(
            name = name,
            mode = TunnelMode.OPEN_VPN,
            serverHost = parsed.remoteHost,
            serverPort = parsed.remotePort,
            sourceFormat = ConfigFormat.OPEN_VPN,
            sourceFileName = fileName,
            importNote = notes.joinToString(" "),
            rawOvpnConfig = sanitized.text
        )
        return ImportResult.Success(config, config.importNote)
    }
}
