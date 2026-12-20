package com.kaylakautai.inkle.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleOutlinedButton
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground

/** Lets the reader edit their display name and bio over the Profile screen. */
@Composable
internal fun EditProfileDialog(
    state: ProfileEditState,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!state.saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints {
            val maxHeight = maxHeight * 0.85f
            EditProfileDialogContent(
                state = state,
                onDisplayNameChange = onDisplayNameChange,
                onBioChange = onBioChange,
                onSave = onSave,
                onDismiss = onDismiss,
                modifier = Modifier.heightIn(max = maxHeight)
            )
        }
    }
}

@Composable
private fun EditProfileDialogContent(
    state: ProfileEditState,
    onDisplayNameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CardBackground,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.update_user_title),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineSmall
            )
            InkleTextField(
                value = state.displayNameInput,
                onValueChange = onDisplayNameChange,
                label = stringResource(R.string.update_user_name_label),
                error = if (state.displayNameError) {
                    stringResource(R.string.update_user_name_error)
                } else {
                    null
                },
                maxLength = TextLimits.DISPLAY_NAME,
                enabled = !state.saving,
                bordered = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )
            InkleTextField(
                value = state.bioInput,
                onValueChange = onBioChange,
                label = stringResource(R.string.update_user_bio_label),
                maxLength = TextLimits.QUOTE,
                singleLine = false,
                minLines = 3,
                enabled = !state.saving,
                bordered = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InkleOutlinedButton(
                    text = stringResource(R.string.update_cancel),
                    enabled = !state.saving,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                InkleButton(
                    text = stringResource(R.string.update_save),
                    enabled = !state.saving,
                    onClick = onSave,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun EditProfileDialogPreview() {
    AppTheme {
        EditProfileDialogContent(
            state = ProfileEditState(
                displayNameInput = "Jane Austen",
                bioInput = "I declare after all there is no enjoyment like reading."
            ),
            onDisplayNameChange = {},
            onBioChange = {},
            onSave = {},
            onDismiss = {}
        )
    }
}
