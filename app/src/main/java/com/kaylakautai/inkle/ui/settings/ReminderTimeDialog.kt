package com.kaylakautai.inkle.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk
import com.kaylakautai.inkle.ui.theme.Paper

/** Lets the reader pick the daily reminder time, on a clock dial or by typing it. */
@Composable
internal fun ReminderTimeDialog(
    hour: Int,
    minute: Int,
    is24Hour: Boolean,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ReminderTimeDialogContent(
            hour = hour,
            minute = minute,
            is24Hour = is24Hour,
            onConfirm = onConfirm,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialogContent(
    hour: Int,
    minute: Int,
    is24Hour: Boolean,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = hour,
        initialMinute = minute,
        is24Hour = is24Hour
    )
    var useDial by remember { mutableStateOf(true) }
    val colors = TimePickerDefaults.colors(
        clockDialColor = Paper,
        clockDialSelectedContentColor = OnInk,
        clockDialUnselectedContentColor = Ink,
        selectorColor = Ink,
        containerColor = CardBackground,
        periodSelectorBorderColor = Cover,
        periodSelectorSelectedContainerColor = Ink,
        periodSelectorUnselectedContainerColor = Paper,
        periodSelectorSelectedContentColor = OnInk,
        periodSelectorUnselectedContentColor = Ink,
        timeSelectorSelectedContainerColor = Ink,
        timeSelectorUnselectedContainerColor = Paper,
        timeSelectorSelectedContentColor = OnInk,
        timeSelectorUnselectedContentColor = Ink
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CardBackground,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = stringResource(R.string.reminder_time_picker_title),
                color = Ink,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth()
            )
            if (useDial) {
                TimePicker(state = state, colors = colors)
            } else {
                TimeInput(state = state, colors = colors)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = { useDial = !useDial }) {
                    Icon(
                        imageVector = if (useDial) Icons.Outlined.Keyboard else Icons.Outlined.Schedule,
                        contentDescription = stringResource(
                            if (useDial) R.string.reminder_time_picker_use_keyboard
                            else R.string.reminder_time_picker_use_clock
                        ),
                        tint = Muted
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.reminder_time_picker_cancel),
                    color = Muted,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
                Text(
                    text = stringResource(R.string.reminder_time_picker_save),
                    color = OnInk,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Ink)
                        .clickable { onConfirm(state.hour, state.minute) }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun ReminderTimeDialogPreview() {
    AppTheme {
        ReminderTimeDialogContent(
            hour = 20,
            minute = 0,
            is24Hour = false,
            onConfirm = { _, _ -> },
            onDismiss = {}
        )
    }
}
