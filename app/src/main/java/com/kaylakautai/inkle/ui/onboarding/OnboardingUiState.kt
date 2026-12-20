package com.kaylakautai.inkle.ui.onboarding

import com.kaylakautai.inkle.model.DEFAULT_READING_GOAL
import com.kaylakautai.inkle.reminder.ReminderSetting

/** The three quick setup steps shown once after a brand-new account is created. */
enum class OnboardingStep {
    GOAL,
    REMINDER,
    FIRST_BOOK
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.GOAL,
    /** The current year, shown in the goal heading and saved alongside any reward. */
    val year: Int = 0,
    val goal: Int = DEFAULT_READING_GOAL,
    val reward: String = "",
    /** True while saving the yearly goal to Firestore, so Continue isn't tapped twice. */
    val savingGoal: Boolean = false,
    val reminderHour: Int = ReminderSetting.DEFAULT_HOUR,
    val reminderMinute: Int = ReminderSetting.DEFAULT_MINUTE,
    val showReminderTimePicker: Boolean = false,
    /** Set when the reader asks to open the phone's notification settings for Inkle. */
    val openNotificationSettings: Boolean = false
)
