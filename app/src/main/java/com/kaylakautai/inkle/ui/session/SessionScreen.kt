package com.kaylakautai.inkle.ui.session

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.common.observeLifecycle

@Composable
fun SessionScreen(
    viewModel: SessionViewModel = hiltViewModel(),
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    ) { padding ->
        SessionContent(
            state = uiState,
            onBookSelected = viewModel::onBookSelected,
            onBookClick = viewModel::onBookClick,
            onLogByChanged = viewModel::onLogByChanged,
            onPagesChanged = viewModel::onPagesChanged,
            onNoteChanged = viewModel::onNoteChanged,
            onYearChanged = viewModel::onYearChanged,
            onMonthChanged = viewModel::onMonthChanged,
            onDayChanged = viewModel::onDayChanged,
            onStartLog = viewModel::onStartLog,
            onCancelLog = viewModel::onCancelLog,
            onChangeDay = viewModel::onChangeDay,
            onUseToday = viewModel::onUseToday,
            onSave = viewModel::onSaveSession,
            onRemove = viewModel::onRemoveSession,
            onRetry = viewModel::onRetryClick,
            onMarkFinished = viewModel::onMarkFinishedClick,
            onFinishRatingChanged = viewModel::onFinishRatingChanged,
            onFinishNoteChanged = viewModel::onFinishNoteChanged,
            onCancelFinish = viewModel::onCancelFinish,
            onConfirmFinish = viewModel::onConfirmFinish,
            modifier = Modifier.padding(padding)
        )
    }

    LaunchedEffect(lifecycleOwner) {
        viewModel.onLoad()
    }

    viewModel.observeLifecycle(lifecycleOwner)
}
