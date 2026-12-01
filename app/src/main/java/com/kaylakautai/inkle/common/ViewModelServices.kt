package com.kaylakautai.inkle.common

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * What [BaseViewModel] needs from the app: the shared [ui] and a [context] to read strings from.
 * Every screen ViewModel takes one, so anything else all of them need goes here, not in each
 * constructor.
 */
class ViewModelServices @Inject constructor(
    @ApplicationContext val context: Context,
    val ui: AppUi
)
