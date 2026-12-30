package com.appnet.blocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (BlockedAppsStore(context).effectiveBlockedPackages().isEmpty()) return
        if (VpnService.prepare(context) != null) return

        val serviceIntent = Intent(context, NetBlockerVpnService::class.java)
            .setAction(NetBlockerVpnService.ACTION_RELOAD)
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
