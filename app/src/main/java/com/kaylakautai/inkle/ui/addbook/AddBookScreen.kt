package com.kaylakautai.inkle.ui.addbook

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.nav.AddBook
import com.kaylakautai.inkle.ui.components.InkleAppBarNav
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.utils.keyboardAsState

@Composable
fun AddBookScreen(
    route: AddBook,
    viewModel: AddBookViewModel = hiltViewModel<AddBookViewModel, AddBookViewModel.Factory>(
        creationCallback = { factory -> factory.create(route) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Only the top screen is composed, so this runs each time we come back from a match's Details.
    LaunchedEffect(Unit) { viewModel.onScreenShown() }

    // Clear focus if the keyboard was hidden by the user
    val keyboardController = LocalSoftwareKeyboardController.current
    val isKeyboardOpen by keyboardAsState()
    val focusManager = LocalFocusManager.current
    if (!isKeyboardOpen) focusManager.clearFocus()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { keyboardController?.hide() })
            },
        topBar = {
            InkleAppBarNav(
                backgroundColor = MaterialTheme.colorScheme.background,
                title = stringResource(if (uiState.isEditing) R.string.edit_book_title else R.string.add_book_title),
                navIconTint = Ink,
                onNavIconClick = viewModel::navigateBack
            )
        }
    ) { padding ->
        AddBookContent(
            state = uiState,
            onMatchClick = viewModel::onMatchClick,
            onDismissPreview = viewModel::onDismissPreview,
            onOpenMatch = viewModel::onOpenMatch,
            onAddMatchToShelf = viewModel::onAddMatchToShelf,
            onUseLineAsTitle = viewModel::onUseLineAsTitle,
            onUseLineAsAuthor = viewModel::onUseLineAsAuthor,
            onTitleChanged = viewModel::onTitleChanged,
            onAuthorInputChanged = viewModel::onAuthorInputChanged,
            onAddAuthor = viewModel::onAddAuthor,
            onRemoveAuthor = viewModel::onRemoveAuthor,
            onPagesChanged = viewModel::onPagesChanged,
            onStatusChanged = viewModel::onStatusChanged,
            onCurrentPageChanged = viewModel::onCurrentPageChanged,
            onFinishedYearChanged = viewModel::onFinishedYearChanged,
            onFinishedMonthChanged = viewModel::onFinishedMonthChanged,
            onFinishedDayChanged = viewModel::onFinishedDayChanged,
            onSaveClick = viewModel::onSaveClick,
            onCancelClick = viewModel::navigateBack,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        )
    }
}
