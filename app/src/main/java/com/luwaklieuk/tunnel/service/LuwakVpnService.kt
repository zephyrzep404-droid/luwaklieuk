package com.luwaklieuk.tunnel.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.EngineResult
import com.luwaklieuk.tunnel.core.mode.TunnelEngineManager
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus

/**
 * VpnService Luwaklieuk — BENERAN, untuk SSH + Websocket.
 *
 * Alur:
 *  Home CONNECT -> HomeViewModel (emit connect request)
 *   -> MainActivity (VpnService.prepare, lalu startForegroundService)
 *   -> onStartCommand: foreground notification + TUN establish
 *   -> thread background: TunnelEngineManager.start(config)
 *      (SSH + Websocket: JSch di atas WebSocket, SOCKS 127.0.0.1:1080)
 *   -> log + status dikirim ke UI lewat TunnelLogBus
 *
 * Routing paket TUN -> SOCKS: hev-socks5-tunnel (native C)
 * lewat TunForwarderFactory. Kalau library native belum
 * ter-build, factory jatuh ke NoOpTunForwarder dan menulis
 * itu jelas di log — SOCKS tetap jalan, traffic sistem belum
 * dialihkan. Lihat docs/TUN2SOCKS.md.
 */
class LuwakVpnService : VpnService() {

    companion object {
        const val ACTION_STOP = "com.luwaklieuk.tunnel.STOP"
        private const val CHANNEL_ID = "luwaklieuk_tunnel"
        private const val NOTIF_ID = 1

        fun intent(context: Context, config: LuwakConfig): Intent {
            return Intent(context, LuwakVpnService::class.java).apply {
                putExtra("mode", config.mode.name)
                putExtra("serverHost", config.serverHost)
                putExtra("serverPort", config.serverPort)
                putExtra("sshUsername", config.sshUsername)
                putExtra("sshPassword", config.sshPassword)
                putExtra("payload", config.payload)
                putExtra("sni", config.sni)
                putExtra("dnsServer", config.dnsServer)
                putExtra("wsUseFraming", config.wsUseFraming)
                putExtra("socksPort", config.socksPort)
                putExtra("sourceFileName", config.sourceFileName)
            }
        }

        fun configFromIntent(intent: Intent): LuwakConfig? {
            val host = intent.getStringExtra("serverHost") ?: return null
            return LuwakConfig(
                name = intent.getStringExtra("sourceFileName")?.substringBeforeLast('.') ?: host,
                mode = runCatching { TunnelMode.valueOf(intent.getStringExtra("mode") ?: "SSH_WEBSOCKET") }
                    .getOrDefault(TunnelMode.SSH_WEBSOCKET),
                serverHost = host,
                serverPort = intent.getIntExtra("serverPort", 443),
                sshUsername = intent.getStringExtra("sshUsername") ?: "",
                sshPassword = intent.getStringExtra("sshPassword") ?: "",
                payload = intent.getStringExtra("payload") ?: "",
                sni = intent.getStringExtra("sni") ?: "",
                dnsServer = intent.getStringExtra("dnsServer") ?: "1.1.1.1",
                wsUseFraming = intent.getBooleanExtra("wsUseFraming", true),
                socksPort = intent.getIntExtra("socksPort", 1080),
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = intent.getStringExtra("sourceFileName") ?: "config.lwk"
            )
        }
    }

    private var tunFd: ParcelFileDescriptor? = null
    private var currentMode: TunnelMode = TunnelMode.SSH_WEBSOCKET
    private var forwarder: TunForwarder? = null
    @Volatile private var running = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            stopSelf()
            return Service.START_NOT_STICKY
        }
        val config = intent?.let { configFromIntent(it) } ?: run {
            TunnelLogBus.emit(LogLine("Connection failed: config tidak ditemukan di Intent", LogKind.PINK))
            stopSelf()
            return Service.START_NOT_STICKY
        }
        if (running) return Service.START_STICKY
        running = true
        currentMode = config.mode
        startForegroundWithNotification(config)
        Thread {
            val allowedApps = intent.getStringArrayListExtra("allowedApps") ?: emptyList<String>()
            val fd = establishTun(config, allowedApps)
            if (fd == null) {
                TunnelLogBus.emit(LogLine("Connection failed: TUN tidak bisa dibuka (izin VPN dicabut?)", LogKind.PINK))
                TunnelLogBus.setConnected(false)
                stopSelf()
                return@Thread
            }
            tunFd = fd
            val fwd = TunForwarderFactory.create(this@LuwakVpnService) { line -> TunnelLogBus.emit(line) }
            forwarder = fwd
            fwd.start(fd, config.socksPort) { line -> TunnelLogBus.emit(line) }
            when (val result = TunnelEngineManager.start(config) { line -> TunnelLogBus.emit(line) }) {
                is EngineResult.Started -> {
                    TunnelLogBus.setConnected(true)
                    TunnelLogBus.emit(LogLine("Status: Connected • ${config.mode.engineName}", LogKind.CYAN))
                }
                is EngineResult.Failed -> {
                    TunnelLogBus.setConnected(false)
                    TunnelLogBus.emit(LogLine("Status: Idle • ${result.reason}", LogKind.PINK))
                    stopSelf()
                }
            }
        }.start()
        return Service.START_STICKY
    }

    /**
     * Per-app VPN: kalau [allowedApps] tidak kosong, hanya aplikasi
     * itu yang lewat VPN (addAllowedApplication per package).
     * Daftar kosong = semua aplikasi lewat VPN (perilaku lama).
     * DNS tidak pernah kosong: blank -> 1.1.1.1 (addDnsServer
     * dengan string kosong akan melempar dan menggagalkan TUN).
     */
    private fun establishTun(
        config: LuwakConfig,
        allowedApps: List<String> = emptyList()
    ): ParcelFileDescriptor? {
        return try {
            val dns = config.dnsServer.ifBlank { "1.1.1.1" }
            val builder = Builder()
                .setSession("Luwaklieuk")
                .addAddress("10.8.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer(dns)
                .setMtu(1500)
            for (pkg in allowedApps) {
                try {
                    builder.addAllowedApplication(pkg)
                } catch (e: Exception) {
                    // Satu package gagal (mis. sudah di-uninstall)
                    // dilewati saja, jangan gagalkan seluruh TUN.
                    TunnelLogBus.emit(
                        LogLine("Per-app VPN: lewati $pkg (${e.message})", LogKind.PINK)
                    )
                }
            }
            builder.establish()
        } catch (e: Exception) {
            TunnelLogBus.emit(LogLine("Connection failed: TUN error ${e.message}", LogKind.PINK))
            null
        }
    }

    private fun startForegroundWithNotification(config: LuwakConfig) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Luwaklieuk Tunnel", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Luwaklieuk Tunnel")
                .setContentText("Menghubungkan ${config.mode.label} • ${config.serverHost}")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Luwaklieuk Tunnel")
                .setContentText("Menghubungkan ${config.mode.label} • ${config.serverHost}")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    fun stopTunnel() {
        running = false
        try { TunnelEngineManager.stop(currentMode) } catch (_: Exception) { }
        try { forwarder?.stop() } catch (_: Exception) { }
        forwarder = null
        try { tunFd?.close() } catch (_: Exception) { }
        tunFd = null
        TunnelLogBus.setConnected(false)
        TunnelLogBus.emit(LogLine("Status: Idle • Waiting for user action...", LogKind.PINK))
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }
}
