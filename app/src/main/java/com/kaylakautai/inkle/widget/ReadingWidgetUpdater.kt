package com.kaylakautai.inkle.widget

import android.content.Context
import android.util.Log
import com.kaylakautai.inkle.coroutines.CoroutineDispatcherProvider
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the home screen widget in step with the reader's sessions. While the app's process is
 * alive it watches [FireRepository], writes the days read to the [ReadingWidgetStore] and asks
 * the widget to redraw. [InkleApp][com.kaylakautai.inkle.InkleApp] starts it once.
 *
 * Sessions are only known while the app is running, so a book read on another device shows up on
 * the widget after the app is next opened. Signing out is seen here as the user going away after
 * having been there, which clears the store; a cold start that hasn't loaded the user yet is not
 * mistaken for a sign-out.
 */
@Singleton
class ReadingWidgetUpdater internal constructor(
    private val fireRepository: FireRepository,
    private val store: ReadingWidgetStore,
    private val appSettings: AppSettings,
    private val clock: Clock,
    dispatchers: CoroutineDispatcherProvider,
    private val redrawWidget: suspend () -> Unit
) {

    @Inject
    constructor(
        fireRepository: FireRepository,
        store: ReadingWidgetStore,
        appSettings: AppSettings,
        clock: Clock,
        dispatchers: CoroutineDispatcherProvider,
        @ApplicationContext context: Context
    ) : this(fireRepository, store, appSettings, clock, dispatchers, { refreshReadingWidgets(context) })

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.getDefault())
    private var started = false

    /** The user whose sessions have been asked for: from then on, an empty list means none read. */
    private val sessionsLoadedFor = MutableStateFlow<String?>(null)

    fun start() {
        if (started) return
        started = true
        // The user is known before their sessions: the repository's listener delivers those a
        // moment later, and until then an empty list means nothing. Writing the week in that gap
        // showed a signed-in widget with no days ticked (and on a cold start wiped the days it
        // already had). So ask for them once per user, as the Session tab does, and wait.
        scope.launch {
            fireRepository.user.map { it?.userId }.distinctUntilChanged().collect { userId ->
                if (userId == null) {
                    sessionsLoadedFor.value = null
                    return@collect
                }
                try {
                    fireRepository.fetchSessions(userId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The listener's data is still used, if it arrives.
                    Log.d(TAG, "Fetching sessions for the widget failed: $e")
                }
                sessionsLoadedFor.value = userId
            }
        }
        scope.launch {
            var hadUser = false
            combine(fireRepository.user, fireRepository.sessions, sessionsLoadedFor) { user, sessions, loadedFor ->
                when {
                    user != null -> {
                        hadUser = true
                        // Sessions that exist are proof they've arrived; an empty list only once asked for.
                        if (loadedFor == user.userId || sessions.isNotEmpty()) {
                            WidgetSnapshot(signedIn = true, readDays = sessions.readDays())
                        } else {
                            null
                        }
                    }
                    // Gone after having been here: signed out. Not here yet: still loading.
                    hadUser -> WidgetSnapshot.SignedOut
                    else -> null
                }
            }
                .distinctUntilChanged()
                .collect { snapshot ->
                    if (snapshot == null) return@collect
                    store.save(snapshot, LocalDate.now(clock))
                    redrawWidget()
                }
        }
        scope.launch {
            // Redraw straight away when the reader switches the start of the week in Settings.
            appSettings.weekStart.drop(1).collect { redrawWidget() }
        }
    }

    private fun List<com.kaylakautai.inkle.model.MSession>.readDays(): Set<LocalDate> =
        mapNotNull { session ->
            session.readAt?.let { Instant.ofEpochSecond(it.seconds).atZone(clock.zone).toLocalDate() }
        }.toSet()

    private companion object {
        const val TAG = "ReadingWidgetUpdater"
    }
}
