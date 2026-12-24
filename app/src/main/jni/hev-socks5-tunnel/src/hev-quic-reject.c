/*
 ============================================================================
 Name        : hev-quic-reject.c
 Description : Luwaklieuk QUIC fast-reject (0.2.71), see hev-quic-reject.h.
               Parser + ICMP synthesis only; no allocation, no logging,
               no destination address leaves this file (counter only).
 ============================================================================
 */

#include <stdatomic.h>
#include <string.h>
#include <time.h>

#include "hev-quic-reject.h"

#define QUIC_PORT 443
#define IP_PROTO_TCP 6
#define IP_PROTO_UDP 17
#define IP_PROTO_ICMP 1
#define IP_PROTO_ICMPV6 58

/* Rate limit: at most RATE_MAX replies per flow per RATE_WINDOW_MS.
 * A flow is (src addr, dst addr, src port) hashed into a fixed table;
 * collisions only share a budget, they never leak a packet through. */
#define RATE_TABLE_SIZE 64
#define RATE_MAX 5
#define RATE_WINDOW_MS 1000

static atomic_int quic_reject_enabled;
static atomic_size_t quic_reject_counter;
static atomic_int ipv6_tcp_reject_enabled;
static atomic_size_t ipv6_tcp_reject_counter;

typedef struct
{
    uint64_t flow_hash;
    int64_t window_start_ms;
    int count;
} RateEntry;

static RateEntry rate_table[RATE_TABLE_SIZE];
static RateEntry ipv6_rate_table[RATE_TABLE_SIZE];

void
hev_quic_reject_set_enabled (int enabled)
{
    atomic_store_explicit (&quic_reject_enabled, enabled ? 1 : 0,
                           memory_order_release);
}

int
hev_quic_reject_is_enabled (void)
{
    return atomic_load_explicit (&quic_reject_enabled,
                                 memory_order_acquire);
}

size_t
hev_quic_reject_count (void)
{
    return atomic_load_explicit (&quic_reject_counter,
                                 memory_order_acquire);
}

void
hev_quic_reject_reset (void)
{
    atomic_store_explicit (&quic_reject_counter, 0, memory_order_release);
    memset (rate_table, 0, sizeof (rate_table));
}

static uint16_t
read_be16 (const uint8_t *p)
{
    return (uint16_t)((p[0] << 8) | p[1]);
}

static void
write_be16 (uint8_t *p, uint16_t v)
{
    p[0] = (uint8_t)(v >> 8);
    p[1] = (uint8_t)v;
}

/* Internet checksum over len bytes (len may be odd). */
static uint16_t
checksum (const uint8_t *data, size_t len, uint32_t sum)
{
    size_t i;

    for (i = 0; i + 1 < len; i += 2)
        sum += (uint32_t)((data[i] << 8) | data[i + 1]);
    if (i < len)
        sum += (uint32_t)(data[i] << 8);
    while (sum >> 16)
        sum = (sum & 0xFFFF) + (sum >> 16);
    return (uint16_t)~sum;
}

