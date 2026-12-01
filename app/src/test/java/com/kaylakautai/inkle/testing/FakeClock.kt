package com.kaylakautai.inkle.testing

import com.google.firebase.Timestamp
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import java.util.Date

/**
 * A [Clock] whose time tests can change. It starts at the real time, so tests that don't care
 * about the date behave as before; call [set] to pin a day, such as the turn of the year.
 */
class FakeClock(
    private var current: Instant = Instant.now(),
    private val zone: ZoneId = ZoneId.systemDefault()
) : Clock() {

    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = FakeClock(current, zone)

    override fun instant(): Instant = current

    /** Sets the time to this date and time, in this clock's time zone. */
    fun set(year: Int, month: Month, day: Int, hour: Int = 12, minute: Int = 0) {
        current = instantAt(year, month, day, hour, minute, zone)
    }

    companion object {
        fun instantAt(
            year: Int,
            month: Month,
            day: Int,
            hour: Int = 12,
            minute: Int = 0,
            zone: ZoneId = ZoneId.systemDefault()
        ): Instant = LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant()

        fun timestampAt(year: Int, month: Month, day: Int, hour: Int = 12, minute: Int = 0): Timestamp =
            Timestamp(Date.from(instantAt(year, month, day, hour, minute)))
    }
}
