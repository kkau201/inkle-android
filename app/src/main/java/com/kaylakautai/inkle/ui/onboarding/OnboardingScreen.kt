package com.kaylakautai.inkle.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.nav.Onboarding
import com.kaylakautai.inkle.reminder.ReadingReminderNotifier
import com.kaylakautai.inkle.ui.settings.ReminderTimeDialog

@Composable
fun OnboardingScreen(
    route: Onboarding,
    viewModel: OnboardingViewModel = hiltViewModel<OnboardingViewModel, OnboardingViewModel.Factory>(
        creationCallback = { factory -> factory.create(route) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    BackHandler(enabled = uiState.step != OnboardingStep.GOAL) {
        viewModel.onBackClick()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onEnableReminder()
        } else {
            viewModel.onNotificationPermissionDenied()
        }
    }

    fun onEnableReminderClick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.onEnableReminder()
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            viewModel.onEnableReminder()
        } else {
            viewModel.onNotificationPermissionDenied()
        }
    }

    LaunchedEffect(uiState.openNotificationSettings) {
        if (!uiState.openNotificationSettings) return@LaunchedEffect
        ReadingReminderNotifier.openNotificationSettings(context)
        viewModel.onOpenNotificationSettingsHandled()
    }

    if (uiState.showReminderTimePicker) {
        ReminderTimeDialog(
            hour = uiState.reminderHour,
            minute = uiState.reminderMinute,
            is24Hour = DateFormat.is24HourFormat(context),
            onConfirm = viewModel::onReminderTimeSelected,
            onDismiss = viewModel::onReminderTimeDismissed
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        OnboardingContent(
            state = uiState,
            onBackClick = viewModel::onBackClick,
            onSkipAll = viewModel::onSkipAll,
            onGoalChanged = viewModel::onGoalChanged,
            onRewardChanged = viewModel::onRewardChanged,
            onSaveGoalAndContinue = viewModel::onSaveGoalAndContinue,
            onSkipGoal = viewModel::onSkipGoal,
            onReminderTimeClick = viewModel::onReminderTimeClick,
            onEnableReminder = ::onEnableReminderClick,
            onSkipReminder = viewModel::onSkipReminder,
            onFindBookClick = viewModel::onFindBookClick,
            onExploreClick = viewModel::onExploreClick,
            modifier = Modifier.padding(padding)
        )
    }
}
