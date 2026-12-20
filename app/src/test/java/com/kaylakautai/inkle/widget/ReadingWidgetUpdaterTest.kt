package com.kaylakautai.inkle.widget

import com.google.firebase.Timestamp
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.MUser
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.settings.WeekStart
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.MainDispatcherRule
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestDispatcherProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.time.Month
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What the home screen widget is told as the reader's sessions change. */
class ReadingWidgetUpdaterTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val clock = FakeClock().apply { set(2026, Month.DECEMBER, 16) }
    private val today = LocalDate.of(2026, 12, 16)

    private val user = MutableStateFlow<MUser?>(null)
    private val sessions = MutableStateFlow<List<MSession>>(emptyList())
    private val fireRepository = mockk<FireRepository>().also {
        every { it.user } returns user
        every { it.sessions } returns sessions
        // By default the sessions are asked for and answered at once; tests that care hold it back.
        coEvery { it.fetchSessions(any()) } returns emptyList()
    }
    private val store = ReadingWidgetStore(FakeSharedPreferences())
    private val appSettings = AppSettings(FakeSharedPreferences())
    private var redraws = 0

    private fun startUpdater() = ReadingWidgetUpdater(
        fireRepository,
        store,
        appSettings,
        clock,
        TestDispatcherProvider(mainDispatcherRule.testDispatcher)
    ) { redraws++ }.also { it.start() }

    private fun sessionOn(year: Int, month: Month, day: Int) =
        TestData.session.copy(readAt = FakeClock.timestampAt(year, month, day))

    @Test
    fun beforeTheUserHasLoaded_nothingIsWrittenOrRedrawn() {
        startUpdater()

        // A cold start looks like no user for a moment; it must not wipe what the widget shows.
        assertEquals(WidgetSnapshot.SignedOut, store.load())
        assertEquals(0, redraws)
    }

    @Test
    fun changingStartOfWeekInSettings_redrawsTheWidget() {
        startUpdater()

        appSettings.setWeekStart(WeekStart.SUNDAY)

        assertEquals(1, redraws)
    }

    @Test
    fun onceTheUserIsLoaded_theDaysReadAreSavedAndTheWidgetRedrawn() {
        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 15), sessionOn(2026, Month.DECEMBER, 16))
        startUpdater()

        user.value = TestData.profile

        assertEquals(setOf(today, today.minusDays(1)), store.load().readDays)
        assertEquals(true, store.load().signedIn)
        assertEquals(1, redraws)
    }

    @Test
    fun aNewSession_updatesTheDaysAndRedraws() {
        user.value = TestData.profile
        startUpdater()

        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16))

        assertEquals(setOf(today), store.load().readDays)
        assertEquals(2, redraws)
    }

    @Test
    fun aSecondSessionOnTheSameDay_changesNothingSoDoesNotRedraw() {
        user.value = TestData.profile
        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16))
        startUpdater()
        val before = redraws

        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16), sessionOn(2026, Month.DECEMBER, 16))

        assertEquals(before, redraws)
    }

    @Test
    fun signingOut_clearsTheWidget() {
        user.value = TestData.profile
        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16))
        startUpdater()

        user.value = null
        sessions.value = emptyList()

        assertEquals(WidgetSnapshot.SignedOut, store.load())
    }

    @Test
    fun startingTwice_doesNotWatchTwice() {
        user.value = TestData.profile
        val updater = startUpdater()
        val before = redraws

        updater.start()
        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16))

        assertEquals(before + 1, redraws)
    }

    @Test
    fun theUserArrivingBeforeTheirSessions_writesNothingUntilTheyAreAsked() {
        val answer = CompletableDeferred<List<MSession>>()
        coEvery { fireRepository.fetchSessions(any()) } coAnswers { answer.await() }
        startUpdater()

        user.value = TestData.profile

        // No days yet: a week of nothing would be wrong, so nothing is written.
        assertEquals(WidgetSnapshot.SignedOut, store.load())
        assertEquals(0, redraws)

        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16))
        answer.complete(sessions.value)

        assertEquals(setOf(today), store.load().readDays)
    }

    @Test
    fun daysAlreadyOnTheWidget_areNotWipedWhileTheUsersSessionsLoad() {
        store.save(WidgetSnapshot(signedIn = true, readDays = setOf(today)), today)
        val answer = CompletableDeferred<List<MSession>>()
        coEvery { fireRepository.fetchSessions(any()) } coAnswers { answer.await() }
        startUpdater()

        // A cold start: the user loads first and the sessions list is still empty.
        user.value = TestData.profile

        assertEquals(setOf(today), store.load().readDays)
        assertEquals(0, redraws)
    }

    @Test
    fun aUserWithNoSessionsAtAll_isShownOnceTheyHaveBeenAsked() {
        user.value = TestData.profile
        startUpdater()

        assertEquals(WidgetSnapshot(signedIn = true, readDays = emptySet()), store.load())
    }

    @Test
    fun ifAskingForSessionsFails_theWidgetStillShowsWhatTheListenerHas() {
        coEvery { fireRepository.fetchSessions(any()) } throws RuntimeException("offline")
        sessions.value = listOf(sessionOn(2026, Month.DECEMBER, 16))
        user.value = TestData.profile

        startUpdater()

        assertEquals(setOf(today), store.load().readDays)
    }

    @Test
    fun theSessionsAreAskedForOncePerUser() {
        user.value = TestData.profile
        startUpdater()

        user.value = TestData.profile.copy(displayName = "Renamed")

        coVerify(exactly = 1) { fireRepository.fetchSessions(TestData.UID) }
    }

    @Test
    fun signingInAgainAsTheSameUser_waitsForTheirSessionsAgain() {
        user.value = TestData.profile
        startUpdater()
        user.value = null
        sessions.value = emptyList()
        val answer = CompletableDeferred<List<MSession>>()
        coEvery { fireRepository.fetchSessions(any()) } coAnswers { answer.await() }

        user.value = TestData.profile

        // Signed out, and not yet back with their days: nothing says they have read nothing.
        assertEquals(WidgetSnapshot.SignedOut, store.load())
        answer.complete(emptyList())
        assertEquals(true, store.load().signedIn)
    }

    @Test
    fun aSessionWithoutADate_isIgnored() {
        user.value = TestData.profile
        startUpdater()

        sessions.value = listOf(TestData.session.copy(readAt = null as Timestamp?))

        assertEquals(emptySet<LocalDate>(), store.load().readDays)
    }
}
