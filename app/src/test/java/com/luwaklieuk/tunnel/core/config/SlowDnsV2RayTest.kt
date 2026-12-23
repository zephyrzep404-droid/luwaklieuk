package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SlowDnsV2RayTest {

    private fun v2ray(
        protocol: V2RayProtocol = V2RayProtocol.VMESS,
        transport: V2RayTransport = V2RayTransport.WEBSOCKET,
        tls: Boolean = false,
        flow: String = "",
        record: SlowDnsRecord = SlowDnsRecord.AUTO,
        type: SlowDnsType = SlowDnsType.UDP
    ) = LuwakConfig(
        name = "tes",
        mode = TunnelMode.V2RAY,
        serverHost = "example.com",
        serverPort = 80,
        v2rayProtocol = protocol,
        v2rayTransport = transport,
        v2rayTls = tls,
        v2rayFlow = flow,
        useTls = tls,
        useSlowDns = true,
        slowDnsType = type,
        slowDnsRecord = record,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "tes.lwk"
    )

    @Test
    fun `vmess websocket tanpa tls sah`() {
        assertNull(SlowDnsV2Ray.problem(v2ray()))
        assertNull(SlowDnsV2Ray.pinnedClientProblem(v2ray()))
    }

    @Test
    fun `tls transport dan flow ditolak jujur`() {
        assertNotNull(SlowDnsV2Ray.problem(v2ray(tls = true)))
        assertNotNull(
            SlowDnsV2Ray.problem(
                v2ray(transport = V2RayTransport.GRPC)
            )
        )
        assertNotNull(
            SlowDnsV2Ray.problem(v2ray(flow = "xtls-rprx-vision"))
        )
        assertNotNull(
            SlowDnsV2Ray.problem(
                v2ray(protocol = V2RayProtocol.SHADOWSOCKS)
            )
        )
    }

    @Test
    fun `record eksplisit sah resolver tcp gagal presisi`() {
        // 0.2.63 client VayDNS: NULL/TXT eksplisit jalan.
        assertNull(
            SlowDnsV2Ray.pinnedClientProblem(
                v2ray(record = SlowDnsRecord.NULL)
            )
        )
        assertNull(
            SlowDnsV2Ray.pinnedClientProblem(
                v2ray(record = SlowDnsRecord.TXT)
            )
        )
        assertNotNull(
            SlowDnsV2Ray.pinnedClientProblem(
                v2ray(type = SlowDnsType.TCP)
            )
        )
    }
}
