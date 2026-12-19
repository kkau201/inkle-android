package com.kaylakautai.inkle.ui.dashboard

import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.TestData.UID
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository()
    private val fireRepository = mockk<FireRepository>(relaxed = true)

    private val pendingTab = PendingDashboardTab()

    private fun viewModel() = DashboardViewModel(fireRepository, authRepository, pendingTab, services())

    // region Opening a tab from outside the app (the home screen widget)

    @Test
    fun startsOnHome_withNothingRequested() = runTest {
        assertEquals(DashboardTab.Home, viewModel().uiState.value.currentTab)
    }

    @Test
    fun requestedTab_madeBeforeTheDashboardExists_isShown() = runTest {
        // The app was started by the widget: the request is waiting when the screen is created.
        pendingTab.request(DashboardTab.Session)

        assertEquals(DashboardTab.Session, viewModel().uiState.value.currentTab)
    }

    @Test
    fun requestedTab_madeWhileTheDashboardIsOpen_isShown() = runTest {
        val viewModel = viewModel()
        viewModel.onTabClick(DashboardTab.Profile)

        pendingTab.request(DashboardTab.Session)

        assertEquals(DashboardTab.Session, viewModel.uiState.value.currentTab)
    }

    @Test
    fun requestedTab_isTakenOnce_soTheReaderCanMoveOn() = runTest {
        pendingTab.request(DashboardTab.Session)
        val viewModel = viewModel()

        viewModel.onTabClick(DashboardTab.Search)

        assertEquals(DashboardTab.Search, viewModel.uiState.value.currentTab)
        assertNull(pendingTab.requested.value)
    }

    // endregion

    @Test
    fun onLoad_startsListeningThenMigratesDataForSignedInUser() = runTest {
        authRepository.current = TestData.authUser
        coEvery { fireRepository.fetchUser(UID) } returns Result.success(TestData.profile)

        viewModel().onLoad()
        advanceUntilIdle()

        coVerifyOrder {
            fireRepository.startListening(UID)
            fireRepository.migrateUserData(UID)
        }
    }

    @Test
    fun onLoad_signedOut_doesNotMigrate() = runTest {
        authRepository.current = null

        viewModel().onLoad()
        advanceUntilIdle()

        coVerify(exactly = 0) { fireRepository.migrateUserData(any()) }
    }
}
