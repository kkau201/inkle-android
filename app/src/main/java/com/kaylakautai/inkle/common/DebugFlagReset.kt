package com.kaylakautai.inkle.common

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.recap.RecapPromptDismissals
import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapAgreement
import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapCache
import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapQuota
import com.kaylakautai.inkle.ui.user.StampLedger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** One thing the app remembers about what the reader has already seen or agreed to. */
enum class DebugFlag(@StringRes val label: Int) {
    /** The year receipt prompt on Home having been closed or opened. */
    RECAP_PROMPT(R.string.debug_flag_recap_prompt),

    /** Which stamps have already landed on the stamp card. */
    STAMPS(R.string.debug_flag_stamps),

    /** The spoiler and data agreement for chapter summaries. */
    CATCH_UP_AGREEMENT(R.string.debug_flag_catch_up_agreement),

    /** Saved chapter summaries and the day's allowance of new ones. */
    CATCH_UP_USAGE(R.string.debug_flag_catch_up_usage)
}

/**
 * A developer tool, for testing: forgets what the app remembers on this device about what the
 * reader has already seen or agreed to, one [DebugFlag] at a time or all of them, so those
 * first-time experiences can be tried again.
 *
 * Does nothing in a release build. The app's data in Firestore is never touched.
 */
class DebugFlagReset(private val stores: Map<DebugFlag, List<SharedPreferences>>) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        mapOf(
            DebugFlag.RECAP_PROMPT to listOf(RecapPromptDismissals.PREFS_NAME),
            DebugFlag.STAMPS to listOf(StampLedger.PREFS_NAME),
            DebugFlag.CATCH_UP_AGREEMENT to listOf(PrefsRecapAgreement.PREFS_NAME),
            DebugFlag.CATCH_UP_USAGE to listOf(PrefsRecapCache.PREFS_NAME, PrefsRecapQuota.PREFS_NAME)
        ).mapValues { (_, names) -> names.map { context.getSharedPreferences(it, Context.MODE_PRIVATE) } }
    )

    /** Forgets [flag]. Returns false, having done nothing, when this isn't a debug build. */
    fun reset(flag: DebugFlag): Boolean {
        if (!BuildConfig.DEBUG) return false
        stores[flag].orEmpty().forEach { store -> store.edit { clear() } }
        return true
    }

    /** Forgets every flag. Returns false, having done nothing, when this isn't a debug build. */
    fun resetAll(): Boolean {
        if (!BuildConfig.DEBUG) return false
        stores.values.flatten().forEach { store -> store.edit { clear() } }
        return true
    }
}
