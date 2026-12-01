package com.kaylakautai.inkle

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.common.AppUi
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.InkleNavHost
import com.kaylakautai.inkle.ui.components.FullScreenLoadingLottie
import com.kaylakautai.inkle.ui.components.InkleDialog
import com.kaylakautai.inkle.ui.connection.ConnectionBannerViewModel
import com.kaylakautai.inkle.ui.connection.WithConnectionBanner
import com.kaylakautai.inkle.ui.stamps.StampCelebrationHost
import com.kaylakautai.inkle.ui.stamps.StampCelebrationViewModel
import com.kaylakautai.inkle.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** The loader, dialog, toasts and navigation requests every screen shares. */
    @Inject
    lateinit var ui: AppUi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainContent(ui)
                }
            }
        }
    }
}

@Composable
fun MainContent(
    ui: AppUi,
    // Shown straight from setContent, so these belong to the activity.
    connectionViewModel: ConnectionBannerViewModel = hiltViewModel(),
    stampViewModel: StampCelebrationViewModel = hiltViewModel()
) {
    val banner by connectionViewModel.banner.collectAsStateWithLifecycle()
    WithConnectionBanner(banner) {
        InkleNavHost(events = ui.navigationEvents)
    }

    val loadingState by ui.loadingFlow.collectAsStateWithLifecycle()
    if (loadingState is LoadingState.Loading &&
        (loadingState as LoadingState.Loading).loadingType == LoadingState.LoadingType.FULL_SCREEN
    ) {
        FullScreenLoadingLottie()
    }

    val dialogState by ui.dialogFlow.collectAsStateWithLifecycle()
    dialogState?.let { InkleDialog(state = it) }

    // Over everything, as a book can be finished from several screens.
    StampCelebrationHost(stampViewModel)

    val context = LocalContext.current
    val toast by ui.toastFlow.collectAsStateWithLifecycle()
    toast?.let {
        Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
        ui.resetToast()
    }
}
