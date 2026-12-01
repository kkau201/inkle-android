package com.kaylakautai.inkle.nav

import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject

/**
 * Where navigation requests wait for [InkleNavHost], the one place that acts on them.
 *
 * It's a queue, not a broadcast: a request made while the host isn't collecting (for example
 * during a rotation) is kept and handled afterwards, and it's handled exactly once. It lives as
 * long as the activity does, so a request left over from one launch can't reach the next.
 */
@ActivityRetainedScoped
class Navigator @Inject constructor() {

    private val queue = Channel<NavigationEvent>(Channel.UNLIMITED)

    /** Requests, in order. Meant to be collected by one collector: the nav host. */
    val events: Flow<NavigationEvent> = queue.receiveAsFlow()

    fun navigate(event: NavigationEvent) {
        queue.trySend(event)
    }
}

/**
 * Carries out [event] on this back stack, the last entry being the screen showing.
 * Returns true if the app should close instead: Back on the only screen left.
 */
internal fun MutableList<NavKey>.applyNavigation(event: NavigationEvent): Boolean {
    when (event) {
        NavigateBack -> {
            if (size <= 1) return true
            // Not removeLast(): on API 35+ that resolves to a method older devices don't have.
            removeAt(lastIndex)
        }

        is NavigateTo -> {
            if (event.clearBackStack) clear() else if (event.popCurrent) removeLastOrNull()
            add(event.to)
        }
    }
    return false
}
