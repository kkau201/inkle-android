package com.kaylakautai.inkle

import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * App Check for release builds: Play Integrity. It only works once the app is registered for it
 * in the Firebase console (with the release signing certificate's SHA-256) and the Play
 * Console's App integrity page is linked to the Firebase project. Until then AI requests are
 * refused and the app shows its "couldn't get a summary" message.
 */
internal object AppCheckSetup {
    fun install() {
        Firebase.appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
    }
}
