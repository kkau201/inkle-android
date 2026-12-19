package com.kaylakautai.inkle.ui.dashboard

import android.content.Intent
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Opening the app on a particular tab from outside it, such as from the home screen widget: the
 * intent carries the tab's [linkKey] in [EXTRA_OPEN_TAB], `MainActivity` hands it to
 * [PendingDashboardTab], and the Dashboard shows that tab.
 */
const val EXTRA_OPEN_TAB = "com.kaylakautai.inkle.extra.OPEN_TAB"

/**
 * The tab's name in an intent. Written out rather than taken from the class name, which release
 * builds rename, and which would break links already placed on a home screen.
 */
fun DashboardTab.linkKey(): String = when (this) {
    DashboardTab.Home -> "home"
    DashboardTab.Session -> "session"
    DashboardTab.Search -> "search"
    DashboardTab.Profile -> "profile"
}

/** The tab with this [linkKey], or null for no key or one this version doesn't know. */
fun dashboardTabForLinkKey(key: String?): DashboardTab? =
    DashboardTab.values().firstOrNull { it.linkKey() == key }

/** The tab this intent asks to open, if any. */
fun Intent.requestedDashboardTab(): DashboardTab? = dashboardTabForLinkKey(getStringExtra(EXTRA_OPEN_TAB))

/**
 * A request, from outside the Dashboard, to show [DashboardTab]. It waits here until the
 * Dashboard's ViewModel takes it, so it works whether the Dashboard already exists (the app was
 * running) or is only about to (the app was started by the link). Lives as long as the activity,
 * so a request left over from one launch can't reach the next.
 */
@ActivityRetainedScoped
class PendingDashboardTab @Inject constructor() {

    val requested: StateFlow<DashboardTab?>
        field = MutableStateFlow<DashboardTab?>(null)

    fun request(tab: DashboardTab) {
        requested.value = tab
    }

    /** The request has been acted on. */
    fun clear() {
        requested.value = null
    }
}
