package dev.stash.app.reminder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderTimeTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun oneHourIsExactlyThreeMillionSixHundredThousandMs() {
        assertEquals(1_000L + 3_600_000L, ReminderTime.inOneHour(1_000L))
    }

    @Test fun tomorrowNineAmFromTheEvening() {
        assertEquals(at(2026, 11, 30, 9, 0), ReminderTime.tomorrowNineAm(at(2026, 11, 29, 22, 30), zone))
    }

    @Test fun tomorrowNineAmFromEarlyMorningStillMeansNextDay() {
        assertEquals(at(2026, 11, 30, 9, 0), ReminderTime.tomorrowNineAm(at(2026, 11, 29, 1, 0), zone))
    }

    @Test fun tomorrowCrossesMonthEnd() {
        assertEquals(at(2026, 12, 1, 9, 0), ReminderTime.tomorrowNineAm(at(2026, 11, 30, 18, 0), zone))
    }

    @Test fun tomorrowCrossesYearEnd() {
        assertEquals(at(2027, 1, 1, 9, 0), ReminderTime.tomorrowNineAm(at(2026, 12, 31, 23, 0), zone))
    }
}
