package com.ayushpant.habitquest.ui

import android.Manifest
import android.app.Application
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import com.ayushpant.habitquest.calendar.CalendarEvents
import com.ayushpant.habitquest.calendar.CalendarPrefs
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver
import android.content.ContentProvider
import android.content.ContentValues

/** A calendar provider with fixed rows: title, begin, end, allDay, visible. */
private class FakeCalendar(val rows: List<Array<Any?>>) : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) =
        MatrixCursor(arrayOf("title", "begin", "end", "allDay", "visible")).also { c -> rows.forEach { c.addRow(it) } }
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
class CalendarEventsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 12, 27)
    private fun ms(h: Int, m: Int = 0) = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val utcMidnight = java.time.Instant.parse("2026-12-27T00:00:00Z").toEpochMilli()

    private fun load(vararg rows: Array<Any?>, permission: Boolean = true): List<com.ayushpant.habitquest.calendar.CalendarEvent> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        if (permission) shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, FakeCalendar(rows.toList()))
        return CalendarEvents.today(app, day, zone)
    }

    @Test fun `no permission means no events and no crash`() {
        assertEquals(emptyList<Any>(), load(arrayOf("Dentist", ms(9), ms(10), 0, 1), permission = false))
    }

    @Test fun `events come back with all-day first, then by start time, and hidden calendars are skipped`() {
        val events = load(
            arrayOf("Lunch", ms(13), ms(14), 0, 1),
            arrayOf("Standup", ms(9, 30), ms(10), 0, 1),
            arrayOf("Hidden calendar event", ms(11), ms(12), 0, 0),
            arrayOf("Holiday", utcMidnight, utcMidnight + 24 * 3_600_000L, 1, 1),
            arrayOf(null, ms(16), ms(17), 0, 1),
        )
        assertEquals(listOf("Holiday", "Standup", "Lunch", "(No title)"), events.map { it.title })
        assertEquals(true, events.first().allDay)
    }

    @Test fun `an all-day event from another date is not shown`() {
        val tomorrow = utcMidnight + 24 * 3_600_000L
        assertEquals(emptyList<Any>(), load(arrayOf("Tomorrow's holiday", tomorrow, tomorrow + 24 * 3_600_000L, 1, 1)))
    }

    @Test fun `the switch is off until the user turns it on`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(false, CalendarPrefs.on(app))
        CalendarPrefs.set(app, true)
        assertEquals(true, CalendarPrefs.on(app))
    }
}
