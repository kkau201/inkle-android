package com.kaylakautai.inkle.ui.session.catchup

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * Replies already fetched, so asking again for the same chapter costs nothing. What is kept is the
 * AI's raw reply, not what was shown: the checks in [checkReply] run again each time, against the
 * reader's position at that moment.
 */
internal interface RecapCache {
    fun get(key: String): ChapterReply?

    fun put(key: String, reply: ChapterReply)

    /** Forgets every kept reply. Only the debug reset uses this. */
    fun clear()
}

/**
 * Changed whenever the prompt or the schema changes in a way that makes older replies wrong, so
 * they are not served again. (Version 2: the prompt used to tell the AI how far the reader was,
 * and it repeated that back as the chapter's end.)
 */
internal const val CACHE_VERSION = 2

/** The key for a chapter request: the cache version, the book, the chapter as named, and the scope. */
internal fun recapCacheKey(bookId: String, chapter: ChapterQuery, scope: RecapScope): String {
    val named = when (chapter) {
        is ChapterQuery.Number -> "n:${chapter.value}"
        is ChapterQuery.Title -> "t:${chapter.text.lowercase()}"
    }
    return "v$CACHE_VERSION|$bookId|$named|$scope"
}

internal const val MAX_CACHED_REPLIES = 30

/** Kept on the device only; the oldest replies are dropped past [MAX_CACHED_REPLIES]. */
internal class PrefsRecapCache(private val prefs: SharedPreferences) : RecapCache {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    override fun get(key: String): ChapterReply? =
        prefs.getString(entryKey(key), null)?.let { stored ->
            try {
                parseChapterReply(stored)
            } catch (e: Exception) {
                // An entry that can't be read is as good as none.
                null
            }
        }

    override fun put(key: String, reply: ChapterReply) {
        val order = (prefs.getString(KEY_ORDER, "").orEmpty().split(SEPARATOR).filter { it.isNotEmpty() } - key) + key
        val dropped = order.dropLast(MAX_CACHED_REPLIES)
        prefs.edit {
            putString(entryKey(key), reply.toJson())
            dropped.forEach { remove(entryKey(it)) }
            putString(KEY_ORDER, order.takeLast(MAX_CACHED_REPLIES).joinToString(SEPARATOR))
        }
    }

    override fun clear() {
        prefs.edit { clear() }
    }

    private fun entryKey(key: String) = "reply:$key"

    internal companion object {
        const val PREFS_NAME = "recap_cache"
        const val KEY_ORDER = "order"
        const val SEPARATOR = "\n"
    }
}

/**
 * How many new AI requests may be made today, so a busy day (or a bug) can't use up the free
 * tier, which is shared by every user of the project. Replies from the cache don't count.
 */
internal interface RecapQuota {
    /** Takes one request from today's allowance and returns true, or false if none is left. */
    fun tryTake(): Boolean

    /**
     * Gives back a request taken by [tryTake] that got no reply (the AI couldn't be reached, or
     * failed), so a failure doesn't use up the day's allowance. Does nothing if none was taken
     * today.
     */
    fun giveBack()

    /** Gives back the whole day's allowance. Only the debug reset uses this. */
    fun reset()
}

/** A few a day, per device. */
internal const val DAILY_RECAP_LIMIT = 10

internal class PrefsRecapQuota(
    private val prefs: SharedPreferences,
    private val clock: Clock
) : RecapQuota {

    @Inject
    constructor(@ApplicationContext context: Context, clock: Clock) :
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), clock)

    override fun tryTake(): Boolean {
        val today = LocalDate.now(clock).toString()
        val used = if (prefs.getString(KEY_DAY, null) == today) prefs.getInt(KEY_USED, 0) else 0
        if (used >= DAILY_RECAP_LIMIT) return false
        prefs.edit {
            putString(KEY_DAY, today)
            putInt(KEY_USED, used + 1)
        }
        return true
    }

    override fun giveBack() {
        val today = LocalDate.now(clock).toString()
        // A new day starts from nothing used, so there is nothing left to give back from before.
        if (prefs.getString(KEY_DAY, null) != today) return
        val used = prefs.getInt(KEY_USED, 0)
        if (used > 0) prefs.edit { putInt(KEY_USED, used - 1) }
    }

    override fun reset() {
        prefs.edit { clear() }
    }

    internal companion object {
        const val PREFS_NAME = "recap_quota"
        const val KEY_DAY = "day"
        const val KEY_USED = "used"
    }
}
