package com.kaylakautai.inkle.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.ui.session.BorderedCard
import com.kaylakautai.inkle.ui.session.WeeklyDayStatus
import com.kaylakautai.inkle.ui.session.weeklyReadingStatus
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk

/**
 * A 7-day row (Mon-Sun) showing which days of the current week the user has logged a reading session.
 */
@Composable
internal fun WeeklyReadingRow(
    sessions: List<MSession>,
    modifier: Modifier = Modifier
) {
    val statusList = sessions.weeklyReadingStatus()
    BorderedCard(modifier = modifier, spacing = 12.dp) {
        Text(
            text = stringResource(R.string.habit_weekly_activity),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleMedium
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
