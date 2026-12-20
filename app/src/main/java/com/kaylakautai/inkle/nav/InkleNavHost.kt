package com.kaylakautai.inkle.nav

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.kaylakautai.inkle.ui.account.AccountScreen
import com.kaylakautai.inkle.ui.account.ChangeEmailScreen
import com.kaylakautai.inkle.ui.account.ChangePasswordScreen
import com.kaylakautai.inkle.ui.addbook.AddBookScreen
import com.kaylakautai.inkle.ui.dashboard.DashboardScreen
import com.kaylakautai.inkle.ui.details.DetailsScreen
import com.kaylakautai.inkle.ui.details.update.UpdateScreen
import com.kaylakautai.inkle.ui.login.LoginScreen
import com.kaylakautai.inkle.ui.onboarding.OnboardingScreen
import com.kaylakautai.inkle.ui.recap.RecapScreen
import com.kaylakautai.inkle.ui.settings.SettingsScreen
import com.kaylakautai.inkle.ui.user.update.UpdateUserScreen
import kotlinx.coroutines.flow.Flow

private const val SlideMillis = 700

/**
 * The app's screens and how to move between them. This is the one place that acts on
 * navigation requests: ViewModels ask through [Navigator] and [events] delivers them here.
 */
@Composable
fun InkleNavHost(events: Flow<NavigationEvent>) {
    val initialRoute = if (Firebase.auth.currentUser != null) Dashboard else Login
    // Saved with the instance state, so the screens come back after the process is killed.
    val backStack = rememberNavBackStack(initialRoute)
    val activity = LocalActivity.current

    LaunchedEffect(events) {
        events.collect { event ->
            if (backStack.applyNavigation(event)) activity?.finish()
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.applyNavigation(NavigateBack)) activity?.finish() },
        contentAlignment = Alignment.TopCenter,
        // Each screen gets its own saved state and ViewModels, cleared when it's left.
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        entryProvider = entryProvider {
            entry<Login> { LoginScreen() }
            entry<Onboarding> { key -> OnboardingScreen(key) }
            entry<Dashboard> { DashboardScreen() }
            entry<Details> { key -> DetailsScreen(key) }
            entry<UpdateBook> { key -> UpdateScreen(key) }
            entry<AddBook> { key -> AddBookScreen(key) }
            entry<UpdateUser> { UpdateUserScreen() }
            entry<Recap> { key -> RecapScreen(key) }
            entry<Settings> { SettingsScreen() }
            entry<Account> { AccountScreen() }
            entry<ChangePassword> { ChangePasswordScreen() }
            entry<ChangeEmail> { ChangeEmailScreen() }
        },
        transitionSpec = {
            slideInHorizontally(tween(SlideMillis)) { it } togetherWith
                slideOutHorizontally(tween(SlideMillis)) { -it }
        },
        popTransitionSpec = {
            slideInHorizontally(tween(SlideMillis)) { -it } togetherWith
                slideOutHorizontally(tween(SlideMillis)) { it }
        },
        predictivePopTransitionSpec = {
            slideInHorizontally(tween(SlideMillis)) { -it } togetherWith
                slideOutHorizontally(tween(SlideMillis)) { it }
        }
    )
}
