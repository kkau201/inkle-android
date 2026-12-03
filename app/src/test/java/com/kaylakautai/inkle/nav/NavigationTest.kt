package com.kaylakautai.inkle.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How navigation requests change the back stack, and how they wait for the nav host. */
class NavigationTest {

    private fun stack(vararg keys: NavKey): MutableList<NavKey> = mutableListOf(*keys)

    // region Applying an event to the back stack

    @Test
    fun navigateTo_opensTheScreenOnTop() {
        val backStack = stack(Login, Dashboard)

        val exit = backStack.applyNavigation(NavigateTo(Details("gb-emma")))

        assertFalse(exit)
        assertEquals(listOf(Login, Dashboard, Details("gb-emma")), backStack)
    }

    @Test
    fun navigateTo_popCurrent_replacesTheScreenShowing() {
        val backStack = stack(Login)

        backStack.applyNavigation(NavigateTo(Dashboard, popCurrent = true))

        assertEquals(listOf<NavKey>(Dashboard), backStack)
    }

    @Test
    fun navigateTo_clearBackStack_leavesOnlyTheNewScreen() {
        val backStack = stack(Dashboard, Details("gb-emma"), UpdateBook("gb-emma"))

        backStack.applyNavigation(NavigateTo(Login, clearBackStack = true))

        assertEquals(listOf<NavKey>(Login), backStack)
    }

    @Test
    fun navigateBack_removesTheScreenShowing() {
        val backStack = stack(Dashboard, Details("gb-emma"))

        val exit = backStack.applyNavigation(NavigateBack)

        assertFalse(exit)
        assertEquals(listOf<NavKey>(Dashboard), backStack)
    }

    @Test
    fun navigateBack_onTheOnlyScreen_asksToCloseTheAppAndKeepsIt() {
        val backStack = stack(Login)

        val exit = backStack.applyNavigation(NavigateBack)

        assertTrue(exit)
        assertEquals(listOf<NavKey>(Login), backStack)
    }

    @Test
    fun routesWithTheSameBookAreEqual_soTheStackCanBeSavedAndRestored() {
        assertEquals(Details("gb-emma"), Details("gb-emma"))
        assertEquals(UpdateBook("gb-emma"), UpdateBook("gb-emma"))
    }

    // endregion

    // region The queue

    @Test
    fun eventsSentBeforeAnyoneCollects_areStillDelivered() = runTest {
        val navigator = Navigator()

        navigator.navigate(NavigateTo(Dashboard, popCurrent = true))

        assertEquals(NavigateTo(Dashboard, popCurrent = true), navigator.events.first())
    }

    @Test
    fun eachEventIsDeliveredOnce_inOrder() = runTest {
        val navigator = Navigator()
        navigator.navigate(NavigateTo(Details("gb-emma")))
        navigator.navigate(NavigateBack)

        // A second collector (as when the host is recomposed) gets what's left, not a repeat.
        assertEquals(NavigateTo(Details("gb-emma")), navigator.events.first())
        assertEquals(NavigateBack, navigator.events.first())
    }

    // endregion
}
