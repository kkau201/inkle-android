package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.components.InkleIconButton
import com.kaylakautai.inkle.ui.session.catchup.catchUpEligible

/**
 * The actions for the carousel's selected book. Its title, author, and reading progress sit on
 * its cover above, and its journal opens from tapping the cover.
 */
@Composable
internal fun SelectedBook(
    book: MBook,
    sessions: List<MSession>,
    catchUpEnabled: Boolean,
    onStartLog: () -> Unit,
    onMarkFinished: () -> Unit,
    onCatchUp: (MBook, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val place = book.readingPlace(sessions)
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        BookActions(
            // Always there for a book that can have a chapter summarised, unless turned off in Settings.
            onCatchUp = if (catchUpEnabled && catchUpEligible(book, place)) ({ onCatchUp(book, place) }) else null,
            onStartLog = onStartLog,
            onMarkFinished = onMarkFinished
        )
    }
}

/** A row of round icon buttons: log a session (the main one, in the middle), and the quieter others. */
@Composable
private fun BookActions(
    onCatchUp: (() -> Unit)?,
    onStartLog: () -> Unit,
    onMarkFinished: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        onCatchUp?.let {
            InkleIconButton(
                icon = Icons.Rounded.AutoAwesome,
                label = stringResource(R.string.catch_up_link),
                onClick = it,
                size = 44.dp
            )
        }
        InkleIconButton(
            icon = Icons.Rounded.EditNote,
            label = stringResource(R.string.session_log),
            onClick = onStartLog,
            filled = true,
            size = 56.dp
        )
        InkleIconButton(
            icon = Icons.Rounded.Check,
            label = stringResource(R.string.session_finish_confirm),
            onClick = onMarkFinished,
            size = 44.dp
        )
    }
}
