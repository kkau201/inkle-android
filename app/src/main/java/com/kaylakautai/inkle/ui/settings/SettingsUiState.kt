package com.kaylakautai.inkle.ui.settings

import com.kaylakautai.inkle.export.ReadingExport
import com.kaylakautai.inkle.reminder.ReminderSetting
import com.kaylakautai.inkle.settings.ThemePreference
import com.kaylakautai.inkle.settings.WeekStart

data class SettingsUiState(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    /** The daily reading reminder switch and time. */
    val reminder: ReminderSetting = ReminderSetting(),
    /** Whether AI chapter summaries are shown on the Session screen. */
    val aiSummariesEnabled: Boolean = true,
    /** Which day the reading week starts on. */
    val weekStart: WeekStart = WeekStart.MONDAY,
    /** Whether the time picker dialog for the reminder is open. */
    val showReminderTimePicker: Boolean = false,
    /** Set when the reader asks to open the phone's notification settings for Inkle. */
    val openNotificationSettings: Boolean = false,
    /** The reader's books and sessions are being gathered for an export. */
    val exporting: Boolean = false,
    /** An export that's ready and waiting for the screen to share or save it. */
    val exportReady: ReadyExport? = null
) {
    /** True while an export is being gathered or handed off to the system. */
    val isExportBusy: Boolean
        get() = exporting || exportReady != null
}

/** What to do with a finished export. */
enum class ExportAction {
    /** Hand the files to the share sheet. */
    SHARE,

    /** Save the files in the Downloads folder. */
    SAVE
}

/** The files of an export, and what the reader asked to do with them. */
data class ReadyExport(val files: ReadingExport, val action: ExportAction)
