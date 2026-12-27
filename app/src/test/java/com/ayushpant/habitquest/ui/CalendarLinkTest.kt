package com.ayushpant.habitquest.ui

import android.provider.CalendarContract
import com.ayushpant.habitquest.calendar.CalendarLink
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarLinkTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 12, 28)

    @Test fun `a task with a time becomes a 30 minute event at that time`() {
        val i = CalendarLink.insertIntent("Call the bank", day, LocalTime.of(9, 30), zone)
        val begin = i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0)
        assertEquals(day.atTime(9, 30).atZone(zone).toInstant().toEpochMilli(), begin)
        assertEquals(begin + 30 * 60_000, i.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))
        assertEquals(false, i.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true))
        assertEquals("Call the bank", i.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(android.content.Intent.ACTION_INSERT, i.action)
    }

    @Test fun `a task with no time becomes an all-day event on its date in UTC`() {
        val i = CalendarLink.insertIntent("Renew passport", day, null, zone)
        val begin = i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0)
        assertEquals(java.time.Instant.parse("2026-12-28T00:00:00Z").toEpochMilli(), begin)
        assertEquals(begin + 24 * 3_600_000L, i.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))
        assertEquals(true, i.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
    }
}
