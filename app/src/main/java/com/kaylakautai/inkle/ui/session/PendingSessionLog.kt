package com.kaylakautai.inkle.ui.session

import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * A one-shot request from another screen (such as Book Details) to jump to the Session tab for a
 * specific book and open the log-session dialog. Lives as long as the activity, matching
 * [com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab].
 */
@ActivityRetainedScoped
class PendingSessionLog @Inject constructor() {

    val requestedBookId: StateFlow<String?>
        field = MutableStateFlow<String?>(null)

    fun request(bookId: String) {
        requestedBookId.value = bookId
    }

    /** The request has been acted on. */
    fun clear() {
        requestedBookId.value = null
    }
}
