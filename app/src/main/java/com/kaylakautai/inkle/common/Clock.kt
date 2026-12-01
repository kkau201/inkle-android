package com.kaylakautai.inkle.common

import com.google.firebase.Timestamp
import java.time.Clock
import java.time.LocalDate
import java.util.Date

/*
 * Code that depends on today's date or the current year asks an injected java.time.Clock, never
 * `Calendar.getInstance()` or `Timestamp.now()`, so tests can pick the day, including the turn of
 * the year. The app provides Clock.systemDefaultZone() (see AppModule). ViewModels read it and put
 * the results in their UI state; composables never ask for the time themselves.
 */

/** The calendar year of this clock, in its time zone. */
fun Clock.currentYear(): Int = LocalDate.now(this).year

/** This clock's current time as a Firestore [Timestamp]. */
fun Clock.timestamp(): Timestamp = Timestamp(Date.from(instant()))
