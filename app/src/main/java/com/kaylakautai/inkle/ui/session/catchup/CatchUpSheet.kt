package com.kaylakautai.inkle.ui.session.catchup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.BuildConfig
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleOutlinedButton
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk

/**
 * The "Summarise a chapter" sheet: the reader names a chapter, then sees a summary, a spoiler-safe
 * message about why there isn't one, or the publisher's description.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatchUpSheet(
    state: CatchUpUiState,
    book: CatchUpBook,
    onModeChanged: (ChapterMode) -> Unit,
    onInputChanged: (String) -> Unit,
    onScopeChanged: (RecapScope) -> Unit,
    onSummarise: () -> Unit,
    onChangeChapter: () -> Unit,
    onShowPremise: () -> Unit,
    onResetUsage: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp)
        ) {
            Header(book = book)
            when (val result = state.result) {
                CatchUpResult.Asking -> Form(
                    state = state,
                    onModeChanged = onModeChanged,
                    onInputChanged = onInputChanged,
                    onScopeChanged = onScopeChanged,
                    onSummarise = onSummarise
                )
                CatchUpResult.Loading -> Loading()
                is CatchUpResult.Ready -> Ready(result, onChangeChapter, onDismiss)
                is CatchUpResult.Blocked -> Blocked(result, onChangeChapter, onShowPremise)
                is CatchUpResult.Premise -> Premise(result, state.summariesAvailable, onChangeChapter, onDismiss)
                CatchUpResult.Failed -> Failed(onSummarise, onShowPremise)
                CatchUpResult.LimitReached -> LimitReached(onShowPremise, onDismiss)
            }
            // A developer tool, for testing past the daily limit: absent from release builds.
            if (BuildConfig.DEBUG && (state.result == CatchUpResult.Asking || state.result == CatchUpResult.LimitReached)) {
                TextLink(text = stringResource(R.string.catch_up_debug_reset), onClick = onResetUsage)
            }
        }
    }
}

@Composable
private fun Header(book: CatchUpBook) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.catch_up_title),
            color = Ink,
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = book.title,
            color = Muted,
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = stringResource(R.string.catch_up_position, book.place, book.percent),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun Form(
    state: CatchUpUiState,
    onModeChanged: (ChapterMode) -> Unit,
    onInputChanged: (String) -> Unit,
    onScopeChanged: (RecapScope) -> Unit,
    onSummarise: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoicePill(
                text = stringResource(R.string.catch_up_mode_number),
                selected = state.mode == ChapterMode.NUMBER,
                onClick = { onModeChanged(ChapterMode.NUMBER) }
            )
            ChoicePill(
                text = stringResource(R.string.catch_up_mode_title),
                selected = state.mode == ChapterMode.TITLE,
                onClick = { onModeChanged(ChapterMode.TITLE) }
            )
        }
        InkleTextField(
            value = state.input,
            onValueChange = onInputChanged,
            label = stringResource(
                if (state.mode == ChapterMode.NUMBER) R.string.catch_up_field_number else R.string.catch_up_field_title
            ),
            error = if (state.inputError) stringResource(R.string.catch_up_field_error) else null,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (state.mode == ChapterMode.NUMBER) KeyboardType.Number else KeyboardType.Text,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSummarise() }),
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoicePill(
                text = stringResource(R.string.catch_up_scope_chapter),
                selected = state.scope == RecapScope.THIS_CHAPTER,
                onClick = { onScopeChanged(RecapScope.THIS_CHAPTER) }
            )
            ChoicePill(
                text = stringResource(R.string.catch_up_scope_up_to),
                selected = state.scope == RecapScope.UP_TO_CHAPTER,
                onClick = { onScopeChanged(RecapScope.UP_TO_CHAPTER) }
            )
        }
        InkleButton(
            text = stringResource(R.string.catch_up_summarise),
            onClick = onSummarise,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Loading() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = Ink, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Text(
            text = stringResource(R.string.catch_up_loading),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun Ready(result: CatchUpResult.Ready, onChangeChapter: () -> Unit, onDismiss: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.catch_up_read_as, result.readAs),
            color = Ink,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = stringResource(R.string.catch_up_ends_around, result.chapterEndPage),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = result.summary,
            color = Ink,
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = stringResource(R.string.catch_up_label),
            color = Muted,
            style = MaterialTheme.typography.bodySmall
        )
        TextLink(text = stringResource(R.string.catch_up_wrong_chapter), onClick = onChangeChapter)
        InkleButton(
            text = stringResource(R.string.catch_up_got_it),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Blocked(result: CatchUpResult.Blocked, onChangeChapter: () -> Unit, onShowPremise: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = blockedMessage(result),
            color = Ink,
            style = MaterialTheme.typography.bodyLarge
        )
        InkleButton(
            text = stringResource(R.string.catch_up_try_another),
            onClick = onChangeChapter,
            modifier = Modifier.fillMaxWidth()
        )
        InkleOutlinedButton(
            text = stringResource(R.string.catch_up_show_premise),
            onClick = onShowPremise,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Says why a reply was held back without saying anything about the book's later chapters. */
