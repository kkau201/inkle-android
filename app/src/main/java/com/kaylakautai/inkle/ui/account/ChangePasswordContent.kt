package com.kaylakautai.inkle.ui.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.Muted

@Composable
fun ChangePasswordContent(
    state: ChangePasswordUiState,
    onCurrentPasswordChanged: (String) -> Unit,
    onNewPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onShowPasswordsChanged: (Boolean) -> Unit,
    onSaveClick: () -> Unit,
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
            text = stringResource(R.string.change_password_intro),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
        PasswordField(
            label = stringResource(R.string.change_password_current),
            value = state.currentPassword,
            onValueChange = onCurrentPasswordChanged,
            visible = state.showPasswords,
            onVisibleChange = onShowPasswordsChanged,
            error = state.currentError?.let { stringResource(it.messageRes()) },
            enabled = !state.saving
        )
        PasswordField(
            label = stringResource(R.string.change_password_new),
            value = state.newPassword,
            onValueChange = onNewPasswordChanged,
            visible = state.showPasswords,
            onVisibleChange = onShowPasswordsChanged,
            error = state.newError?.let { stringResource(it.messageRes()) },
            enabled = !state.saving
        )
        Text(
            text = stringResource(R.string.password_hint),
            color = Muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 8.dp)
        )
        PasswordField(
            label = stringResource(R.string.change_password_confirm),
            value = state.confirmPassword,
            onValueChange = onConfirmPasswordChanged,
            visible = state.showPasswords,
            onVisibleChange = onShowPasswordsChanged,
            error = state.confirmError?.let { stringResource(it.messageRes()) },
            enabled = !state.saving,
            imeAction = ImeAction.Done,
            onDone = onSaveClick
        )
        InkleButton(
            text = stringResource(R.string.change_password_save),
            enabled = !state.saving,
            modifier = Modifier.padding(top = 8.dp),
            onClick = onSaveClick
        )
    }
}

/** What each password problem says. */
@StringRes
internal fun PasswordError.messageRes(): Int = when (this) {
    PasswordError.MISSING -> R.string.password_error_missing
    PasswordError.WRONG -> R.string.password_error_wrong
    PasswordError.TOO_SHORT -> R.string.password_error_too_short
    PasswordError.SAME_AS_CURRENT -> R.string.password_error_same
    PasswordError.MISMATCH -> R.string.password_error_mismatch
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun ChangePasswordContentPreview() {
    AppTheme {
        ChangePasswordContent(
            state = ChangePasswordUiState(newError = PasswordError.TOO_SHORT),
            onCurrentPasswordChanged = {},
            onNewPasswordChanged = {},
            onConfirmPasswordChanged = {},
            onShowPasswordsChanged = {},
            onSaveClick = {}
        )
    }
}
