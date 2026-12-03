package com.kaylakautai.inkle.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted

/**
 * Authors as removable pills. Type a name and press Enter (or the add button): it becomes a pill,
 * and the next name can be typed. Shared by the screens that add or edit a book's authors.
 */
@Composable
fun AuthorsField(
    authors: List<String>,
    input: String,
    error: String?,
    onInputChanged: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        InkleTextField(
            value = input,
            onValueChange = onInputChanged,
            label = stringResource(R.string.add_book_authors_label),
            placeholder = stringResource(R.string.add_book_authors_hint),
            error = error,
            maxLength = TextLimits.AUTHOR_NAME,
            // Next, not Done: Enter adds the name and keeps the keyboard up for the next one.
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onNext = { onAdd() }),
            trailingIcon = if (input.isNotBlank()) {
                {
                    IconButton(onClick = onAdd) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_book_add_author)
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (authors.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                authors.forEach { name ->
                    AuthorPill(name = name, onRemove = { onRemove(name) })
                }
            }
        }
    }
}

@Composable
private fun AuthorPill(name: String, onRemove: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(CardBackground)
            .border(1.dp, Cover, CircleShape)
            .padding(start = 14.dp, end = 4.dp)
    ) {
        Text(
            text = name,
            color = Ink,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 220.dp)
                .padding(vertical = 8.dp)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                // A 48dp touch target around the small icon, as accessibility guidelines ask.
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.add_book_remove_author, name),
                    onClick = onRemove
                )
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.add_book_remove_author, name),
                tint = Muted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
