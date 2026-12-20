package com.kaylakautai.inkle.ui.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

@Composable
fun ChangeEmailContent(
    state: ChangeEmailUiState,
    onNewEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onShowPasswordChanged: (Boolean) -> Unit,
    onSendClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppTheme.spacing.mdSpacing, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.change_email_intro),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
        state.currentEmail?.let { current ->
            Text(
                text = stringResource(R.string.change_email_current, current),
                color = Muted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        InkleTextField(
            value = state.newEmail,
            onValueChange = onNewEmailChanged,
            label = stringResource(R.string.change_email_new),
            error = state.emailError?.let { stringResource(it.messageRes()) },
            enabled = !state.saving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
        )
        PasswordField(
            label = stringResource(R.string.change_password_current),
            value = state.password,
            onValueChange = onPasswordChanged,
            visible = state.showPassword,
            onVisibleChange = onShowPasswordChanged,
            error = state.passwordError?.let { stringResource(it.messageRes()) },
            enabled = !state.saving,
            imeAction = ImeAction.Done,
            onDone = onSendClick
        )
        InkleButton(
            text = stringResource(R.string.change_email_send),
            enabled = !state.saving,
            modifier = Modifier.padding(top = 8.dp),
            onClick = onSendClick
        )
    }
}

/** What each email problem says. */
@StringRes
internal fun EmailError.messageRes(): Int = when (this) {
    EmailError.INVALID -> R.string.change_email_error_invalid
    EmailError.SAME_AS_CURRENT -> R.string.change_email_error_same
    EmailError.IN_USE -> R.string.auth_error_email_in_use
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun ChangeEmailContentPreview() {
    AppTheme {
        ChangeEmailContent(
            state = ChangeEmailUiState(currentEmail = "jane@example.com", emailError = EmailError.INVALID),
            onNewEmailChanged = {},
            onPasswordChanged = {},
            onShowPasswordChanged = {},
            onSendClick = {}
        )
    }
}
