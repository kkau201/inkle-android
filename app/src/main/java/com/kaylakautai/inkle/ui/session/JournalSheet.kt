package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.details.update.parseFinishedOn
import com.kaylakautai.inkle.ui.details.update.readableLabel
import com.kaylakautai.inkle.ui.theme.Muted

/**
 * A book's journal in a sheet over the Session screen, opened by tapping the book, so the screen
 * itself stays quiet: every session logged for the book, newest first, each day's date shown once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JournalSheet(
    sessions: List<MSession>,
    onRemove: (MSession) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Opens at full height (a journal can be long), not half-open.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppPadding)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.session_journal),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    // A book with nothing logged still opens its journal, to say so.
                    text = if (sessions.isEmpty()) {
                        stringResource(R.string.session_empty_title)
                    } else {
                        pluralStringResource(R.plurals.session_journal_count, sessions.size, sessions.size)
                    },
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            sessionsByDay(sessions).forEach { day ->
                // The date is shown once; the day's sessions sit under it.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val date = day.readOn?.let { parseFinishedOn(it)?.readableLabel() } ?: day.readOn
                    if (!date.isNullOrBlank()) {
                        Text(
                            text = date,
                            color = Muted,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    day.sessions.forEach { session ->
                        SessionCard(session = session, onRemove = { onRemove(session) })
                    }
                }
            }
        }
    }
}

private val AppPadding = 24.dp

@Composable
private fun SessionCard(
    session: MSession,
    onRemove: () -> Unit
) {
    BorderedCard(spacing = 4.dp) {
        Text(
            text = session.title.orEmpty(),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge
        )
        session.pages?.let { pages ->
            Text(
                // Older sessions don't know the page they ended on.
                text = session.endPage?.let { end ->
                    pluralStringResource(R.plurals.session_pages_read_to, pages, pages, end)
                } ?: pluralStringResource(R.plurals.session_pages_read, pages, pages),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        session.note?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                text = note,
                color = Muted,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Text(
            text = stringResource(R.string.session_remove),
            color = Muted,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .padding(top = 8.dp)
                .clickable(onClick = onRemove)
        )
    }
}
