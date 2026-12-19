package com.kaylakautai.inkle.ui.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardTabLinkTest {

    @Test
    fun everyTab_roundTripsThroughItsKey() {
        DashboardTab.values().forEach { tab ->
            assertEquals(tab, dashboardTabForLinkKey(tab.linkKey()))
        }
    }

    @Test
    fun keys_areDistinct() {
        val keys = DashboardTab.values().map { it.linkKey() }

        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun sessionKey_isStable() {
        // Widgets already on a home screen carry this key, so it mustn't change with the code.
        assertEquals("session", DashboardTab.Session.linkKey())
    }

    @Test
    fun noKeyOrAnUnknownOne_isNoTab() {
        assertNull(dashboardTabForLinkKey(null))
        assertNull(dashboardTabForLinkKey(""))
        assertNull(dashboardTabForLinkKey("settings"))
    }
}
