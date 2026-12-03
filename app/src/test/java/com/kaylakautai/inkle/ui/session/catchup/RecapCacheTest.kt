package com.kaylakautai.inkle.ui.session.catchup

import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Month

class RecapCacheTest {

    private val prefs = FakeSharedPreferences()
    private val cache = PrefsRecapCache(prefs)

    private fun reply(summary: String) = ChapterReply("Chapter 1", 10, RecapConfidence.HIGH, summary, 8)

    // region Keys

    @Test
    fun key_isTheVersionTheBookTheChapterAndTheScope() {
        assertEquals(
            "v$CACHE_VERSION|gb-1|n:12|THIS_CHAPTER",
            recapCacheKey("gb-1", ChapterQuery.Number(12), RecapScope.THIS_CHAPTER)
        )
        assertEquals(
            "v$CACHE_VERSION|gb-1|t:the mad tea party|UP_TO_CHAPTER",
            recapCacheKey("gb-1", ChapterQuery.Title("The Mad Tea Party"), RecapScope.UP_TO_CHAPTER)
        )
    }

    @Test
    fun key_repliesKeptUnderAnOlderVersion_areNotServed() {
        // What the cache held before the prompt stopped telling the AI where the reader was.
        cache.put("gb-1|n:12|THIS_CHAPTER", reply("Old, echoed the reader's position."))

        assertNull(cache.get(recapCacheKey("gb-1", ChapterQuery.Number(12), RecapScope.THIS_CHAPTER)))
    }

    @Test
    fun key_aNumberAndATitleThatLooksLikeOne_areDifferent() {
        assertFalse(
            recapCacheKey("gb-1", ChapterQuery.Number(12), RecapScope.THIS_CHAPTER) ==
                recapCacheKey("gb-1", ChapterQuery.Title("12"), RecapScope.THIS_CHAPTER)
        )
    }

    // endregion

    // region Cache

    @Test
    fun cache_whatIsKept_isReadBack() {
        cache.put("a", reply("One."))

        assertEquals(reply("One."), cache.get("a"))
    }

    @Test
    fun cache_somethingNotKept_isNull() {
        assertNull(cache.get("nothing"))
    }

    @Test
    fun cache_keepingAgain_replacesIt() {
        cache.put("a", reply("One."))
        cache.put("a", reply("Two."))

        assertEquals(reply("Two."), cache.get("a"))
    }

    @Test
    fun cache_clear_forgetsEverything() {
        cache.put("a", reply("One."))
        cache.put("b", reply("Two."))

        cache.clear()

        assertNull(cache.get("a"))
        assertNull(cache.get("b"))
        // And it works again afterwards.
        cache.put("c", reply("Three."))
        assertEquals(reply("Three."), cache.get("c"))
    }

    @Test
    fun cache_anEntryThatCannotBeRead_isTreatedAsNone() {
        prefs.edit().putString("reply:a", "not json").apply()

        assertNull(cache.get("a"))
    }

    @Test
    fun cache_pastTheLimit_theOldestAreDropped() {
        repeat(MAX_CACHED_REPLIES + 5) { cache.put("key-$it", reply("Summary $it.")) }

        assertNull(cache.get("key-0"))
        assertNull(cache.get("key-4"))
        assertEquals(reply("Summary 5."), cache.get("key-5"))
        assertEquals(reply("Summary ${MAX_CACHED_REPLIES + 4}."), cache.get("key-${MAX_CACHED_REPLIES + 4}"))
    }

    @Test
    fun cache_askingForAnEntryKeepsItFromBeingTheOldest_onlyWhenItIsKeptAgain() {
        cache.put("first", reply("First."))
        repeat(MAX_CACHED_REPLIES - 1) { cache.put("key-$it", reply("Summary $it.")) }
        cache.put("first", reply("First, again."))
        cache.put("one-more", reply("More."))

        assertEquals(reply("First, again."), cache.get("first"))
        assertNull(cache.get("key-0"))
    }

    // endregion

    // region Daily limit

    private val clock = FakeClock().apply { set(2026, Month.JUNE, 15) }
    private val quota = PrefsRecapQuota(FakeSharedPreferences(), clock)

    @Test
    fun limit_allowsTheDailyNumber_thenNoMore() {
        repeat(DAILY_RECAP_LIMIT) { assertTrue("request ${it + 1}", quota.tryTake()) }

        assertFalse(quota.tryTake())
        assertFalse(quota.tryTake())
    }

    @Test
    fun limit_startsAgainTheNextDay() {
        repeat(DAILY_RECAP_LIMIT) { quota.tryTake() }
        assertFalse(quota.tryTake())

        clock.set(2026, Month.JUNE, 16)

        assertTrue(quota.tryTake())
    }

    @Test
    fun limit_giveBack_returnsOneRequest() {
        repeat(DAILY_RECAP_LIMIT) { quota.tryTake() }
        assertFalse(quota.tryTake())

        quota.giveBack()

        assertTrue(quota.tryTake())
        assertFalse(quota.tryTake())
    }

    @Test
    fun limit_giveBack_withNothingTakenDoesNotGoBelowNone() {
        quota.giveBack()
        quota.giveBack()

        repeat(DAILY_RECAP_LIMIT) { assertTrue("request ${it + 1}", quota.tryTake()) }
        assertFalse(quota.tryTake())
    }

    @Test
    fun limit_giveBack_afterTheDayChanged_leavesTheNewDayAlone() {
        quota.tryTake()
        clock.set(2026, Month.JUNE, 16)
        repeat(DAILY_RECAP_LIMIT) { quota.tryTake() }
        assertFalse(quota.tryTake())

        // A request taken yesterday, given back today, must not hand out an extra one today.
        val yesterdayQuota = PrefsRecapQuota(FakeSharedPreferences(), FakeClock().apply { set(2026, Month.JUNE, 15) })
        yesterdayQuota.tryTake()
        clock.set(2026, Month.JUNE, 17)
        val today = PrefsRecapQuota(FakeSharedPreferences(), clock)
        today.giveBack()

        repeat(DAILY_RECAP_LIMIT) { assertTrue(today.tryTake()) }
        assertFalse(today.tryTake())
    }

    @Test
    fun limit_reset_givesBackTheWholeDay() {
        repeat(DAILY_RECAP_LIMIT) { quota.tryTake() }
        assertFalse(quota.tryTake())

        quota.reset()

        repeat(DAILY_RECAP_LIMIT) { assertTrue("request ${it + 1}", quota.tryTake()) }
        assertFalse(quota.tryTake())
    }

    @Test
    fun limit_isKeptAcrossInstances() {
        val prefs = FakeSharedPreferences()
        repeat(DAILY_RECAP_LIMIT) { PrefsRecapQuota(prefs, clock).tryTake() }

        assertFalse(PrefsRecapQuota(prefs, clock).tryTake())
    }

    // endregion
}
