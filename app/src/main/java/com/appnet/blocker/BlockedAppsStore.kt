package com.appnet.blocker

import android.content.Context

class BlockedAppsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBlockedPackages(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet()

    fun setBlocked(packageName: String, blocked: Boolean): Set<String> {
        val updated = togglePackage(getBlockedPackages(), packageName, blocked)
        prefs.edit().putStringSet(KEY_BLOCKED, updated).apply()
        return updated
    }

    fun isPaused(): Boolean = prefs.getBoolean(KEY_PAUSED, false)

    fun setPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSED, paused).apply()
    }

    fun effectiveBlockedPackages(): Set<String> =
        effectivePackages(getBlockedPackages(), isPaused())

    fun clearAll() {
        prefs.edit()
            .putStringSet(KEY_BLOCKED, emptySet())
            .putBoolean(KEY_PAUSED, false)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "net_blocker_prefs"
        private const val KEY_BLOCKED = "blocked_packages"
        private const val KEY_PAUSED = "firewall_paused"

        internal fun togglePackage(
            current: Set<String>,
            packageName: String,
            blocked: Boolean,
        ): Set<String> {
            if (packageName.isBlank()) return current
            return if (blocked) current + packageName else current - packageName
        }

        internal fun effectivePackages(blocked: Set<String>, paused: Boolean): Set<String> =
            if (paused) emptySet() else blocked
    }
}
