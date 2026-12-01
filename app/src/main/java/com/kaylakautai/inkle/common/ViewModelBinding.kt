package com.kaylakautai.inkle.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.kaylakautai.inkle.MainViewModel

/** The activity's [MainViewModel], provided once by `MainContent`. */
val LocalMainViewModel = staticCompositionLocalOf<MainViewModel> {
    error("LocalMainViewModel isn't provided: screens must be shown inside MainContent")
}

/**
 * Lets [viewModel] show app-wide UI (loading, dialogs, toasts) and ask for navigation, through
 * the activity's [MainViewModel]. Call it first in every screen.
 */
@Composable
fun ViewModelBinding(
    viewModel: BaseViewModel,
    mainViewModel: MainViewModel = LocalMainViewModel.current
) {
    viewModel.setMainViewModel(mainViewModel)
}
