package com.kaylakautai.inkle.ui.recap

import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.nav.Recap
import com.kaylakautai.inkle.ui.components.ActionButton
import com.kaylakautai.inkle.ui.components.InkleAppBarNav
import com.kaylakautai.inkle.ui.components.InkleDropdownMenu
import com.kaylakautai.inkle.ui.components.InkleMenuItem
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.PaperBase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "RecapScreen"

/** The "more" menu: save the picture, and turn the print animation off or on. */
@Composable
private fun RecapMenu(
    animate: Boolean,
    canSave: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onToggleAnimation: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.recap_more),
                tint = Ink
            )
        }
        InkleDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (canSave) {
                InkleMenuItem(
                    text = stringResource(R.string.recap_save),
                    icon = Icons.Outlined.Download,
                    enabled = saveEnabled,
                    onClick = {
                        expanded = false
                        onSave()
                    }
                )
            }
            InkleMenuItem(
                text = stringResource(
                    if (animate) R.string.recap_animation_turn_off else R.string.recap_animation_turn_on
                ),
                icon = if (animate) Icons.Outlined.MotionPhotosOff else Icons.Outlined.MotionPhotosOn,
                onClick = {
                    expanded = false
                    onToggleAnimation()
                }
            )
        }
    }
}

@Composable
fun RecapScreen(
    route: Recap,
    viewModel: RecapViewModel = hiltViewModel<RecapViewModel, RecapViewModel.Factory>(
        creationCallback = { factory -> factory.create(route) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val receiptLayer = rememberGraphicsLayer()
    val shareTitle = stringResource(R.string.recap_share_title)

    fun shareReceipt() {
        val fileName = ReceiptShare.fileNameFor(uiState.period)
        scope.launch {
            try {
                val receipt = receiptLayer.toImageBitmap().asAndroidBitmap()
                val image = ReceiptShare.writeImage(context, receipt, fileName, PaperBase.toArgb())
                ReceiptShare.open(context, image, shareTitle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Sharing the receipt failed: $e")
                viewModel.onShareFailed()
            }
        }
    }

    // Saving to Pictures needs no permission from Android 10; older versions only get Share.
    val canSave = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun saveReceipt() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val fileName = ReceiptShare.fileNameFor(uiState.period)
        scope.launch {
            try {
                val receipt = receiptLayer.toImageBitmap().asAndroidBitmap()
                ReceiptShare.saveToGallery(context, receipt, fileName, PaperBase.toArgb())
                viewModel.onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Saving the receipt failed: $e")
                viewModel.onSaveFailed()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            InkleAppBarNav(
                backgroundColor = MaterialTheme.colorScheme.background,
                navIconTint = Ink,
                title = stringResource(R.string.recap_title),
                onNavIconClick = viewModel::navigateBack,
                // Share is the main thing to do with a receipt, so it's the one icon; the rest are in the menu.
                actionButtons = listOf(
                    ActionButton(
                        label = stringResource(R.string.recap_share),
                        tint = if (uiState.loaded) Ink else Ink.copy(alpha = 0.3f),
                        isEnabled = uiState.loaded,
                        icon = Icons.Outlined.Share,
                        onClick = ::shareReceipt
                    )
                ),
                trailingContent = {
                    RecapMenu(
                        animate = uiState.animate,
                        canSave = canSave,
                        saveEnabled = uiState.loaded,
                        onSave = ::saveReceipt,
                        onToggleAnimation = viewModel::onToggleAnimation
                    )
                }
            )
        }
    ) { padding ->
        RecapContent(
            state = uiState,
            onKindChange = viewModel::onPeriodKindChange,
            onPrevious = viewModel::onPrevious,
            onNext = viewModel::onNext,
            receiptLayer = receiptLayer,
            modifier = Modifier.padding(padding)
        )
    }
}
