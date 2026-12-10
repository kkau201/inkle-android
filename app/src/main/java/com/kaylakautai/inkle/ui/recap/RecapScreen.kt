package com.kaylakautai.inkle.ui.recap

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.ui.components.ActionButton
import com.kaylakautai.inkle.ui.components.InkleAppBarNav
import com.kaylakautai.inkle.ui.theme.Ink

@Composable
fun RecapScreen(
    route: Recap,
    viewModel: RecapViewModel = hiltViewModel<RecapViewModel, RecapViewModel.Factory>(
        creationCallback = { factory -> factory.create(route) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            InkleAppBarNav(
                backgroundColor = MaterialTheme.colorScheme.background,
                navIconTint = Ink,
                title = stringResource(R.string.recap_title),
                onNavIconClick = viewModel::navigateBack,
                actionButtons = listOf(
                    ActionButton(
                        label = stringResource(
                            if (uiState.animate) R.string.recap_animation_turn_off else R.string.recap_animation_turn_on
                        ),
                        tint = Ink,
                        icon = if (uiState.animate) Icons.Outlined.MotionPhotosOn else Icons.Outlined.MotionPhotosOff,
                        onClick = viewModel::onToggleAnimation
                    )
                )
            )
        }
    ) { padding ->
        RecapContent(
            state = uiState,
            onKindChange = viewModel::onPeriodKindChange,
            onPrevious = viewModel::onPrevious,
            onNext = viewModel::onNext,
            modifier = Modifier.padding(padding)
        )
    }
}
