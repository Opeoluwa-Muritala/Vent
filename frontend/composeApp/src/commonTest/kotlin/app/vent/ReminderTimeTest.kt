package app.vent

import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderTimeTest {
    @Test fun lateEveningReminderWrapsToTheNextDay() {
        assertEquals(900_000L, nextReminderTime(0L, 23 * 60 + 50, 5))
    }

    @Test fun selectingTheCurrentMinuteStillProducesAFutureReminder() {
        assertEquals(61_000L, nextReminderTime(1_000L, 600, 600))
    }
}
