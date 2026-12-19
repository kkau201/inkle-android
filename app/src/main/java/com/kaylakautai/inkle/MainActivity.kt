package com.kaylakautai.inkle

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.kaylakautai.inkle.common.AppUi
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.nav.Dashboard
import com.kaylakautai.inkle.nav.InkleNavHost
import com.kaylakautai.inkle.nav.NavigateTo
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.ui.components.FullScreenLoadingLottie
import com.kaylakautai.inkle.ui.components.InkleDialog
import com.kaylakautai.inkle.ui.connection.ConnectionBannerViewModel
import com.kaylakautai.inkle.ui.connection.WithConnectionBanner
import com.kaylakautai.inkle.ui.dashboard.PendingDashboardTab
import com.kaylakautai.inkle.ui.dashboard.requestedDashboardTab
import com.kaylakautai.inkle.ui.stamps.StampCelebrationHost
import com.kaylakautai.inkle.ui.stamps.StampCelebrationViewModel
import com.kaylakautai.inkle.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

// What enableEdgeToEdge() uses for the 3-button navigation bar when it's called with no arguments.
private val NavBarLightScrim = AndroidColor.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val NavBarDarkScrim = AndroidColor.argb(0x80, 0x1b, 0x1b, 0x1b)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** The loader, dialog, toasts and navigation requests every screen shares. */
    @Inject
    lateinit var ui: AppUi

    /** Where a request to open a particular tab (from the home screen widget) waits for the Dashboard. */
    @Inject
    lateinit var pendingTab: PendingDashboardTab

    /** What the reader chose in Settings, such as light or dark colours. */
    @Inject
    lateinit var appSettings: AppSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on a real launch: after a rotation or the process being restored the same intent is
        // delivered again, and the reader may have moved on since.
        if (savedInstanceState == null) openRequestedTab(intent, appAlreadyRunning = false)
        setContent {
            val themePreference by appSettings.themePreference.collectAsStateWithLifecycle()
            val useDarkTheme = themePreference.useDarkTheme(isSystemInDarkTheme())
            // The system bars' icons follow the app's colours, which may not be the phone's.
            DisposableEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(NavBarLightScrim, NavBarDarkScrim) { useDarkTheme }
                )
                onDispose {}
            }
            AppTheme(useDarkTheme = useDarkTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainContent(ui)
                }
            }
        }
    }

    /** singleTask: tapping the widget while the app is open arrives here instead of in a new copy. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequestedTab(intent, appAlreadyRunning = true)
    }

    /**
     * Shows the tab [intent] asks for, as the home screen widget does. Nothing happens signed out,
     * so the login screen is never skipped. When the app was already open, Back goes to the
     * Dashboard first so the tab is what the reader sees, whatever screen they were on.
     */
    private fun openRequestedTab(intent: Intent, appAlreadyRunning: Boolean) {
        val tab = intent.requestedDashboardTab() ?: return
        if (Firebase.auth.currentUser == null) return
        pendingTab.request(tab)
        if (appAlreadyRunning) ui.navigate(NavigateTo(Dashboard, clearBackStack = true))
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
