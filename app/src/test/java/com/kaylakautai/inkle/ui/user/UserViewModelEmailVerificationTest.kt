package com.kaylakautai.inkle.ui.user

import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.auth.EmailVerificationStatus
import com.kaylakautai.inkle.auth.FakeAuthRepository
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.testing.BaseViewModelTest
import com.kaylakautai.inkle.testing.FakeClock
import com.kaylakautai.inkle.testing.FakeFirestore
import com.kaylakautai.inkle.testing.FakeSharedPreferences
import com.kaylakautai.inkle.testing.TestData
import com.kaylakautai.inkle.testing.str
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The "verify your email" card on the profile screen: when it shows, resending, and the thanks. */
class UserViewModelEmailVerificationTest : BaseViewModelTest() {

    private val authRepository = FakeAuthRepository().apply { current = TestData.authUser }
    private val fireRepository =
        FakeFirestore(currentUserId = { authRepository.currentUserId }).repository
    private lateinit var viewModel: UserViewModel

    @Before
    fun setUp() {
        viewModel = UserViewModel(
            fireRepository,
            authRepository,
            AppSettings(FakeSharedPreferences()),
            FakeClock(),
            services()
        )
    }

    @Test
    fun unverifiedEmailAccount_showsReminderWithTheirAddress() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING

        viewModel.loadUser()

        assertEquals(TestData.EMAIL, viewModel.uiState.value.unverifiedEmail)
        assertFalse(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun verifiedAccount_noReminderAndNoThanks() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.NOT_NEEDED

        viewModel.loadUser()

        assertNull(viewModel.uiState.value.unverifiedEmail)
        assertFalse(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun verifyingThenReturning_swapsReminderForThanksThenClears() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()
        assertNotNull(viewModel.uiState.value.unverifiedEmail)

        // User taps the link in the email, then comes back to the app (screen resumes).
        authRepository.verificationStatus = EmailVerificationStatus.JUST_VERIFIED
        viewModel.loadUser()

        assertNull(viewModel.uiState.value.unverifiedEmail)
        assertTrue(viewModel.uiState.value.emailJustVerified)

        // After the card has shown for a moment.
        viewModel.onEmailVerifiedShown()
        assertFalse(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun justVerified_thanksShownEvenAfterNotNow() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()
        viewModel.onDismissVerificationClick()

        authRepository.verificationStatus = EmailVerificationStatus.JUST_VERIFIED
        viewModel.loadUser()

        assertTrue(viewModel.uiState.value.emailJustVerified)
    }

    @Test
    fun resend_sendsOnceAndConfirms() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()

        viewModel.onResendVerificationClick()
        viewModel.onResendVerificationClick()

        assertEquals(1, authRepository.verificationEmailsRequested)
        assertTrue(viewModel.uiState.value.verificationResent)
        assertEquals(str(R.string.verify_email_resent), appUi.toastFlow.value)
    }

    @Test
    fun resend_fails_saysSoAndAllowsRetry() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        authRepository.verificationEmailSends = false
        viewModel.loadUser()

        viewModel.onResendVerificationClick()

        assertEquals(str(R.string.verify_email_resend_failed), appUi.toastFlow.value)
        assertEquals(false, viewModel.uiState.value.verificationResent)
    }

    @Test
    fun notNow_hidesReminderEvenWhenScreenReloads() = runTest {
        authRepository.verificationStatus = EmailVerificationStatus.PENDING
        viewModel.loadUser()

        viewModel.onDismissVerificationClick()
        viewModel.loadUser()

        assertNull(viewModel.uiState.value.unverifiedEmail)
    }
}
