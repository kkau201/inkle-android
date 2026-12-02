package com.kaylakautai.inkle.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.ui.theme.Muted

/** How many books are in each shelf, pages finished, and what's being read now. */
@Composable
internal fun ReadingSummary(
    books: List<MBook>,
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
