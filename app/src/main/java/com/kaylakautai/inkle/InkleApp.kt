package com.kaylakautai.inkle

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class InkleApp : Application() {
    @Inject
    lateinit var activityLifecycleCallbacks: ReadingActivityLifecycleCallbacks

    override fun onCreate() {
        // Hilt injects the fields in super.onCreate().
        super.onCreate()
        // Must be in place before the first AI request (the provider is per build type).
        AppCheckSetup.install()
        registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
    }
}
