package com.kaylakautai.inkle.nav

import androidx.navigation3.runtime.NavKey

/** What a ViewModel asks navigation to do. [InkleNavHost] carries it out. */
sealed interface NavigationEvent

data object NavigateBack : NavigationEvent

/**
 * @param popCurrent remove the current screen before navigating.
 * @param clearBackStack remove every screen before navigating, so [to] becomes the only entry
 *   and Back exits the app (e.g. after logout).
 */
data class NavigateTo(
    val to: NavKey,
    val popCurrent: Boolean = false,
    val clearBackStack: Boolean = false
) : NavigationEvent
