package com.kaylakautai.inkle.ui.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.LoadingState
import com.kaylakautai.inkle.ui.components.InputForm
import com.kaylakautai.inkle.ui.components.LibraryPageTitle
import com.kaylakautai.inkle.ui.components.InkleButton
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.isAppInDarkTheme

@Composable
fun LoginScreen(viewModel: LoginViewModel = hiltViewModel()) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle()
    val loadingState = viewModel.getLoadingState().collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val isLogin = uiState.value.loginScreenState == LoginScreenState.LOGIN

    Column(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.background)
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { keyboardController?.hide() })
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 36.dp, bottom = 24.dp)
    ) {
        Image(
            // Fixed-colour copies, picked by the app's theme: the original's colours follow the
            // phone's night mode, which Settings > Appearance can differ from.
            painter = painterResource(
                id = if (isAppInDarkTheme()) R.drawable.inkle_logo_blot_dot_dark else R.drawable.inkle_logo_blot_dot_light
            ),
            contentDescription = stringResource(R.string.cont_desc_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(200.dp)
                .then(
                    // Debug builds with a dev account only: long-press the logo to fill the form.
                    if (uiState.value.devLoginAvailable) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures(onLongPress = { viewModel.onDevLoginFill() })
                        }
                    } else {
                        Modifier
                    }
                )
        )
        Spacer(modifier = Modifier.height(24.dp))
        LibraryPageTitle(
            text = stringResource(if (isLogin) R.string.login_title else R.string.register_title),
            modifier = Modifier.padding(top = 28.dp)
        )
        InputForm(
            loading = loadingState.value,
            email = uiState.value.email,
            onEmailChange = viewModel::onEmailChange,
            password = uiState.value.password,
            onPasswordChange = viewModel::onPasswordChange,
            passwordVisible = uiState.value.passwordVisibility,
            updatePasswordVisibility = viewModel::updatePasswordVisibility,
            keyboardController = keyboardController,
            submitText = if (isLogin) R.string.login else R.string.register,
            submitEnabled = uiState.value.isEmailValid && uiState.value.isPasswordValid && loadingState.value !is LoadingState.Loading,
            onSubmitClick = viewModel::onSubmitClick,
            errorMessage = uiState.value.errorMessage,
            showPasswordHint = !isLogin,
            modifier = Modifier.padding(top = 32.dp)
        )
        if (isLogin) {
            Text(
                text = stringResource(R.string.forgot_password),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 16.dp)
                    .clickable(enabled = loadingState.value !is LoadingState.Loading) {
                        keyboardController?.hide()
                        viewModel.onForgotPasswordClick()
                    }
            )
        }
        OrDivider(modifier = Modifier.padding(top = 24.dp))
        InkleButton(
            text = stringResource(R.string.continue_with_google),
            enabled = loadingState.value !is LoadingState.Loading,
            backgroundColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            onClick = {
                keyboardController?.hide()
                viewModel.onGoogleSignInClick()
            },
            modifier = Modifier
                .padding(top = 24.dp)
                .border(1.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
        )
        SwitchScreenSection(
            screenState = uiState.value.loginScreenState,
            onSwitchClick = viewModel::onSwitchScreens,
            modifier = Modifier.padding(top = 20.dp)
        )
    }
}

@Composable
private fun OrDivider(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = Muted.copy(alpha = 0.4f))
        Text(
            text = stringResource(R.string.or_divider),
            color = Muted,
            style = MaterialTheme.typography.bodySmall
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = Muted.copy(alpha = 0.4f))
    }
}

@Composable
fun SwitchScreenSection(
    screenState: LoginScreenState,
    onSwitchClick: (LoginScreenState) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(if (screenState == LoginScreenState.LOGIN) R.string.new_user else R.string.already_user),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = stringResource(if (screenState == LoginScreenState.LOGIN) R.string.sign_up else R.string.login),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clickable { onSwitchClick(LoginScreenState.switch(screenState)) }
        )
    }
}
