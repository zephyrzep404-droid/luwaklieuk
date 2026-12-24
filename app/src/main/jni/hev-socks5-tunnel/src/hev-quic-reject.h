/*
 ============================================================================
 Name        : hev-quic-reject.h
 Description : Luwaklieuk QUIC fast-reject (0.2.71). When enabled, UDP
               packets to port 443 read from the TUN are answered with an
               ICMP port-unreachable synthesized back into the TUN instead
               of being forwarded to the SOCKS layer, where they would be
               dropped silently (server without UDPGW). Browsers then
               fall back to TCP immediately instead of waiting/retrying.
 ============================================================================
 */

#ifndef __HEV_QUIC_REJECT_H__
#define __HEV_QUIC_REJECT_H__

#include <stddef.h>
#include <stdint.h>

/* Runtime flag; safe to call from the JNI thread while the lwip io
 * task runs. Disabled by default. */
void hev_quic_reject_set_enabled (int enabled);
int hev_quic_reject_is_enabled (void);

/* Number of ICMP port-unreachable replies synthesized since reset. */
size_t hev_quic_reject_count (void);
void hev_quic_reject_reset (void);

/*
 * Inspect one raw IP packet read from the TUN.
 *
 * Returns 1 when the packet was intercepted (UDP destination port 443
 * while enabled): the caller must NOT forward it to lwIP. When a reply
 * was synthesized, *out_len > 0 and out holds a complete IP packet to
 * write back to the TUN; *out_len == 0 means rate-limited (packet still
 * dropped, no reply). Returns 0 when the packet must pass through
 * unchanged.
 *
 * out must hold at least 1280 bytes.
 */
int hev_quic_reject_maybe (const uint8_t *pkt, size_t len, uint8_t *out,
                           size_t *out_len);

/* Luwaklieuk 0.2.72: TCP IPv6 fast-reject. On the SSH/SlowDNS
 * path IPv6 cannot be forwarded (blackhole ::/0 so it never
 * leaks to the physical network), but rejecting at the SOCKS
 * layer happens after lwIP already answered SYN-ACK, so the
 * browser sees ERR_CONNECTION_RESET mid-connection and does
 * not fall back to IPv4 cleanly. Answering the SYN itself
 * with RST+ACK in the TUN makes it a connect-stage refusal:
 * Happy Eyeballs moves to IPv4 immediately. */
void hev_ipv6_tcp_reject_set_enabled (int enabled);
int hev_ipv6_tcp_reject_is_enabled (void);
size_t hev_ipv6_tcp_reject_count (void);
void hev_ipv6_tcp_reject_reset (void);

/* Same contract as hev_quic_reject_maybe, for IPv6 TCP SYN
 * (SYN set, ACK clear). out must hold at least 60 bytes. */
int hev_ipv6_tcp_reject_maybe (const uint8_t *pkt, size_t len,
                               uint8_t *out, size_t *out_len);

#endif /* __HEV_QUIC_REJECT_H__ */
