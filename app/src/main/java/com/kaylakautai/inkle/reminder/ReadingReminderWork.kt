package com.kaylakautai.inkle.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kaylakautai.inkle.MainActivity
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.EXTRA_OPEN_TAB
import com.kaylakautai.inkle.ui.dashboard.linkKey
import com.kaylakautai.inkle.widget.ReadingWidgetStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts the daily reading reminder notification. Tapping opens the Session tab through the same
 * [EXTRA_OPEN_TAB] intent extra the home screen widget uses.
 */
internal object ReadingReminderNotifier {
    const val CHANNEL_ID = "daily_reading_reminder_v2"
    private const val LEGACY_CHANNEL_ID = "daily_reading_reminder"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_CODE = 1001

    /** Creates the high-importance reminder channel (for heads-up banners) and removes the old one. */
    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // Android ignores importance upgrades on an existing channel ID, so replace the v1 channel.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.reminder_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    /** Whether the app currently has permission to post notifications. */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Shows the daily reading reminder notification if permitted. */
    fun show(context: Context) {
        ensureChannel(context)
        // Explicit SDK + permission check around notify(), as Lint requires for POST_NOTIFICATIONS.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val openSession = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_TAB, DashboardTab.Session.linkKey()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_reminder)
            .setContentTitle(context.getString(R.string.reminder_notification_title))
            .setContentText(context.getString(R.string.reminder_notification_body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openSession)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    /** Opens Android's notification settings for Inkle, falling back to app details if unavailable. */
    fun openNotificationSettings(context: Context) {
        val notificationSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        val opened = runCatching { context.startActivity(notificationSettings) }.isSuccess
        if (!opened) {
            val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            runCatching { context.startActivity(appDetails) }
        }
    }
}

/**
 * Schedules the daily reading reminder with WorkManager. Uses a self-rescheduling unique
 * one-time request rather than a 24-hour periodic request so the wall-clock time stays accurate
 * across daylight-saving changes, and survives device reboots without extra receivers.
 */
@Singleton
class WorkManagerReadingReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock
) : ReadingReminderScheduler {

    override fun schedule(hour: Int, minute: Int) {
        enqueue(hour, minute, allowToday = true, policy = ExistingWorkPolicy.REPLACE)
    }

    override fun ensureScheduled(hour: Int, minute: Int) {
        enqueue(hour, minute, allowToday = true, policy = ExistingWorkPolicy.KEEP)
    }

    /**
     * Queues tomorrow's check from inside [ReadingReminderWorker]. Uses [ExistingWorkPolicy.APPEND_OR_REPLACE]
     * so the running worker isn't cancelled before returning success.
     */
    internal fun scheduleTomorrow(hour: Int, minute: Int) {
        enqueue(hour, minute, allowToday = false, policy = ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private fun enqueue(hour: Int, minute: Int, allowToday: Boolean, policy: ExistingWorkPolicy) {
        val delay = delayUntilNextReminder(ZonedDateTime.now(clock), hour, minute, allowToday)
        val request = OneTimeWorkRequestBuilder<ReadingReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
    }

    internal companion object {
        const val WORK_NAME = "daily_reading_reminder"
    }
}

/**
 * Runs at the reader's chosen time, checks the device's [ReadingWidgetStore] for whether they
 * are signed in and have already read today, posts the reminder if not, and schedules tomorrow's.
 * Constructed directly by WorkManager's default factory (no extra hilt-work dependency needed).
 */
class ReadingReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val clock = Clock.systemDefaultZone()
        val setting = AppSettings(applicationContext).reminder.value
        val snapshot = ReadingWidgetStore(applicationContext).load()
        val scheduler = WorkManagerReadingReminderScheduler(applicationContext, clock)

        runReadingReminder(
            setting = setting,
            snapshot = snapshot,
            today = LocalDate.now(clock),
            canNotify = { ReadingReminderNotifier.canNotify(applicationContext) },
            postNotification = { ReadingReminderNotifier.show(applicationContext) },
            scheduleTomorrow = scheduler::scheduleTomorrow
        )
        return Result.success()
    }
}
