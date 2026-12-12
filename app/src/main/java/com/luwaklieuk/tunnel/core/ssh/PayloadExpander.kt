package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Payload HTTP Custom: template dengan placeholder.
 * [crlf] -> \r\n, [lf] -> \n, [cr] -> \r,
 * [host] -> server, [port] -> port, [sni] -> SNI.
 * Contoh dari config: "GET / HTTP/1.1[crlf]Host: bug.example.com[crlf][crlf]"
 */
object PayloadExpander {
    fun expand(template: String, config: LuwakConfig): String {
        return template
            .replace("[crlf]", "\r\n")
            .replace("[lf]", "\n")
            .replace("[cr]", "\r")
            .replace("[host]", config.serverHost)
            .replace("[port]", config.serverPort.toString())
            .replace("[sni]", config.sni.ifBlank { config.serverHost })
    }

    fun defaultRequest(config: LuwakConfig, wsKey: String): String {
        val host = config.sni.ifBlank { config.serverHost }
        return "GET / HTTP/1.1\r\n" +
            "Host: $host\r\n" +
            "Upgrade: websocket\r\n" +
            "Connection: Upgrade\r\n" +
            "Sec-WebSocket-Key: $wsKey\r\n" +
            "Sec-WebSocket-Version: 13\r\n" +
            "\r\n"
    }
}
