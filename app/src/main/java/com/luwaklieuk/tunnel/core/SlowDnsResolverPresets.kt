package com.luwaklieuk.tunnel.core

/** Preset resolver SlowDNS siap pakai (0.2.27, poin 12).
 * Isinya resolver publik umum yang dikenal luas, dipilih
 * sendiri untuk Luwaklieuk — bukan profil/nameserver/
 * kunci milik aplikasi atau penyedia lain. Preset hanya
 * mengisi jenis + alamat resolver di editor; nameserver
 * dan kunci publik tetap pasangan dari penyedia akun,
 * dan jaringan yang memblokir DNS/TLS tetap bisa gagal. */
data class SlowDnsResolverPreset(
    val label: String,
    val type: SlowDnsType,
    val resolver: String
)

object SlowDnsResolverPresets {
    val all: List<SlowDnsResolverPreset> = listOf(
        SlowDnsResolverPreset(
            "Bawaan (kosong)", SlowDnsType.AUTO, ""
        ),
        SlowDnsResolverPreset(
            "Cloudflare UDP", SlowDnsType.UDP, "1.1.1.1"
        ),
        SlowDnsResolverPreset(
            "Google UDP", SlowDnsType.UDP, "8.8.8.8"
        ),
        SlowDnsResolverPreset(
            "Quad9 UDP", SlowDnsType.UDP, "9.9.9.9"
        ),
        SlowDnsResolverPreset(
            "Cloudflare DoH", SlowDnsType.DOH,
            "https://cloudflare-dns.com/dns-query"
        ),
        SlowDnsResolverPreset(
            "Google DoH", SlowDnsType.DOH,
            "https://dns.google/dns-query"
        ),
        SlowDnsResolverPreset(
            "Cloudflare DoT", SlowDnsType.DOT,
            "one.one.one.one:853"
        ),
        SlowDnsResolverPreset(
            "Google DoT", SlowDnsType.DOT, "dns.google:853"
        )
    )

    /**
     * Jenis resolver sesudah alamat diedit (0.2.65,
     * Batch C): alamat kosong selalu Otomatis (default);
     * alamat terisi saat jenis Otomatis langsung dipakai
     * apa adanya — bentuk https = DoH, akhiran :853 =
     * DoT, tcp:// = TCP (gagal jujur), selain itu UDP —
     * tidak ada lagi alamat pajangan yang diabaikan.
     * Pilihan manual DoH/DoT/UDP/TCP dihormati.
     */
    fun typeForAddress(
        current: SlowDnsType,
        address: String
    ): SlowDnsType {
        val value = address.trim().lowercase()
        if (value.isEmpty()) return SlowDnsType.AUTO
        if (current != SlowDnsType.AUTO) return current
        return when {
            value.startsWith("https://") -> SlowDnsType.DOH
            value.startsWith("tcp://") -> SlowDnsType.TCP
            value.endsWith(":853") -> SlowDnsType.DOT
            else -> SlowDnsType.UDP
        }
    }

    /**
     * Jenis resolver sesudah chip dipilih (0.2.65):
     * memilih Otomatis padahal alamat terisi tidak
     * mengembalikan jebakan lama — alamat tetap dipakai
     * sesuai bentuknya; Otomatis hanya untuk kosong.
     */
    fun typeForChip(
        selected: SlowDnsType,
        address: String
    ): SlowDnsType = if (selected == SlowDnsType.AUTO) {
        typeForAddress(SlowDnsType.AUTO, address)
    } else {
        selected
    }

    /** Indeks preset yang persis cocok dengan isi editor,
     * atau -1 bila isian manual tidak sama preset mana pun. */
    fun matchingIndex(type: SlowDnsType, resolver: String): Int =
        all.indexOfFirst {
            it.type == type && it.resolver == resolver.trim()
        }
}
