package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.observeLifecycle
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.nav.Journal
import com.kaylakautai.inkle.ui.components.InkleAppBarNav
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.components.shelfSwatches
import com.kaylakautai.inkle.ui.details.update.parseFinishedOn
import com.kaylakautai.inkle.ui.details.update.readableLabel
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted

/** Full-screen reading journal for a single book, opened from Book Details. */
@Composable
fun JournalScreen(
    route: Journal,
    viewModel: JournalViewModel = hiltViewModel<JournalViewModel, JournalViewModel.Factory>(
        creationCallback = { factory -> factory.create(route) }
    ),
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(lifecycleOwner) {
        viewModel.onLoad()
    }
    viewModel.observeLifecycle(lifecycleOwner)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
        topBar = {
            InkleAppBarNav(
                backgroundColor = MaterialTheme.colorScheme.background,
                navIconTint = Ink,
                onNavIconClick = viewModel::navigateBack
            )
        }
    ) { padding ->
        uiState.book?.let { book ->
            val cloth = shelfSwatches(listOf(book.shelfKey())).first().cloth
            JournalContent(
                book = book,
                cloth = cloth,
                sessions = uiState.sessions,
                onLogSession = if (uiState.isReading) viewModel::onLogSessionClick else null,
                onRemove = if (uiState.isReading) viewModel::onRemoveSession else null,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun JournalContent(
    book: MBook,
    cloth: Color,
    sessions: List<MSession>,
    onLogSession: (() -> Unit)?,
    onRemove: ((MSession) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val days = sessionsByDay(sessions)
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing)
            .padding(top = 8.dp)
            .navigationBarsPadding()
            .padding(bottom = 28.dp)
    ) {
        JournalHeader(book = book)
        if (sessions.isEmpty()) {
            EmptyJournalCard(onLogSession = onLogSession)
        } else {
            JournalSummaryStrip(
                sessionCount = sessions.size,
                totalPages = sessions.sumOf { it.pages ?: 0 },
                dayCount = days.size
            )
            days.forEach { day ->
                JournalDaySection(
                    day = day,
                    cloth = cloth,
                    onRemove = onRemove
                )
            }
        }
    }
}

@Composable
private fun JournalHeader(book: MBook) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.session_journal).uppercase(),
            color = Muted,
            style = MaterialTheme.typography.labelSmall
        )
        Text(
            text = book.title.orEmpty(),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        book.authors?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { author ->
            Text(
                text = author,
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun JournalSummaryStrip(
    sessionCount: Int,
    totalPages: Int,
    dayCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, Cover, CardShape)
            .background(CardBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        JournalStat(
            value = sessionCount.toString(),
            label = stringResource(R.string.session_journal_stat_sessions),
            modifier = Modifier.weight(1f)
        )
        JournalStat(
            value = totalPages.toString(),
            label = stringResource(R.string.session_journal_stat_pages),
            modifier = Modifier.weight(1f)
        )
        JournalStat(
            value = dayCount.toString(),
            label = stringResource(R.string.session_journal_stat_days),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun JournalStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = label,
            color = Muted,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun EmptyJournalCard(onLogSession: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, Cover, CardShape)
            .background(CardBackground)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoStories,
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = stringResource(R.string.session_empty_title),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.session_empty_body),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        onLogSession?.let { onLog ->
            InkleButton(
                text = stringResource(R.string.session_log),
                onClick = onLog,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun JournalDaySection(
    day: SessionDay,
    cloth: Color,
    onRemove: ((MSession) -> Unit)?
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val date = day.readOn?.let { parseFinishedOn(it)?.readableLabel() } ?: day.readOn
        val dayPages = day.sessions.sumOf { it.pages ?: 0 }
        if (!date.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(cloth)
                    )
                    Text(
                        text = date,
                        color = Muted,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (day.sessions.size > 1 && dayPages > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.session_pages_read, dayPages, dayPages),
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        day.sessions.forEach { session ->
            SessionCard(
                session = session,
                cloth = cloth,
                onRemove = onRemove?.let { remove -> { remove(session) } }
            )
        }
    }
}

@Composable
private fun SessionCard(
    session: MSession,
    cloth: Color,
    onRemove: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, Cover, CardShape)
            .background(CardBackground)
            .padding(
                start = 18.dp,
                end = if (onRemove != null) 8.dp else 18.dp,
                top = if (onRemove != null) 12.dp else 14.dp,
                bottom = 14.dp
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.weight(1f)
            ) {
                session.pages?.let { pages ->
                    Text(
                        text = pluralStringResource(R.plurals.session_pages_read, pages, pages),
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                session.endPage?.let { end ->
                    Text(
                        text = stringResource(R.string.session_journal_to_page, end),
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
            }
            onRemove?.let { remove ->
                IconButton(
                    onClick = remove,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.session_remove),
                        tint = Muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        session.note?.takeIf { it.isNotBlank() }?.let { note ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (onRemove != null) 10.dp else 0.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(cloth)
                )
                Text(
                    text = note,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun JournalScreenFilledPreview() {
    AppTheme {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                InkleAppBarNav(
                    backgroundColor = MaterialTheme.colorScheme.background,
                    navIconTint = Ink,
                    onNavIconClick = {}
                )
            }
        ) { padding ->
            JournalContent(
                book = MBook(
                    title = "Pride and Prejudice",
                    authors = listOf("Jane Austen")
                ),
                cloth = Color(0xFFEF8E24),
                sessions = listOf(
                    MSession(
                        id = "1",
                        title = "Pride and Prejudice",
                        pages = 28,
                        endPage = 120,
                        note = "Darcy's letter completely shifts how Elizabeth sees Wickham — such sharp writing.",
                        readOn = "18/03/2026"
                    ),
                    MSession(
                        id = "2",
                        title = "Pride and Prejudice",
                        pages = 14,
                        endPage = 92,
                        readOn = "18/03/2026"
                    ),
                    MSession(
                        id = "3",
                        title = "Pride and Prejudice",
                        pages = 34,
                        endPage = 78,
                        note = "The Netherfield ball is comedy gold.",
                        readOn = "16/03/2026"
                    )
                ),
                onLogSession = {},
                onRemove = {},
                modifier = Modifier.padding(padding)
            )
        }
    }
}