@Composable
private fun blockedMessage(result: CatchUpResult.Blocked): String = when (result.reason) {
    BlockReason.AHEAD_OF_READER ->
        stringResource(R.string.catch_up_blocked_ahead, result.chapterEndPercent ?: 0, result.readerPercent)
    BlockReason.TOO_CLOSE_TO_READER ->
        stringResource(R.string.catch_up_blocked_too_close, result.chapterEndPercent ?: 0, result.readerPercent)
    BlockReason.PAST_CEILING -> stringResource(R.string.catch_up_blocked_ceiling)
    BlockReason.CHAPTER_NOT_FOUND -> stringResource(R.string.catch_up_blocked_not_found)
    BlockReason.LOW_CONFIDENCE -> stringResource(R.string.catch_up_blocked_unsure)
    BlockReason.SUMMARY_LEAKS, BlockReason.SUMMARY_REJECTED -> stringResource(R.string.catch_up_blocked_rejected)
}

@Composable
private fun Premise(
    result: CatchUpResult.Premise,
    summariesAvailable: Boolean,
    onChangeChapter: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!summariesAvailable) {
            Text(
                text = stringResource(R.string.catch_up_unavailable),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Text(
            text = stringResource(R.string.catch_up_premise_title),
            color = Ink,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = result.blurb ?: stringResource(R.string.catch_up_premise_none),
            color = if (result.blurb == null) Muted else Ink,
            style = MaterialTheme.typography.bodyLarge
        )
        if (summariesAvailable) {
            TextLink(text = stringResource(R.string.catch_up_back), onClick = onChangeChapter)
        }
        InkleButton(
            text = stringResource(R.string.catch_up_got_it),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Failed(onTryAgain: () -> Unit, onShowPremise: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.catch_up_failed),
            color = Ink,
            style = MaterialTheme.typography.bodyLarge
        )
        InkleButton(
            text = stringResource(R.string.error_try_again),
            onClick = onTryAgain,
            modifier = Modifier.fillMaxWidth()
        )
        InkleOutlinedButton(
            text = stringResource(R.string.catch_up_show_premise),
            onClick = onShowPremise,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LimitReached(onShowPremise: () -> Unit, onDismiss: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.catch_up_limit_reached),
            color = Ink,
            style = MaterialTheme.typography.bodyLarge
        )
        InkleOutlinedButton(
            text = stringResource(R.string.catch_up_show_premise),
            onClick = onShowPremise,
            modifier = Modifier.fillMaxWidth()
        )
        InkleButton(
            text = stringResource(R.string.catch_up_got_it),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** A pill that is one of a set: filled when chosen. */
@Composable
private fun ChoicePill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (selected) OnInk else Ink,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ink else CardBackground)
            .border(width = if (selected) 0.dp else 1.dp, color = Cover, shape = CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            color = Ink,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 8.dp)
        )
    }
}
