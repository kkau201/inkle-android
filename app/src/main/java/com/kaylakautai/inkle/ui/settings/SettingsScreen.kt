package com.kaylakautai.inkle.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.config.Constants
import com.kaylakautai.inkle.export.ExportShare
import com.kaylakautai.inkle.ui.components.InkleAppBarNav
import com.kaylakautai.inkle.ui.theme.Ink
import kotlinx.coroutines.CancellationException

private const val TAG = "SettingsScreen"

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.export_share_title)

    var pendingDebugReminder by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val runDebugReminder = pendingDebugReminder
        pendingDebugReminder = false
        if (!granted) {
            viewModel.onNotificationPermissionDenied()
        } else if (runDebugReminder) {
            viewModel.onDebugSetReminderInOneMinute()
        } else {
            viewModel.onReminderToggled(true)
        }
    }

    fun requestNotificationPermissionOrRun(isDebugReminder: Boolean, onPermitted: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onPermitted()
            } else {
                pendingDebugReminder = isDebugReminder
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            onPermitted()
        } else {
            viewModel.onNotificationPermissionDenied()
        }
    }

    fun onReminderToggle(enabled: Boolean) {
        if (!enabled) {
            viewModel.onReminderToggled(false)
            return
        }
        requestNotificationPermissionOrRun(isDebugReminder = false) {
            viewModel.onReminderToggled(true)
        }
    }

    fun onDebugReminderInOneMinute() {
        requestNotificationPermissionOrRun(isDebugReminder = true) {
            viewModel.onDebugSetReminderInOneMinute()
        }
    }

    LaunchedEffect(uiState.openNotificationSettings) {
        if (!uiState.openNotificationSettings) return@LaunchedEffect
        openAppNotificationSettings(context)
        viewModel.onOpenNotificationSettingsHandled()
    }

    // A finished export is shared or saved, once.
    LaunchedEffect(uiState.exportReady) {
        val ready = uiState.exportReady ?: return@LaunchedEffect
        try {
            when (ready.action) {
                ExportAction.SHARE ->
                    ExportShare.open(context, ExportShare.writeFiles(context, ready.files), shareTitle)
                ExportAction.SAVE -> {
                    // The row is only offered from Android 10, where this needs no permission.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ExportShare.saveToDownloads(context, ready.files)
                        viewModel.onExportSaved()
                    } else {
                        viewModel.onExportFailed()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Handling the export failed: $e")
            viewModel.onExportFailed()
        } finally {
            viewModel.onExportHandled()
        }
    }

    if (uiState.showReminderTimePicker) {
        ReminderTimeDialog(
            hour = uiState.reminder.hour,
            minute = uiState.reminder.minute,
            is24Hour = DateFormat.is24HourFormat(context),
            onConfirm = viewModel::onReminderTimeSelected,
            onDismiss = viewModel::onReminderTimeDismissed
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            InkleAppBarNav(
                backgroundColor = MaterialTheme.colorScheme.background,
                navIconTint = Ink,
                title = stringResource(R.string.settings_title),
                onNavIconClick = viewModel::navigateBack
            )
        }
    ) { padding ->
        SettingsContent(
            state = uiState,
            onThemeSelected = viewModel::onThemeSelected,
            onReminderToggle = ::onReminderToggle,
            onReminderTimeClick = viewModel::onReminderTimeClick,
            onAiSummariesToggle = viewModel::onAiSummariesToggled,
            onWeekStartClick = viewModel::onWeekStartClick,
            // Saving to Downloads needs no permission from Android 10; older versions only get Share.
            onExportClick = { viewModel.onExportClick(canSaveToDownloads = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) },
            onAccountClick = viewModel::onAccountClick,
            onPrivacyPolicyClick = {
                if (!openPrivacyPolicy(context)) viewModel.onPrivacyPolicyFailed()
            },
            onResetDebugFlag = viewModel::onResetDebugFlag,
            onDebugReminderInOneMinute = ::onDebugReminderInOneMinute,
            modifier = Modifier.padding(padding)
        )
    }
}

/** Opens the hosted privacy policy in the reader's browser; returns false if none can handle it. */
private fun openPrivacyPolicy(context: Context): Boolean =
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Constants.PRIVACY_POLICY_URL.toUri()))
    }.isSuccess

/** Opens Android's notification settings for Inkle, falling back to app details if unavailable. */
private fun openAppNotificationSettings(context: Context) {
    val notificationSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    val opened = runCatching { context.startActivity(notificationSettings) }.isSuccess
    if (!opened) {
        val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        runCatching { context.startActivity(appDetails) }
    }
}
