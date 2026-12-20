package com.kaylakautai.inkle.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.settings.SettingsRow
import com.kaylakautai.inkle.ui.settings.SettingsSection
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

/** How the reader signs in, how to change that, and the ways to leave: log out or delete the account. */
@Composable
fun AccountContent(
    state: AccountUiState,
    onChangeEmailClick: () -> Unit,
    onChangePasswordClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        SettingsSection(title = stringResource(R.string.account_sign_in)) {
            SettingsRow(
                title = stringResource(R.string.account_email),
                supporting = state.email,
                // A Google account's address belongs to Google, so it's shown but not editable.
                onClick = onChangeEmailClick.takeIf { state.usesPassword }
            )
            if (state.usesPassword) {
                SettingsRow(
                    title = stringResource(R.string.account_change_password),
                    onClick = onChangePasswordClick
                )
            }
        }
        if (!state.usesPassword) {
            Text(
                text = stringResource(R.string.account_google_note),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InkleButton(text = stringResource(R.string.profile_logout), onClick = onLogoutClick)
            Text(
                text = stringResource(R.string.profile_delete_account),
                color = Muted,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onDeleteAccountClick)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun AccountContentPreview() {
    AppTheme {
        AccountContent(
            state = AccountUiState(email = "jane@example.com", usesPassword = true),
            onChangeEmailClick = {},
            onChangePasswordClick = {},
            onLogoutClick = {},
            onDeleteAccountClick = {}
        )
    }
}
