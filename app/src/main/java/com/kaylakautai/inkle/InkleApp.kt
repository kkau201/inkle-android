package com.kaylakautai.inkle

import android.app.Application
import com.kaylakautai.inkle.reminder.ReadingReminderNotifier
import com.kaylakautai.inkle.reminder.ReadingReminderScheduler
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.widget.ReadingWidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class InkleApp : Application() {
    @Inject
    lateinit var activityLifecycleCallbacks: ReadingActivityLifecycleCallbacks

    @Inject
    lateinit var readingWidgetUpdater: ReadingWidgetUpdater

    @Inject
    lateinit var appSettings: AppSettings

    @Inject
    lateinit var reminderScheduler: ReadingReminderScheduler

    override fun onCreate() {
        // Hilt injects the fields in super.onCreate().
        super.onCreate()
        // Must be in place before the first AI request (the provider is per build type).
        AppCheckSetup.install()
        registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
        // Keeps the home screen widget (and the daily reminder's days-read check) in step with sessions.
        readingWidgetUpdater.start()
        ReadingReminderNotifier.ensureChannel(this)
        val reminder = appSettings.reminder.value
        if (reminder.enabled) {
            reminderScheduler.ensureScheduled(reminder.hour, reminder.minute)
        }
    }
}
