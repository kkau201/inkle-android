package com.kaylakautai.inkle.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.kaylakautai.inkle.coroutines.CoroutineDispatcherProvider
import com.kaylakautai.inkle.repo.FireRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
    private val clock: Clock,
    dispatchers: CoroutineDispatcherProvider,
    private val redrawWidget: suspend () -> Unit
) {

    @Inject
    constructor(
        fireRepository: FireRepository,
        store: ReadingWidgetStore,
        clock: Clock,
        dispatchers: CoroutineDispatcherProvider,
        @ApplicationContext context: Context
    ) : this(fireRepository, store, clock, dispatchers, { ReadingWidget().updateAll(context) })

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.getDefault())
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            var hadUser = false
            combine(fireRepository.user, fireRepository.sessions) { user, sessions ->
                when {
                    user != null -> {
                        hadUser = true
                        WidgetSnapshot(signedIn = true, readDays = sessions.readDays())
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
    }

    private fun List<com.kaylakautai.inkle.model.MSession>.readDays(): Set<LocalDate> =
        mapNotNull { session ->
            session.readAt?.let { Instant.ofEpochSecond(it.seconds).atZone(clock.zone).toLocalDate() }
        }.toSet()
}
