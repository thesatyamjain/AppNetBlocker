package com.appnet.blocker

import org.junit.Assert.assertEquals
import org.junit.Test

class BlockedAppsStoreTest {

    @Test
    fun togglePackage_addsAndRemovesCleanly() {
        val initial = emptySet<String>()
        val added = BlockedAppsStore.togglePackage(initial, "com.example.chat", true)
        assertEquals(setOf("com.example.chat"), added)

        val addedSecond = BlockedAppsStore.togglePackage(added, "com.example.video", true)
        assertEquals(setOf("com.example.chat", "com.example.video"), addedSecond)

        val removed = BlockedAppsStore.togglePackage(addedSecond, "com.example.chat", false)
        assertEquals(setOf("com.example.video"), removed)
    }

    @Test
    fun togglePackage_ignoresBlankPackageName() {
        val initial = setOf("com.example.chat")
        val result = BlockedAppsStore.togglePackage(initial, "   ", true)
        assertEquals(initial, result)
    }

    @Test
    fun effectivePackages_returnsEmptyWhenPaused() {
        val blocked = setOf("com.example.chat", "com.example.video")
        assertEquals(emptySet<String>(), BlockedAppsStore.effectivePackages(blocked, paused = true))
        assertEquals(blocked, BlockedAppsStore.effectivePackages(blocked, paused = false))
    }
}
