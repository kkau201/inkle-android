package com.kaylakautai.inkle.ui.settings

import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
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
            // Saving to Downloads needs no permission from Android 10; older versions only get Share.
            onExportClick = { viewModel.onExportClick(canSaveToDownloads = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) },
            onAccountClick = viewModel::onAccountClick,
            onResetDebugFlag = viewModel::onResetDebugFlag,
            modifier = Modifier.padding(padding)
        )
    }
}
