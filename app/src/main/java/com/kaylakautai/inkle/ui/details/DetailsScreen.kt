package com.kaylakautai.inkle.ui.details

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.observeLifecycle
import com.kaylakautai.inkle.model.BookStatus
import com.kaylakautai.inkle.nav.Details
import com.kaylakautai.inkle.ui.components.ActionButton
import com.kaylakautai.inkle.ui.components.InkleAppBarNav
import com.kaylakautai.inkle.ui.components.shelfKey
import com.kaylakautai.inkle.ui.components.shelfSwatches
import com.kaylakautai.inkle.ui.session.JournalSheet
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted

@Composable
fun DetailsScreen(
    route: Details,
    viewModel: DetailsViewModel = hiltViewModel<DetailsViewModel, DetailsViewModel.Factory>(
        creationCallback = { factory -> factory.create(route) }
    ),
    lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var journalOpen by rememberSaveable { mutableStateOf(false) }

    ObserveDetailsLifecycleEvents(lifecycleOwner, viewModel)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
        topBar = {
            InkleAppBarNav(
                backgroundColor = MaterialTheme.colorScheme.background,
                navIconTint = Ink,
                onNavIconClick = viewModel::navigateBack,
                actionButtons = if (uiState.isSaved) {
                    listOf(
                        ActionButton(
                            label = stringResource(R.string.details_remove),
                            tint = Muted,
                            onClick = viewModel::toggleSavedBook
                        ),
                        ActionButton(
                            label = stringResource(R.string.details_edit),
                            tint = MaterialTheme.colorScheme.onBackground,
                            onClick = viewModel::navToUpdateScreen
                        )
                    )
                } else {
                    listOf(
                        ActionButton(
                            label = stringResource(R.string.details_save),
                            tint = MaterialTheme.colorScheme.onBackground,
                            onClick = viewModel::toggleSavedBook
                        )
                    )
                },
            )
        }
    ) { padding ->
        uiState.book?.let { book ->
            DetailsScreenContent(
                book = book,
                savedBook = uiState.savedBook,
                readingPlace = uiState.readingPlace,
                sessionCount = uiState.sessions.size,
                finishedDateLabel = uiState.finishedDateLabel,
                onStatusClick = viewModel::onChooseStatus,
                onLogSessionClick = viewModel::onLogSessionClick,
                onOpenJournalClick = { journalOpen = true },
                modifier = Modifier.padding(padding),
                showingShelfCopy = uiState.showingShelfCopy
            )
        }
    }

    val saved = uiState.savedBook
    if (journalOpen && saved != null && uiState.sessions.isNotEmpty()) {
        val displayBook = uiState.book ?: saved
        val cloth = shelfSwatches(listOf(displayBook.shelfKey())).first().cloth
        JournalSheet(
            book = saved.copy(
                title = saved.title?.takeIf { it.isNotBlank() } ?: displayBook.title,
                authors = saved.authors?.takeIf { it.isNotEmpty() } ?: displayBook.authors
            ),
            cloth = cloth,
            sessions = uiState.sessions,
            onLogSession = if (saved.bookStatus == BookStatus.READING) {
                {
                    journalOpen = false
                    viewModel.onLogSessionClick()
                }
            } else {
                null
            },
            onDismiss = { journalOpen = false }
        )
    }
}

@Composable
fun ObserveDetailsLifecycleEvents(
    lifecycleOwner: LifecycleOwner,
    viewModel: DetailsViewModel
) {
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) viewModel.loadBook()
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    viewModel.observeLifecycle(lifecycleOwner)
}
