package com.kaylakautai.inkle.ui.session.catchup

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Asks an AI for a chapter summary. An interface so the ViewModel can be tested without a
 * network or an SDK, as with the scanners.
 */
internal interface RecapGenerator {
    /** Whether this build can produce summaries. When false, only the publisher's description is offered. */
    val available: Boolean

    /** The AI's reply for [request]. Throws if the AI can't be reached or its reply can't be read. */
    suspend fun generate(request: CatchUpRequest): ChapterReply
}

/**
 * The generator until an AI service is connected: it produces nothing, so the sheet offers the
 * publisher's description instead. Replaced by the real one once AI Logic and App Check are set
 * up (a console step).
 */
internal class UnavailableRecapGenerator @Inject constructor() : RecapGenerator {
    override val available: Boolean = false

    override suspend fun generate(request: CatchUpRequest): ChapterReply =
        throw IllegalStateException("No AI service is connected")
}

/**
 * Whether the reader has agreed to the warning shown before the first summary: that the book's
 * title, author and typed chapter go to an AI service, and that a summary may contain spoilers.
 */
internal interface RecapAgreement {
    var agreed: Boolean
}

/** Kept on the device only: the app backs up nothing, so it is asked again on a new phone. */
internal class PrefsRecapAgreement @Inject constructor(
    @ApplicationContext context: Context
) : RecapAgreement {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override var agreed: Boolean
        get() = prefs.getBoolean(KEY_AGREED, false)
        set(value) = prefs.edit { putBoolean(KEY_AGREED, value) }

    internal companion object {
        const val PREFS_NAME = "recap_agreement"
        const val KEY_AGREED = "agreed"
    }
}
