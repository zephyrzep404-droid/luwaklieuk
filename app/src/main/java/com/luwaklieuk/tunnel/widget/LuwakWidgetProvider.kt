package com.luwaklieuk.tunnel.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.widget.RemoteViews
import com.luwaklieuk.tunnel.MainActivity
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.core.config.InsecureApprovalStore
import com.luwaklieuk.tunnel.core.config.InsecureGate
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.service.LuwakVpnService
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Widget home screen (0.1.47): status koneksi nyata +
 * tombol CONNECT/DISCONNECT.
 *
 * - Status dibaca dari [TunnelLogBus] (proses yang sama)
 *   dengan cadangan prefs yang ditulis service tiap
 *   transisi, supaya widget tetap benar sesudah proses
 *   aplikasi dimulai ulang oleh sistem.
 * - CONNECT memakai konfig aktif Daftar Server + pilihan
 *   Per-app VPN yang sama seperti tombol Home. Bila izin
 *   VPN belum diberikan atau belum ada konfig aktif,
 *   widget membuka aplikasi (izin VPN hanya bisa diminta
 *   dari Activity) — tidak pura-pura connect.
 * - DISCONNECT mengirim ACTION_STOP ke service yang sama
 *   seperti tombol Home.
 */
class LuwakWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_TOGGLE) return
        runCatching { toggle(context) }
        refreshAll(context)
    }

    private fun toggle(context: Context) {
        val state = currentState(context)
        // DISCONNECTING (0.2.35): jangan tawarkan CONNECT
        // selagi tunnel masih memutus — ketukan membuka
        // aplikasi supaya user melihat statusnya.
        if (state == ConnectionState.DISCONNECTING) {
            openApp(context)
            return
        }
        if (state == ConnectionState.CONNECTED ||
            state == ConnectionState.CONNECTING
        ) {
            val stop = Intent(context, LuwakVpnService::class.java)
                .setAction(LuwakVpnService.ACTION_STOP)
            runCatching { context.startService(stop) }
                .onFailure { openApp(context) }
            return
        }
        ServerListStore.init(context)
        val activeId = ServerListStore.loadActiveId()
        val config = ServerListStore.load()
            .firstOrNull { it.id == activeId }?.config
        if (config == null || config.isExpired ||
            VpnService.prepare(context) != null) {
            openApp(context)
            return
        }
        // Gerbang insecure (0.1.100): widget tanpa UI tidak
        // bisa meminta persetujuan — fail-closed, buka app
        // supaya dialog peringatan tampil di Home. Ketukan
        // widget bukan persetujuan sadar soal MITM/direct.
        // Tampil-sekali (0.2.6): konfig yang sudah disetujui
        // user di dialog Home boleh jalan dari widget;
        // belum disetujui tetap fail-closed membuka app.
        val insecureReasons = InsecureGate.assess(config)
        val approved = insecureReasons.isNotEmpty() &&
            InsecureApprovalStore.isApproved(context, config)
        if (insecureReasons.isNotEmpty() && !approved) {
            openApp(context)
            return
        }
        val intent = LuwakVpnService.intent(
            context,
            if (approved) {
                config.copy(insecureConfirmed = true)
            } else {
                config
            }
        )
        val split = PerAppVpnStore.readSelection(context)
        intent.putExtra("splitMode", split.mode.name)
        intent.putStringArrayListExtra(
            "splitApps", ArrayList(split.packages)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    private fun openApp(context: Context) {
        context.startActivity(
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        )
    }

    companion object {
        const val ACTION_TOGGLE =
            "com.luwaklieuk.tunnel.WIDGET_TOGGLE"
        private const val PREFS_NAME = "luwaklieuk_widget"
        private const val KEY_STATE = "connection_state"
        private const val KEY_MODE_LABEL = "mode_label"

        /** Dipanggil service tiap transisi status. */
        fun publishState(
            context: Context,
            state: ConnectionState,
            modeLabel: String?
        ) {
            runCatching {
                context.getSharedPreferences(
                    PREFS_NAME, Context.MODE_PRIVATE
                ).edit()
                    .putString(KEY_STATE, state.name)
                    .putString(KEY_MODE_LABEL, modeLabel ?: "")
                    .apply()
                refreshAll(context)
            }
        }

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, LuwakWidgetProvider::class.java)
                )
                for (id in ids) updateWidget(context, manager, id)
            }
        }

        private fun currentState(context: Context): ConnectionState {
            val live = TunnelLogBus.connectionState.value
            if (live != ConnectionState.DISCONNECTED) return live
            val stored = context.getSharedPreferences(
                PREFS_NAME, Context.MODE_PRIVATE
            ).getString(KEY_STATE, null)
            return ConnectionState.entries.firstOrNull {
                it.name == stored
            } ?: ConnectionState.DISCONNECTED
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val state = currentState(context)
            val modeLabel = TunnelLogBus.currentMode.value?.label
                ?: context.getSharedPreferences(
                    PREFS_NAME, Context.MODE_PRIVATE
                ).getString(KEY_MODE_LABEL, "") ?: ""
            val statusText = when (state) {
                ConnectionState.CONNECTED ->
                    "CONNECTED" + if (modeLabel.isNotBlank()) {
                        " • $modeLabel"
                    } else {
                        ""
                    }
                ConnectionState.CONNECTING -> "CONNECTING..."
                ConnectionState.DISCONNECTING -> "DISCONNECTING..."
                ConnectionState.DISCONNECTED -> "DISCONNECTED"
            }
            val views = RemoteViews(
                context.packageName, R.layout.widget_luwak
            )
            views.setTextViewText(R.id.widget_status, statusText)
            views.setTextViewText(
                R.id.widget_toggle,
                when (state) {
                    ConnectionState.CONNECTED,
                    ConnectionState.CONNECTING -> "DISCONNECT"
                    // 0.2.35: DISCONNECTING bukan CONNECT.
                    ConnectionState.DISCONNECTING -> tr("TUNGGU")
                    ConnectionState.DISCONNECTED -> "CONNECT"
                }
            )
            val toggleIntent = Intent(context, LuwakWidgetProvider::class.java)
                .setAction(ACTION_TOGGLE)
            views.setOnClickPendingIntent(
                R.id.widget_toggle,
                PendingIntent.getBroadcast(
                    context,
                    0,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
                )
            )
            val openIntent = Intent(context, MainActivity::class.java)
                .apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    1,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
                )
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}
