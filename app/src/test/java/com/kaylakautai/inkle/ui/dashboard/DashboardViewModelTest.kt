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
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository()
    private val fireRepository = mockk<FireRepository>(relaxed = true)

    private fun viewModel() = DashboardViewModel(fireRepository, authRepository, services())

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
