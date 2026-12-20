package com.kaylakautai.inkle.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.LibraryPageTitle
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

/** The user's name (with a right-aligned edit button) and bio. */
@Composable
internal fun ProfileHeader(
    name: String?,
    bio: String?,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            LibraryPageTitle(
                text = if (name != null) {
                    stringResource(R.string.profile_greeting, name)
                } else {
                    stringResource(R.string.profile_title)
                }
            )
            if (bio != null) {
                Text(
                    text = bio,
                    color = Muted,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        IconButton(onClick = onEditClick) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.profile_update),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun ProfileHeaderPreview() {
    AppTheme {
        ProfileHeader(
            name = "Jane Austen",
            bio = "I declare after all there is no enjoyment like reading.",
            onEditClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}
