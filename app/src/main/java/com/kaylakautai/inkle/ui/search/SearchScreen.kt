package com.kaylakautai.inkle.ui.search

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.components.LibraryPageTitle
import com.kaylakautai.inkle.ui.theme.AppTheme
import com.kaylakautai.inkle.utils.keyboardAsState

@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel()
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val shelfStatuses by viewModel.shelfStatuses.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val isKeyboardOpen by keyboardAsState()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current

    // The camera writes into this file; it's kept across process death while the camera app is open.
    var pendingPhoto by rememberSaveable { mutableStateOf<Uri?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val photo = pendingPhoto
        pendingPhoto = null
        when {
            photo == null -> Unit
            taken -> viewModel.onCoverPhoto(photo)
            else -> CoverPhotos.delete(context, photo)
        }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo ->
        if (photo != null) viewModel.onCoverPhoto(photo)
    }
    if (!isKeyboardOpen) focusManager.clearFocus()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { keyboardController?.hide() })
            }
    ) {
        LibraryPageTitle(
            text = stringResource(R.string.search_title),
            modifier = Modifier.padding(
                start = AppTheme.spacing.mdSpacing,
                end = AppTheme.spacing.mdSpacing,
                top = 24.dp
            )
        )
        SearchInput(
            currentInput = query,
            keyboardController = keyboardController,
            onInputChange = viewModel::onQueryChange,
            onDoneClick = viewModel::onSearchClick,
            onScanClick = {
                keyboardController?.hide()
                startBarcodeScan(
                    context = context,
                    onScanned = viewModel::onBarcodeScanned,
                    onFailed = viewModel::onBarcodeScanFailed
                )
            },
            onTakeCoverPhotoClick = {
                keyboardController?.hide()
                try {
                    val photo = CoverPhotos.newPhotoUri(context)
                    pendingPhoto = photo
                    takePicture.launch(photo)
                } catch (_: ActivityNotFoundException) {
                    pendingPhoto?.let { CoverPhotos.delete(context, it) }
                    pendingPhoto = null
                    viewModel.onNoCameraApp()
                }
            },
            onPickCoverPhotoClick = {
                keyboardController?.hide()
                pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier.padding(
                start = AppTheme.spacing.mdSpacing,
                end = AppTheme.spacing.mdSpacing,
                top = 20.dp
            )
        )
        SearchResultsContent(
            results = results,
            shelfStatuses = shelfStatuses,
            onBookClick = viewModel::onBookClick,
            onRetryClick = viewModel::onRetryClick,
            onAddManuallyClick = viewModel::onAddManuallyClick,
            modifier = Modifier
                .weight(1f)
                .padding(top = 12.dp)
        )
    }
}
