package com.kaylakautai.inkle.ui.session.catchup

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.BaseViewModel
import com.kaylakautai.inkle.common.ViewModelServices
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.repo.BookRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.ui.components.DialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The "Summarise a chapter" sheet on the Session screen. The reader names a chapter they have
 * read; the AI's report of where it ends is checked against where the reader really is (see
 * [checkReply]) before any summary is shown. Where the AI can't be used, or a reply is held
 * back, the publisher's description is the safe thing to show.
 */
@HiltViewModel
internal class CatchUpViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val generator: RecapGenerator,
    private val agreement: RecapAgreement,
    private val cache: RecapCache,
    private val quota: RecapQuota,
    private val appSettings: AppSettings,
    services: ViewModelServices
) : BaseViewModel(services) {

    val uiState: StateFlow<CatchUpUiState>
        field: MutableStateFlow<CatchUpUiState> = MutableStateFlow(
            CatchUpUiState(enabled = appSettings.aiSummariesEnabled.value)
        )

    private var job: Job? = null

    init {
        viewModelScope.launch {
            appSettings.aiSummariesEnabled.collect { enabled ->
                if (!enabled) job?.cancel()
                uiState.update { state ->
                    if (enabled) state.copy(enabled = true) else CatchUpUiState(enabled = false)
                }
            }
        }
    }

    /**
     * The "Summarise a chapter" link was tapped for [book], with the reader on [place]. The first
     * time, the reader is warned about spoilers and the data sent, and must agree to go on.
     */
    fun onOpen(book: MBook, place: Int) {
        if (!appSettings.aiSummariesEnabled.value) return
        if (!catchUpEligible(book, place)) return
        val bookId = book.googleBookId ?: return
        val pageCount = book.pageCount ?: return
        val opened = CatchUpBook(
            bookId = bookId,
            title = book.title.orEmpty(),
            authors = book.authors.orEmpty(),
            pageCount = pageCount,
            place = place
        )
        if (generator.available && !agreement.agreed) {
            showAgreementDialog(opened)
        } else {
            openSheet(opened)
        }
    }

    private fun showAgreementDialog(book: CatchUpBook) {
        showDialog(
            DialogState(
                title = getString(R.string.catch_up_agreement_title),
                message = getString(R.string.catch_up_agreement_message),
                primaryButtonText = getString(R.string.catch_up_agreement_agree),
                onPrimaryClick = {
                    agreement.agreed = true
                    dismissDialog()
                    openSheet(book)
                },
                secondaryButtonText = getString(R.string.catch_up_agreement_not_now),
                onSecondaryClick = { dismissDialog() },
                onDismissRequest = { dismissDialog() }
            )
        )
    }

    private fun openSheet(book: CatchUpBook) {
        job?.cancel()
        uiState.value = CatchUpUiState(
            enabled = appSettings.aiSummariesEnabled.value,
            book = book,
            summariesAvailable = generator.available
        )
    }

    fun onModeChanged(mode: ChapterMode) {
        uiState.update { it.copy(mode = mode, input = "", inputError = false) }
    }

    fun onInputChanged(raw: String) {
        uiState.update { it.copy(input = cleanChapterInput(it.mode, raw), inputError = false) }
    }

    fun onScopeChanged(scope: RecapScope) {
        uiState.update { it.copy(scope = scope) }
    }

    /** Summarise was tapped. */
    fun onSummarise() {
        if (!appSettings.aiSummariesEnabled.value) return
        val state = uiState.value
        val book = state.book ?: return
        if (state.result == CatchUpResult.Loading) return
        val chapter = parseChapterInput(state.mode, state.input)
        if (chapter == null) {
            uiState.update { it.copy(inputError = true) }
            return
        }
        job?.cancel()
        uiState.update { it.copy(result = CatchUpResult.Loading, inputError = false) }
        job = viewModelScope.launch {
            if (!generator.available) {
                setResult(CatchUpResult.Premise(fetchBlurb(book.bookId)))
                return@launch
            }
            val reply = replyFor(book, chapter, state.scope) ?: return@launch
            setResult(
                when (val check = checkReply(reply, book.place, book.pageCount)) {
                    is ReplyCheck.Allowed -> CatchUpResult.Ready(
                        readAs = reply.matchedChapter.orEmpty().trim(),
                        chapterEndPage = check.chapterEndPage,
                        summary = reply.summary.trim()
                    )
                    is ReplyCheck.Blocked -> CatchUpResult.Blocked(
                        reason = check.reason,
                        chapterEndPercent = check.chapterEndPercent,
                        readerPercent = check.readerPercent
                    )
                }
            )
        }
    }

    /**
     * The AI's reply for [chapter]: the one already fetched if there is one (free), otherwise a new
     * request if today's allowance has room. Null, after showing why, if there is none.
     */
    private suspend fun replyFor(book: CatchUpBook, chapter: ChapterQuery, scope: RecapScope): ChapterReply? {
        val key = recapCacheKey(book.bookId, chapter, scope)
        cache.get(key)?.let { return it }
        if (!quota.tryTake()) {
            setResult(CatchUpResult.LimitReached)
            return null
        }
        val request = CatchUpRequest(
            title = book.title,
            authors = book.authors,
            blurb = fetchBlurb(book.bookId),
            chapter = chapter,
            scope = scope
        )
        return try {
            // Kept even if the checks hold it back, so asking again doesn't spend another request.
            generator.generate(request).also { cache.put(key, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't get a chapter summary", e)
            // No summary came back, so it doesn't count against today's allowance. (A reply the
            // checks hold back does: that was a real answer, and it is kept.)
            quota.giveBack()
            setResult(CatchUpResult.Failed)
            null
        }
    }

    /** "Change it" or "Try another chapter": back to the form, keeping what was typed. */
    fun onChangeChapter() {
        job?.cancel()
        setResult(CatchUpResult.Asking)
    }

    /** The publisher's description, offered when a summary isn't available. */
    fun onShowPremise() {
        val book = uiState.value.book ?: return
        job?.cancel()
        setResult(CatchUpResult.Loading)
        job = viewModelScope.launch { setResult(CatchUpResult.Premise(fetchBlurb(book.bookId))) }
    }

    /**
     * Debug builds only: forgets the kept summaries and gives back today's allowance, to test the
     * feature past the daily limit. Does nothing in a release build.
     */
    fun onResetUsage() {
        if (!BuildConfig.DEBUG) return
        quota.reset()
        cache.clear()
        if (uiState.value.result == CatchUpResult.LimitReached) setResult(CatchUpResult.Asking)
    }

    /** The sheet was closed. */
    fun onDismiss() {
        job?.cancel()
        uiState.value = CatchUpUiState(enabled = appSettings.aiSummariesEnabled.value)
    }

    private fun setResult(result: CatchUpResult) = uiState.update { it.copy(result = result) }

    /** The publisher's description as plain text, or null if there isn't one or it can't be fetched. */
    private suspend fun fetchBlurb(bookId: String): String? = try {
        val result = bookRepository.getBookInfo(bookId).first { it !is RemoteResult.Loading }
        (result as? RemoteResult.Success)?.data?.description
            ?.let { stripHtml(it) }
            ?.takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't get the description", e)
        null
    }

    private companion object {
        const val TAG = "CatchUpViewModel"
    }
}
