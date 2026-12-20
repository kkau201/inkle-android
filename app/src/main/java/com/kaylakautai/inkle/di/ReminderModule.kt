package com.kaylakautai.inkle.di

import com.kaylakautai.inkle.reminder.ReadingReminderScheduler
import com.kaylakautai.inkle.reminder.WorkManagerReadingReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ReminderModule {

    @Binds
    @Singleton
    abstract fun bindReadingReminderScheduler(
        impl: WorkManagerReadingReminderScheduler
    ): ReadingReminderScheduler
}
