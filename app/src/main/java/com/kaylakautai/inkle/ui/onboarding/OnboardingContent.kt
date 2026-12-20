package com.kaylakautai.inkle.ui.onboarding

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.model.MAX_READING_GOAL
import com.kaylakautai.inkle.model.MIN_READING_GOAL
import com.kaylakautai.inkle.model.TextLimits
import com.kaylakautai.inkle.reminder.formatReminderTime
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.components.InkleOutlinedButton
import com.kaylakautai.inkle.ui.components.InkleTextField
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Cover
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.Paper
import com.kaylakautai.inkle.ui.theme.PaperBase
import com.kaylakautai.inkle.ui.theme.isAppInDarkTheme

/** Shared illustration height so Blot and the heading stay anchored across every step. */
private val IllustrationHeight = 128.dp

@Composable
fun OnboardingContent(
    state: OnboardingUiState,
    onBackClick: () -> Unit,
    onSkipAll: () -> Unit,
    onGoalChanged: (Int) -> Unit,
    onRewardChanged: (String) -> Unit,
    onSaveGoalAndContinue: () -> Unit,
    onSkipGoal: () -> Unit,
    onReminderTimeClick: () -> Unit,
    onEnableReminder: () -> Unit,
    onSkipReminder: () -> Unit,
    onFindBookClick: () -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = AppTheme.spacing.mdSpacing, vertical = 12.dp)
    ) {
        OnboardingTopBar(
            step = state.step,
            onBackClick = onBackClick,
            onSkipAll = onSkipAll
        )
        AnimatedContent(
            targetState = state.step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboardingStep",
            modifier = Modifier.weight(1f)
        ) { step ->
            when (step) {
                OnboardingStep.GOAL -> GoalStep(
                    year = state.year,
                    goal = state.goal,
                    reward = state.reward,
                    saving = state.savingGoal,
                    onGoalChanged = onGoalChanged,
                    onRewardChanged = onRewardChanged,
                    onContinue = onSaveGoalAndContinue,
                    onSkip = onSkipGoal
                )
                OnboardingStep.REMINDER -> ReminderStep(
                    hour = state.reminderHour,
                    minute = state.reminderMinute,
                    onTimeClick = onReminderTimeClick,
                    onEnable = onEnableReminder,
                    onSkip = onSkipReminder
                )
                OnboardingStep.FIRST_BOOK -> FirstBookStep(
                    onFindBook = onFindBookClick,
                    onExplore = onExploreClick
                )
            }
        }
    }
}

@Composable
private fun OnboardingTopBar(
    step: OnboardingStep,
    onBackClick: () -> Unit,
    onSkipAll: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        if (step != OnboardingStep.GOAL) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.onboarding_back),
                    tint = Ink
                )
            }
        }
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OnboardingStep.entries.forEach { item ->
                val active = item == step
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(if (active) 24.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (active) Ink else Cover)
                )
            }
        }
        if (step != OnboardingStep.FIRST_BOOK) {
            Text(
                text = stringResource(R.string.onboarding_skip),
                color = Muted,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onSkipAll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

/**
 * Shared layout for every onboarding step: fixed-position Blot illustration, serif heading and
 * body, a rounded card for the step's controls or details, and the primary/secondary action pair
 * anchored at the bottom.
 */
@Composable
private fun OnboardingStepLayout(
    @DrawableRes illustrationRes: Int,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String,
    onSecondaryClick: () -> Unit,
    actionsEnabled: Boolean = true,
    cardContent: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            OnboardingBlot(resId = illustrationRes)
            StepHeader(title = title, body = body)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardBackground)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = cardContent
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InkleButton(
                text = primaryLabel,
                enabled = actionsEnabled,
                onClick = onPrimaryClick
            )
            InkleOutlinedButton(
                text = secondaryLabel,
                enabled = actionsEnabled,
                onClick = onSecondaryClick
            )
        }
    }
}

@Composable
private fun GoalStep(
    year: Int,
    goal: Int,
    reward: String,
    saving: Boolean,
    onGoalChanged: (Int) -> Unit,
    onRewardChanged: (String) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    OnboardingStepLayout(
        illustrationRes = R.drawable.inkle_bookstack,
        title = stringResource(R.string.onboarding_goal_title, year),
        body = stringResource(R.string.onboarding_goal_body),
        primaryLabel = stringResource(R.string.onboarding_continue),
        onPrimaryClick = onContinue,
        secondaryLabel = stringResource(R.string.onboarding_skip_step),
        onSecondaryClick = onSkip,
        actionsEnabled = !saving
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)
        ) {
            StepCircleButton(
                icon = Icons.Rounded.Remove,
                contentDescription = stringResource(R.string.onboarding_goal_decrease),
                enabled = goal > MIN_READING_GOAL && !saving,
                onClick = { onGoalChanged(goal - 1) }
            )
            Text(
                text = pluralStringResource(R.plurals.onboarding_goal_books, goal, goal),
                color = Ink,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(124.dp)
            )
            StepCircleButton(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.onboarding_goal_increase),
                enabled = goal < MAX_READING_GOAL && !saving,
                onClick = { onGoalChanged(goal + 1) }
            )
        }
        InkleTextField(
            value = reward,
            onValueChange = onRewardChanged,
            label = stringResource(R.string.onboarding_reward_label),
            placeholder = stringResource(R.string.onboarding_reward_hint),
            maxLength = TextLimits.REWARD,
            enabled = !saving,
            bordered = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReminderStep(
    hour: Int,
    minute: Int,
    onTimeClick: () -> Unit,
    onEnable: () -> Unit,
    onSkip: () -> Unit
) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    OnboardingStepLayout(
        illustrationRes = R.drawable.blot_reading,
        title = stringResource(R.string.onboarding_reminder_title),
        body = stringResource(R.string.onboarding_reminder_body),
        primaryLabel = stringResource(R.string.onboarding_reminder_enable),
        onPrimaryClick = onEnable,
        secondaryLabel = stringResource(R.string.onboarding_reminder_not_now),
        onSecondaryClick = onSkip
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Paper)
                .border(1.dp, Cover, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onTimeClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.settings_reminder_time_title),
                    color = Ink,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = formatReminderTime(hour, minute, is24Hour),
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Muted
            )
        }
    }
}

