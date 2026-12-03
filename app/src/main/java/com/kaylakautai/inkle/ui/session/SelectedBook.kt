package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.components.InkleIconButton
import com.kaylakautai.inkle.ui.session.catchup.catchUpEligible
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted

/**
 * The carousel's selected book: its progress and a row of actions. Its title and author are not
 * repeated here (they're on its cover above), and its journal opens from the cover.
 */
@Composable
internal fun SelectedBook(
    book: MBook,
    sessions: List<MSession>,
    onStartLog: () -> Unit,
    onMarkFinished: () -> Unit,
    onCatchUp: (MBook, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val place = book.readingPlace(sessions)
    val hasReadToday = sessions.hasReadToday()
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        PagesRead(place = place, total = book.pageCount?.takeIf { it > 0 })
        BookActions(
            // Always there for a book that can have a chapter summarised, however long since the last session.
            onCatchUp = if (catchUpEligible(book, place)) ({ onCatchUp(book, place) }) else null,
            onStartLog = onStartLog,
            onMarkFinished = onMarkFinished
        )
        if (hasReadToday) {
            Text(
                text = "✓ " + stringResource(R.string.habit_read_today),
                color = Muted,
                style = MaterialTheme.typography.labelMedium
            )
        }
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

/**
 * A progress bar from the page reached when the length is known, otherwise whichever count there
 * is. It always takes the room of the full progress bar, so the book above and the buttons below
 * stay where they are when swiping between books with and without progress.
 */
@Composable
private fun PagesRead(place: Int, total: Int?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(progressHeight()),
        contentAlignment = Alignment.Center
    ) {
        when {
            total != null && place > 0 -> BookProgress(logged = place, total = total)
            place > 0 -> Text(
                text = stringResource(R.string.session_on_page, place),
                color = Muted,
                style = MaterialTheme.typography.bodyLarge
            )
            total != null -> Text(
                text = stringResource(R.string.home_pages, total),
                color = Muted,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

/**
 * The height of [BookProgress]: its percentage, its bar and its page count, with the gaps between.
 * Worked out from the text styles, so it still fits when the reader's text size is larger.
 */
@Composable
private fun progressHeight(): Dp {
    val typography = MaterialTheme.typography
    return with(LocalDensity.current) {
        lineHeight(typography.titleLarge) + lineHeight(typography.bodyLarge)
    } + ProgressBarHeight + ProgressGap * 2
}

private val ProgressBarHeight = 4.dp
private val ProgressGap = 8.dp

/** The height of one line in [style], falling back to a typical ratio when it sets no line height. */
private fun Density.lineHeight(style: TextStyle): Dp =
    (if (style.lineHeight.isSp) style.lineHeight else style.fontSize * 1.4f).toDp()

@Composable
private fun BookProgress(logged: Int, total: Int) {
    val fraction = (logged.toFloat() / total).coerceIn(0f, 1f)
    val percent = fraction * 100f
    Column(
        modifier = Modifier.fillMaxWidth(0.72f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ProgressGap)
    ) {
        Text(
            text = stringResource(R.string.session_progress, percent),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ProgressBarHeight)
                .clip(CircleShape)
                .background(Cover)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(ProgressBarHeight)
                    .background(Ink)
            )
        }
        Text(
            text = stringResource(R.string.session_progress_of, logged, total),
            color = Muted,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}