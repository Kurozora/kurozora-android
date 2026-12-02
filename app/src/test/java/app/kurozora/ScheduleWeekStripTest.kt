package app.kurozora

import app.kurozora.ui.screens.detail.buildScheduleWeekDays
import app.kurozora.ui.screens.detail.scheduleReleaseDayOffset
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleWeekStripTest {

    @Test
    fun scheduleWeekStripCalculatesExactDayOffsetsAndHighlightsReleaseDay() {
        val utc: ZoneId = ZoneOffset.UTC
        // Monday, 2026-04-06 12:00:00 UTC
        val mondayNoon = LocalDate.of(2026, 4, 6).atTime(12, 0).toEpochSecond(ZoneOffset.UTC)
        val sameDayEvening = LocalDate.of(2026, 4, 6).atTime(23, 30).toEpochSecond(ZoneOffset.UTC)
        val thursdayMorning = LocalDate.of(2026, 4, 9).atTime(8, 0).toEpochSecond(ZoneOffset.UTC)
        val nextMonday = LocalDate.of(2026, 4, 13).atTime(12, 0).toEpochSecond(ZoneOffset.UTC)
        val nextWednesday = LocalDate.of(2026, 4, 15).atTime(12, 0).toEpochSecond(ZoneOffset.UTC)
        val twoDaysAgo = LocalDate.of(2026, 4, 4).atTime(12, 0).toEpochSecond(ZoneOffset.UTC)

        assertNull(scheduleReleaseDayOffset(null, mondayNoon, utc))
        assertEquals(0, scheduleReleaseDayOffset(sameDayEvening, mondayNoon, utc))
        assertEquals(3, scheduleReleaseDayOffset(thursdayMorning, mondayNoon, utc))
        assertEquals(7, scheduleReleaseDayOffset(nextMonday, mondayNoon, utc))
        assertEquals(-2, scheduleReleaseDayOffset(twoDaysAgo, mondayNoon, utc))

        // Release on same day (today) -> index 0 is both Today and Release Day
        val sameDayStrip = buildScheduleWeekDays(sameDayEvening, mondayNoon, utc, Locale.US)
        assertTrue(sameDayStrip[0].isToday)
        assertTrue(sameDayStrip[0].isReleaseDay)
        assertEquals(1, sameDayStrip.count { it.isReleaseDay })

        // Release in 3 days (Thursday) -> index 0 is Today (Monday), index 3 is Release Day (Thursday)
        val daysWithinWeek = buildScheduleWeekDays(thursdayMorning, mondayNoon, utc, Locale.US)
        assertEquals(7, daysWithinWeek.size)
        assertTrue(daysWithinWeek[0].isToday)
        assertFalse(daysWithinWeek[0].isReleaseDay)
        assertEquals(DayOfWeek.MONDAY, daysWithinWeek[0].dayOfWeek)
        assertEquals(DayOfWeek.THURSDAY, daysWithinWeek[3].dayOfWeek)
        assertTrue(daysWithinWeek[3].isReleaseDay)
        assertEquals(1, daysWithinWeek.count { it.isReleaseDay })
        assertEquals(1, daysWithinWeek.count { it.isToday })

        // Release 9 days out (next Wednesday) -> matches Wednesday column (index 2)
        val daysBeyondWeek = buildScheduleWeekDays(nextWednesday, mondayNoon, utc, Locale.US)
        assertTrue(daysBeyondWeek[2].isReleaseDay)
        assertEquals(DayOfWeek.WEDNESDAY, daysBeyondWeek[2].dayOfWeek)

        // Past or null release -> Today highlighted, zero release highlights
        val pastDays = buildScheduleWeekDays(twoDaysAgo, mondayNoon, utc, Locale.US)
        assertTrue(pastDays[0].isToday)
        assertEquals(0, pastDays.count { it.isReleaseDay })

        val nullDays = buildScheduleWeekDays(null, mondayNoon, utc, Locale.US)
        assertTrue(nullDays[0].isToday)
        assertEquals(0, nullDays.count { it.isReleaseDay })
    }
}
