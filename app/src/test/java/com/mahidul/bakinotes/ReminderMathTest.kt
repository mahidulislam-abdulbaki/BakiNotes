package com.mahidul.bakinotes

import com.mahidul.bakinotes.notifications.ReminderMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderMathTest {
    private val day = ReminderMath.DAY_MS

    @Test fun oneTimeFutureReminderFiresAtItsTime() {
        assertEquals(10 * day, ReminderMath.nextFire(10 * day, 0, 5 * day))
    }

    @Test fun oneTimePastReminderDoesNotFire() {
        assertNull(ReminderMath.nextFire(2 * day, 0, 5 * day))
    }

    @Test fun repeatingPastReminderMovesToNextOccurrenceAfterNow() {
        // প্রতিদিন, শুরু হয়েছিল ০ দিনে, এখন ২.৫ দিন -> পরের ঘটনা ৩ দিনে
        assertEquals(3 * day, ReminderMath.nextFire(0, 1, 5 * day / 2))
    }

    @Test fun weeklyReminderUsesSevenDayStep() {
        // সাপ্তাহিক, শুরু ০, এখন ৮ দিন -> পরের ঘটনা ১৪ দিনে
        assertEquals(14 * day, ReminderMath.nextFire(0, 7, 8 * day))
    }
}
