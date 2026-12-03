package com.kaylakautai.inkle.testing

import com.kaylakautai.inkle.ui.session.catchup.CatchUpRequest
import com.kaylakautai.inkle.ui.session.catchup.ChapterReply
import com.kaylakautai.inkle.ui.session.catchup.RecapAgreement
import com.kaylakautai.inkle.ui.session.catchup.RecapCache
import com.kaylakautai.inkle.ui.session.catchup.RecapConfidence
import com.kaylakautai.inkle.ui.session.catchup.RecapGenerator
import com.kaylakautai.inkle.ui.session.catchup.RecapQuota
import kotlinx.coroutines.CompletableDeferred

/** A [RecapGenerator] that returns what a test sets and records what it was asked. */
internal class FakeRecapGenerator(override var available: Boolean = true) : RecapGenerator {

    /** Every request received, in order. */
    val requests = mutableListOf<CatchUpRequest>()

    /** What [generate] returns, unless [failure] is set. */
    var reply: ChapterReply = cleanReply()

    /** When set, [generate] throws it. */
    var failure: Exception? = null

    /** When set, [generate] waits for it before replying, to test a request still in progress. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun generate(request: CatchUpRequest): ChapterReply {
        requests += request
        gate?.await()
        failure?.let { throw it }
        return reply
    }

    companion object {
        /** A reply that passes every check for a reader at 47%. */
        fun cleanReply() = ChapterReply(
            matchedChapter = "Chapter 12, The Mad Tea Party",
            chapterEndPercent = 38,
            confidence = RecapConfidence.HIGH,
            summary = "Alice sits down at a tea party with the Hatter and the March Hare.",
            latestEventPercent = 38
        )
    }
}

/** A [RecapAgreement] held in memory. */
internal class FakeRecapAgreement(override var agreed: Boolean = false) : RecapAgreement

/** A [RecapCache] held in memory. */
internal class FakeRecapCache : RecapCache {
    val entries = mutableMapOf<String, ChapterReply>()

    override fun get(key: String): ChapterReply? = entries[key]

    override fun put(key: String, reply: ChapterReply) {
        entries[key] = reply
    }

    override fun clear() {
        entries.clear()
    }
}

/** A [RecapQuota] that allows [allowed] more requests. */
internal class FakeRecapQuota(var allowed: Int = Int.MAX_VALUE) : RecapQuota {
    var taken = 0
        private set

    override fun tryTake(): Boolean {
        if (allowed <= 0) return false
        allowed--
        taken++
        return true
    }

    override fun giveBack() {
        if (taken == 0) return
        // Unlimited stays unlimited (adding one would overflow).
        if (allowed != Int.MAX_VALUE) allowed++
        taken--
    }

    override fun reset() {
        allowed = Int.MAX_VALUE
        taken = 0
    }
}
