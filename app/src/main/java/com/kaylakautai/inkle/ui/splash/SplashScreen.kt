package com.kaylakautai.inkle.ui.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.common.ViewModelBinding

@Composable
fun SplashScreen(viewModel: SplashViewModel = hiltViewModel()) {
    // SplashViewModel decides where to go (login, dashboard or an error dialog) on its own.
    ViewModelBinding(viewModel)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(color = MaterialTheme.colorScheme.background)
    ) {
        SplashLottie()
    }
}

@Composable
fun SplashLottie() {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.reading))
    LottieAnimation(composition = composition, iterations = LottieConstants.IterateForever)
}