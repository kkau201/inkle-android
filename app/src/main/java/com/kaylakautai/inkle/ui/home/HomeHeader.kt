package com.kaylakautai.inkle.ui.home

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.LibraryPageTitle
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

/** "Hello, name", the Library title and book count. */
@Composable
internal fun HomeHeader(
    displayName: String?,
    bookCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppTheme.spacing.mdSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!displayName.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.home_greeting, displayName),
                    color = Muted,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            LibraryPageTitle(
                text = stringResource(R.string.home_title),
                modifier = Modifier.padding(top = 2.dp)
            )
            Text(
                text = pluralStringResource(R.plurals.home_book_count, bookCount, bookCount),
                color = Muted,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
