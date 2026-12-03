package com.kaylakautai.inkle

import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * App Check for debug builds: the debug provider, which works on an emulator. The first time an
 * AI request is made it logs a debug token (look for `DebugAppCheckProvider` in Logcat); add it
 * in the Firebase console under App Check > Apps > Manage debug tokens. Keep the token private.
 */
internal object AppCheckSetup {
    fun install() {
        Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    }
}
