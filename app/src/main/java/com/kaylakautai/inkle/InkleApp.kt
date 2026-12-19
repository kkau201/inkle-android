package com.kaylakautai.inkle

import android.app.Application
import com.kaylakautai.inkle.widget.ReadingWidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class InkleApp : Application() {
    @Inject
    lateinit var activityLifecycleCallbacks: ReadingActivityLifecycleCallbacks

    @Inject
    lateinit var readingWidgetUpdater: ReadingWidgetUpdater

    override fun onCreate() {
        // Hilt injects the fields in super.onCreate().
        super.onCreate()
        // Must be in place before the first AI request (the provider is per build type).
        AppCheckSetup.install()
        registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
        // Keeps the home screen widget in step with the reader's sessions.
        readingWidgetUpdater.start()
    }
}