@Composable
private fun FirstBookStep(
    onFindBook: () -> Unit,
    onExplore: () -> Unit
) {
    OnboardingStepLayout(
        illustrationRes = R.drawable.inkle_hello,
        title = stringResource(R.string.onboarding_first_book_title),
        body = stringResource(R.string.onboarding_first_book_body),
        primaryLabel = stringResource(R.string.onboarding_find_book),
        onPrimaryClick = onFindBook,
        secondaryLabel = stringResource(R.string.onboarding_explore),
        onSecondaryClick = onExplore
    ) {
        OnboardingFeatureRow(
            icon = Icons.Outlined.Search,
            label = stringResource(R.string.onboarding_first_book_search)
        )
        HorizontalDivider(color = Cover.copy(alpha = 0.6f))
        OnboardingFeatureRow(
            icon = Icons.Outlined.QrCodeScanner,
            label = stringResource(R.string.onboarding_first_book_barcode)
        )
        HorizontalDivider(color = Cover.copy(alpha = 0.6f))
        OnboardingFeatureRow(
            icon = Icons.Outlined.PhotoCamera,
            label = stringResource(R.string.onboarding_first_book_cover)
        )
    }
}

@Composable
private fun OnboardingFeatureRow(icon: ImageVector, label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Paper)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            color = Ink,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun StepCircleButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Paper)
            .border(1.dp, Cover, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) Ink else Muted.copy(alpha = 0.45f)
        )
    }
}

/**
 * Shows one of Blot's black-ink vectors in a fixed-height slot so the layout doesn't jump between
 * steps. On dark backgrounds, sits on a warm paper medallion so Blot stays crisp.
 */
@Composable
private fun OnboardingBlot(@DrawableRes resId: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(IllustrationHeight + 20.dp)
    ) {
        if (isAppInDarkTheme()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(PaperBase)
                    .padding(18.dp)
            ) {
                Image(
                    painter = painterResource(resId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Image(
                painter = painterResource(resId),
                contentDescription = null,
                modifier = Modifier.height(IllustrationHeight)
            )
        }
    }
}

@Composable
private fun StepHeader(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = Ink,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Text(
            text = body,
            color = Muted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun OnboardingGoalPreview() {
    AppTheme {
        OnboardingContent(
            state = OnboardingUiState(step = OnboardingStep.GOAL, year = 2026, goal = 12),
            onBackClick = {},
            onSkipAll = {},
            onGoalChanged = {},
            onRewardChanged = {},
            onSaveGoalAndContinue = {},
            onSkipGoal = {},
            onReminderTimeClick = {},
            onEnableReminder = {},
            onSkipReminder = {},
            onFindBookClick = {},
            onExploreClick = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun OnboardingReminderPreview() {
    AppTheme {
        OnboardingContent(
            state = OnboardingUiState(step = OnboardingStep.REMINDER, year = 2026),
            onBackClick = {},
            onSkipAll = {},
            onGoalChanged = {},
            onRewardChanged = {},
            onSaveGoalAndContinue = {},
            onSkipGoal = {},
            onReminderTimeClick = {},
            onEnableReminder = {},
            onSkipReminder = {},
            onFindBookClick = {},
            onExploreClick = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F4EF)
@Composable
private fun OnboardingFirstBookPreview() {
    AppTheme {
        OnboardingContent(
            state = OnboardingUiState(step = OnboardingStep.FIRST_BOOK, year = 2026),
            onBackClick = {},
            onSkipAll = {},
            onGoalChanged = {},
            onRewardChanged = {},
            onSaveGoalAndContinue = {},
            onSkipGoal = {},
            onReminderTimeClick = {},
            onEnableReminder = {},
            onSkipReminder = {},
            onFindBookClick = {},
            onExploreClick = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF171412)
@Composable
private fun OnboardingGoalDarkPreview() {
    AppTheme(useDarkTheme = true) {
        OnboardingContent(
            state = OnboardingUiState(step = OnboardingStep.GOAL, year = 2026, goal = 12),
            onBackClick = {},
            onSkipAll = {},
            onGoalChanged = {},
            onRewardChanged = {},
            onSaveGoalAndContinue = {},
            onSkipGoal = {},
            onReminderTimeClick = {},
            onEnableReminder = {},
            onSkipReminder = {},
            onFindBookClick = {},
            onExploreClick = {}
        )
    }
}
