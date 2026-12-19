package com.kaylakautai.inkle.common

import com.kaylakautai.inkle.testing.FakeSharedPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugFlagResetTest {

    private fun storeWithFlag() = FakeSharedPreferences().apply { edit().putBoolean("flag", true).commit() }

    private val prompt = storeWithFlag()
    private val stamps = storeWithFlag()
    private val cache = storeWithFlag()
    private val quota = storeWithFlag()

    // Unit tests run the debug variant, where the tool is available.
    private val reset = DebugFlagReset(
        mapOf(
            DebugFlag.RECAP_PROMPT to listOf(prompt),
            DebugFlag.STAMPS to listOf(stamps),
            // One flag can be kept in more than one place.
            DebugFlag.CATCH_UP_USAGE to listOf(cache, quota)
        )
    )

    @Test
    fun reset_forgetsOnlyThatFlag() {
        assertTrue(reset.reset(DebugFlag.RECAP_PROMPT))

        assertFalse(prompt.contains("flag"))
        assertTrue(stamps.contains("flag"))
        assertTrue(cache.contains("flag"))
        assertTrue(quota.contains("flag"))
    }

    @Test
    fun reset_aFlagKeptInTwoPlaces_clearsBoth() {
        assertTrue(reset.reset(DebugFlag.CATCH_UP_USAGE))

        assertFalse(cache.contains("flag"))
        assertFalse(quota.contains("flag"))
        assertTrue(prompt.contains("flag"))
    }

    @Test
    fun reset_aFlagWithNothingStored_stillSucceeds() {
        assertTrue(reset.reset(DebugFlag.CATCH_UP_AGREEMENT))
    }

    @Test
    fun resetAll_clearsEveryStore() {
        assertTrue(reset.resetAll())

        listOf(prompt, stamps, cache, quota).forEach { assertFalse(it.contains("flag")) }
    }
}
