package com.appnet.blocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import java.io.FileInputStream
import java.io.IOException

class NetBlockerVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var drainThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = BlockedAppsStore(this)
        when (intent?.action) {
            ACTION_STOP -> {
                store.clearAll()
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                store.setPaused(true)
                stopVpn()
                return START_NOT_STICKY
            }
        }

        val blocked = store.effectiveBlockedPackages()
        if (blocked.isEmpty()) {
            stopVpn()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(blocked.size))
        restartTunnel(blocked)
        return START_STICKY
    }

    private fun restartTunnel(blocked: Set<String>) {
        closeTunnel()

        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .addAddress("10.1.10.1", 32)
            .addAddress("fd00:1:fd00:1:fd00:1:fd00:1", 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            .addDnsServer("10.1.10.2")
            .addDnsServer("fd00:1:fd00:1:fd00:1:fd00:2")
            .setBlocking(true)

        var addedCount = 0
        for (pkg in blocked) {
            if (pkg == packageName) continue
            try {
                builder.addAllowedApplication(pkg)
                addedCount++
            } catch (_: PackageManager.NameNotFoundException) {
                // Skip uninstalled packages
            }
        }

        // Never establish a catch-all tunnel if no valid target app was added.
        if (addedCount == 0) {
            stopVpn()
            return
        }

        val tun = builder.establish() ?: run {
            stopVpn()
            return
        }
        vpnInterface = tun

        // Drain packets from the dummy TUN so kernel buffers do not stall.
        drainThread = Thread({
            val buffer = ByteArray(32767)
            try {
                FileInputStream(tun.fileDescriptor).use { input ->
                    while (!Thread.currentThread().isInterrupted) {
                        if (input.read(buffer) < 0) break
                    }
                }
            } catch (_: IOException) {
                // Closed during teardown
            }
        }, "AppNetBlocker-Drain").apply { start() }
    }

    private fun closeTunnel() {
        drainThread?.interrupt()
        drainThread = null
        try {
            vpnInterface?.close()
        } catch (_: IOException) {
        }
        vpnInterface = null
    }

    private fun stopVpn() {
        closeTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        closeTunnel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(blockedCount: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NetBlockerVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = resources.getQuantityString(
            R.plurals.blocking_apps_count,
            blockedCount,
            blockedCount
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_blocker)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.unblock_all), stopIntent)
            .build()
    }

    companion object {
        const val ACTION_RELOAD = "com.appnet.blocker.ACTION_RELOAD"
        const val ACTION_PAUSE = "com.appnet.blocker.ACTION_PAUSE"
        const val ACTION_STOP = "com.appnet.blocker.ACTION_STOP"
        private const val CHANNEL_ID = "appnet_blocker_vpn"
        private const val NOTIFICATION_ID = 1001
    }
}