static int64_t
now_ms (void)
{
    struct timespec ts;

    clock_gettime (CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

/* True when this flow may still receive a reply in its window. Only
 * called from the single lwip io task, so the table needs no lock. */
static int
rate_allow_in (RateEntry *table, uint64_t flow_hash)
{
    RateEntry *e = &table[flow_hash % RATE_TABLE_SIZE];
    int64_t now = now_ms ();

    if (e->flow_hash != flow_hash ||
        now - e->window_start_ms >= RATE_WINDOW_MS) {
        e->flow_hash = flow_hash;
        e->window_start_ms = now;
        e->count = 0;
    }
    if (e->count >= RATE_MAX)
        return 0;
    e->count++;
    return 1;
}

static uint64_t
flow_hash (const uint8_t *src, const uint8_t *dst, size_t addr_len,
           uint16_t src_port)
{
    /* FNV-1a over addresses + source port. */
    uint64_t h = 1469598103934665603ULL;
    size_t i;

    for (i = 0; i < addr_len; i++) {
        h ^= src[i];
        h *= 1099511628211ULL;
    }
    for (i = 0; i < addr_len; i++) {
        h ^= dst[i];
        h *= 1099511628211ULL;
    }
    h ^= src_port;
    h *= 1099511628211ULL;
    return h ? h : 1;
}

/* IPv4: quote original IP header + first 8 bytes of UDP. */
static int
reject_ipv4 (const uint8_t *pkt, size_t len, uint8_t *out,
             size_t *out_len)
{
    size_t ihl = (pkt[0] & 0x0F) * 4;
    size_t total;
    uint16_t frag;
    uint16_t src_port;
    uint8_t *icmp;

    if (ihl < 20 || len < ihl + 8)
        return 0;
    if (pkt[9] != IP_PROTO_UDP)
        return 0;
    /* Fragmented packets pass through: only the first fragment holds
     * the UDP header and QUIC initial packets are not fragmented in
     * practice; reassembling here is out of scope. */
    frag = read_be16 (pkt + 6);
    if (frag & 0x3FFF)
        return 0;
    if (read_be16 (pkt + ihl + 2) != QUIC_PORT)
        return 0;

    src_port = read_be16 (pkt + ihl);
    if (!rate_allow_in (rate_table, flow_hash (pkt + 12, pkt + 16, 4, src_port))) {
        *out_len = 0;
        return 1;
    }

    total = 20 + 8 + ihl + 8;
    memset (out, 0, total);
    out[0] = 0x45;
    write_be16 (out + 2, (uint16_t)total);
    out[6] = 0x40; /* DF */
    out[8] = 64;   /* TTL */
    out[9] = IP_PROTO_ICMP;
    memcpy (out + 12, pkt + 16, 4); /* src = original dst */
    memcpy (out + 16, pkt + 12, 4); /* dst = original src */
    write_be16 (out + 10, checksum (out, 20, 0));

    icmp = out + 20;
    icmp[0] = 3; /* destination unreachable */
    icmp[1] = 3; /* port unreachable */
    memcpy (icmp + 8, pkt, ihl + 8);
    write_be16 (icmp + 2, checksum (icmp, 8 + ihl + 8, 0));

    *out_len = total;
    atomic_fetch_add_explicit (&quic_reject_counter, 1,
                               memory_order_relaxed);
    return 1;
}

/* IPv6: quote as much of the original packet as fits in 1280 bytes.
 * Extension headers are not walked: a UDP header directly after the
 * fixed header is the normal QUIC case; anything else passes through. */
static int
reject_ipv6 (const uint8_t *pkt, size_t len, uint8_t *out,
             size_t *out_len)
{
    size_t quote;
    size_t total;
    uint16_t src_port;
    uint8_t *icmp;
    uint32_t pseudo;

    if (len < 40 + 8)
        return 0;
    if (pkt[6] != IP_PROTO_UDP)
        return 0;
    if (read_be16 (pkt + 40 + 2) != QUIC_PORT)
        return 0;

    src_port = read_be16 (pkt + 40);
    if (!rate_allow_in (rate_table, flow_hash (pkt + 8, pkt + 24, 16, src_port))) {
        *out_len = 0;
        return 1;
    }

    quote = len;
    if (quote > 1280 - 40 - 8)
        quote = 1280 - 40 - 8;
    total = 40 + 8 + quote;
    memset (out, 0, total);
    out[0] = 0x60;
    write_be16 (out + 4, (uint16_t)(8 + quote));
    out[6] = IP_PROTO_ICMPV6;
    out[7] = 64; /* hop limit */
    memcpy (out + 8, pkt + 24, 16);  /* src = original dst */
    memcpy (out + 24, pkt + 8, 16);  /* dst = original src */

    icmp = out + 40;
    icmp[0] = 1; /* destination unreachable */
    icmp[1] = 4; /* port unreachable */
    memcpy (icmp + 8, pkt, quote);

    /* Pseudo-header: src + dst + length + next header. */
    pseudo = 0;
    {
        uint8_t tail[8];
        size_t i;
        uint32_t sum = 0;

        for (i = 0; i + 1 < 32; i += 2)
            sum += (uint32_t)((out[8 + i] << 8) | out[8 + i + 1]);
        memset (tail, 0, sizeof (tail));
        write_be16 (tail + 2, (uint16_t)(8 + quote));
        tail[7] = IP_PROTO_ICMPV6;
        for (i = 0; i + 1 < sizeof (tail); i += 2)
            sum += (uint32_t)((tail[i] << 8) | tail[i + 1]);
        pseudo = sum;
    }
    write_be16 (icmp + 2, checksum (icmp, 8 + quote, pseudo));

    *out_len = total;
    atomic_fetch_add_explicit (&quic_reject_counter, 1,
                               memory_order_relaxed);
    return 1;
}

int
hev_quic_reject_maybe (const uint8_t *pkt, size_t len, uint8_t *out,
                       size_t *out_len)
{
    *out_len = 0;
    if (!hev_quic_reject_is_enabled () || !pkt || len < 1)
        return 0;
    switch (pkt[0] >> 4) {
    case 4:
        return reject_ipv4 (pkt, len, out, out_len);
    case 6:
        return reject_ipv6 (pkt, len, out, out_len);
    default:
        return 0;
    }
}

/* ---- Luwaklieuk 0.2.72: TCP IPv6 SYN fast-reject ---- */

void
hev_ipv6_tcp_reject_set_enabled (int enabled)
{
    atomic_store_explicit (&ipv6_tcp_reject_enabled, enabled ? 1 : 0,
                           memory_order_release);
}

int
hev_ipv6_tcp_reject_is_enabled (void)
{
    return atomic_load_explicit (&ipv6_tcp_reject_enabled,
                                 memory_order_acquire);
}

size_t
hev_ipv6_tcp_reject_count (void)
{
    return atomic_load_explicit (&ipv6_tcp_reject_counter,
                                 memory_order_acquire);
}

void
hev_ipv6_tcp_reject_reset (void)
{
    atomic_store_explicit (&ipv6_tcp_reject_counter, 0,
                           memory_order_release);
    memset (ipv6_rate_table, 0, sizeof (ipv6_rate_table));
}

static uint32_t
read_be32 (const uint8_t *p)
{
    return ((uint32_t)p[0] << 24) | ((uint32_t)p[1] << 16) |
           ((uint32_t)p[2] << 8) | (uint32_t)p[3];
}

static void
write_be32 (uint8_t *p, uint32_t v)
{
    p[0] = (uint8_t)(v >> 24);
    p[1] = (uint8_t)(v >> 16);
    p[2] = (uint8_t)(v >> 8);
    p[3] = (uint8_t)v;
}

int
hev_ipv6_tcp_reject_maybe (const uint8_t *pkt, size_t len, uint8_t *out,
                           size_t *out_len)
{
    const uint8_t *tcp;
    uint8_t flags;
    uint16_t src_port;
    uint32_t pseudo;
    size_t i;
    uint32_t sum = 0;
    uint8_t tail[8];

    *out_len = 0;
    if (!hev_ipv6_tcp_reject_is_enabled () || !pkt || len < 40 + 20)
        return 0;
    if ((pkt[0] >> 4) != 6)
        return 0;
    /* Extension headers are not walked: TCP directly after the
     * fixed header is the normal browser SYN case; anything
     * else passes through to lwIP/SOCKS as before. */
    if (pkt[6] != IP_PROTO_TCP)
        return 0;
    tcp = pkt + 40;
    if ((tcp[12] >> 4) < 5)
        return 0;
    flags = tcp[13];
    /* Only the opening SYN (SYN set, ACK clear) is refused at
     * connect stage. Every other segment passes through. */
    if (!(flags & 0x02) || (flags & 0x10))
        return 0;

    src_port = read_be16 (tcp);
    if (!rate_allow_in (ipv6_rate_table,
                        flow_hash (pkt + 8, pkt + 24, 16, src_port))) {
        *out_len = 0;
        return 1;
    }

    memset (out, 0, 60);
    out[0] = 0x60;
    write_be16 (out + 4, 20);
    out[6] = IP_PROTO_TCP;
    out[7] = 64; /* hop limit */
    memcpy (out + 8, pkt + 24, 16);  /* src = original dst */
    memcpy (out + 24, pkt + 8, 16);  /* dst = original src */

    /* TCP RST+ACK answering the SYN: seq 0, ack = SYN seq + 1.
     * The peer stack reports connection refused at connect
     * stage, so Happy Eyeballs falls back to IPv4. */
    write_be16 (out + 40, read_be16 (tcp + 2));
    write_be16 (out + 42, src_port);
    write_be32 (out + 44, 0);
    write_be32 (out + 48, read_be32 (tcp + 4) + 1);
    out[52] = 0x50; /* data offset 5 */
    out[53] = 0x14; /* RST + ACK */
    /* window 0, urgent pointer 0 (already zeroed) */

    for (i = 0; i + 1 < 32; i += 2)
        sum += (uint32_t)((out[8 + i] << 8) | out[8 + i + 1]);
    memset (tail, 0, sizeof (tail));
    write_be16 (tail + 2, 20);
    tail[7] = IP_PROTO_TCP;
    for (i = 0; i + 1 < sizeof (tail); i += 2)
        sum += (uint32_t)((tail[i] << 8) | tail[i + 1]);
    pseudo = sum;
    write_be16 (out + 56, checksum (out + 40, 20, pseudo));

    *out_len = 60;
    atomic_fetch_add_explicit (&ipv6_tcp_reject_counter, 1,
                               memory_order_relaxed);
    return 1;
}
