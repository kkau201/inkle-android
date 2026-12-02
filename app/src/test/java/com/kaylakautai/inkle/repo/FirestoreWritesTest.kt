package com.kaylakautai.inkle.repo

import android.util.Log
import com.kaylakautai.inkle.testing.PendingTask
import com.kaylakautai.inkle.testing.immediateTask
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [awaitWrite] runs on virtual time, so the 5s confirm timeout is exact and costs no real waiting.
 */
class FirestoreWritesTest {

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>(), any<Throwable>()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    /**
     * Coroutines may copy an exception when it crosses a suspension boundary (stack trace recovery
     * in debug builds), so compare its type and message, not its identity.
     */
    private fun assertRejectedWith(message: String, thrown: Throwable?) {
        assertTrue("expected IllegalStateException, got $thrown", thrown is IllegalStateException)
        assertEquals(message, thrown?.message)
    }

    @Test
    fun offline_reportsSavedOfflineAtOnce_withoutWaitingForTheServer() = runTest {
        val pending = PendingTask<String>()

        assertEquals(WriteResult.SAVED_OFFLINE, pending.task.awaitWrite(online = false))
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun online_serverConfirmsWithinFiveSeconds_isSaved() = runTest {
        val pending = PendingTask<String>()
        val outcome = async { pending.task.awaitWrite(online = true) }

        advanceTimeBy(2_000L)
        runCurrent()
        assertFalse(outcome.isCompleted)
        pending.succeed("ok")

        assertEquals(WriteResult.SAVED, outcome.await())
    }

    @Test
    fun online_noConfirmationBy5Seconds_isTreatedAsSavedOffline() = runTest {
        val pending = PendingTask<String>()
        val outcome = async { pending.task.awaitWrite(online = true) }

        advanceTimeBy(4_999L)
        runCurrent()
        assertFalse("still waiting just before the timeout", outcome.isCompleted)

        advanceTimeBy(1L)
        runCurrent()
        assertTrue("timed out at exactly 5s", outcome.isCompleted)
        assertEquals(WriteResult.SAVED_OFFLINE, outcome.await())
        assertEquals(5_000L, testScheduler.currentTime)
    }

    @Test
    fun online_serverRejectsBeforeTheTimeout_theErrorPropagates() = runTest {
        val pending = PendingTask<String>()
        val rejection = IllegalStateException("PERMISSION_DENIED")
        val outcome = async { runCatching { pending.task.awaitWrite(online = true) } }

        advanceTimeBy(1_000L)
        runCurrent()
        pending.fail(rejection)

        assertRejectedWith("PERMISSION_DENIED", outcome.await().exceptionOrNull())
    }

    @Test
    fun online_alreadyConfirmed_isSaved() = runTest {
        assertEquals(WriteResult.SAVED, immediateTask("ok").awaitWrite(online = true))
    }

    @Test
    fun online_alreadyRejected_throwsTheError() = runTest {
        val rejection = IllegalStateException("PERMISSION_DENIED")

        val thrown = runCatching {
            immediateTask<String>(error = rejection).awaitWrite(online = true)
        }.exceptionOrNull()

        assertRejectedWith("PERMISSION_DENIED", thrown)
    }

    @Test
    fun offline_writeRejectedLaterWhenItSyncs_isLoggedNotThrown() = runTest {
        val pending = PendingTask<String>()
        val rejection = IllegalStateException("rules")

        assertEquals(WriteResult.SAVED_OFFLINE, pending.task.awaitWrite(online = false))
        pending.fail(rejection)

        verify { Log.w("FirestoreWrites", "A write saved offline failed to sync", rejection) }
    }

    @Test
    fun timedOutWrite_rejectedLaterWhenItSyncs_isLoggedNotThrown() = runTest {
        val pending = PendingTask<String>()
        val rejection = IllegalStateException("rules")
        val outcome = async { pending.task.awaitWrite(online = true) }

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(WriteResult.SAVED_OFFLINE, outcome.await())

        pending.fail(rejection)

        verify { Log.w("FirestoreWrites", "A write saved offline failed to sync", rejection) }
    }
}
