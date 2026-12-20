package com.kaylakautai.inkle.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.settings.WeekStart
import com.kaylakautai.inkle.ui.session.WeeklyDayStatus
import com.kaylakautai.inkle.ui.session.weeklyReadingStatus
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk

/** How many books are in each shelf, pages finished, and what's being read now. */
@Composable
internal fun ReadingSummary(
    books: List<MBook>,
    sessions: List<MSession> = emptyList(),
    weekStart: WeekStart = WeekStart.MONDAY,
    onRecapClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val finished = books.count { it.bookStatus == BookStatus.FINISHED }
    ProfileCard(modifier = modifier, spacing = 20.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ProfileSectionTitle(text = stringResource(R.string.profile_section_reading))
            Row(modifier = Modifier.fillMaxWidth()) {
                ReadingStat(
                    count = books.count { it.bookStatus == BookStatus.LIBRARY },
                    label = stringResource(R.string.home_filter_want_to_read),
                    modifier = Modifier.weight(1f)
                )
                ReadingStat(
                    count = books.count { it.bookStatus == BookStatus.READING },
                    label = stringResource(R.string.home_filter_reading),
                    modifier = Modifier.weight(1f)
                )
                ReadingStat(
                    count = finished,
                    label = stringResource(R.string.home_filter_finished),
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = Cover.copy(alpha = 0.5f))
            WeeklyReadingContent(sessions = sessions, weekStart = weekStart)
            HorizontalDivider(color = Cover.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable(onClick = onRecapClick)
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.profile_recap_link),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.labelLarge
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Muted
                )
            }
        }
    }
}

@Composable
private fun WeeklyReadingContent(sessions: List<MSession>, weekStart: WeekStart) {
    val statusList = sessions.weeklyReadingStatus(firstDayOfWeek = weekStart.dayOfWeek)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.habit_weekly_activity),
            color = Muted,
            style = MaterialTheme.typography.labelMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            statusList.forEach { status ->
                DayDot(status = status)
            }
        }
    }
}

@Composable
private fun DayDot(status: WeeklyDayStatus) {
    val dayLabel = status.dayOfWeek.name.take(1) // M, T, W, T, F, S, S
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = dayLabel,
            color = if (status.isToday) MaterialTheme.colorScheme.onBackground else Muted,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (status.isToday) FontWeight.Bold else FontWeight.Normal
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (status.hasRead) Ink else CardBackground)
                .border(
                    width = if (status.hasRead) 0.dp else 1.dp,
                    color = if (status.isToday) Ink else Cover,
                    shape = CircleShape
                )
        ) {
            if (status.hasRead) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = OnInk,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ReadingStat(
    count: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = label,
            color = Muted,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** Shown in place of the reading stats when the saved books couldn't be loaded. */
@Composable
internal fun BooksErrorCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProfileCard(modifier = modifier) {
        ProfileSectionTitle(text = stringResource(R.string.profile_section_reading))
        Text(
            text = stringResource(R.string.profile_books_error),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
        ProfilePillButton(
            text = stringResource(R.string.error_try_again),
            onClick = onRetry,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun BooksErrorCardPreview() {
    BooksErrorCard(onRetry = {}, modifier = Modifier.padding(24.dp))
}
