package com.ayushpant.habitquest.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/*
 * Two small, safe links to the phone's calendar. Neither needs a Google account:
 *  - "Add to calendar" opens the calendar app with a task filled in; the user taps Save there.
 *  - "Today's calendar" reads today's events (read only) and shows them next to the tasks.
 * A calendar event never marks anything done and never changes points.
 */

data class CalendarEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

object CalendarLink {
    const val DEFAULT_MINUTES = 30L

    /** Start and end in epoch milliseconds. Without a time the task becomes an all-day event (the calendar wants UTC midnight). */
    fun times(date: LocalDate, time: LocalTime?, zone: ZoneId = ZoneId.systemDefault()): Triple<Long, Long, Boolean> =
        if (time == null) {
            val start = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            Triple(start, start + 24 * 60 * 60 * 1000L, true)
        } else {
            val start = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
            Triple(start, start + DEFAULT_MINUTES * 60 * 1000L, false)
        }

    fun insertIntent(name: String, date: LocalDate, time: LocalTime?, zone: ZoneId = ZoneId.systemDefault()): Intent {
        val (begin, end, allDay) = times(date, time, zone)
        return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, name)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** The "show today's calendar" switch. A per-phone choice, off until the user turns it on. */
object CalendarPrefs {
    private const val PREFS = "calendar"
    private const val KEY = "show_today"

    fun on(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun set(context: Context, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
    fun granted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
}

object CalendarEvents {
    /** Today's events from the calendars the user has switched on, earliest first. Empty without permission or on any error. */
    fun today(context: Context, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<CalendarEvent> {
        if (!CalendarPrefs.granted(context)) return emptyList()
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.VISIBLE,
        )
        return runCatching {
            val out = mutableListOf<CalendarEvent>()
            context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(4) != 1) continue
                    val allDay = c.getInt(3) == 1
                    // All-day events are stored in UTC: show them on their own date, whatever the time zone.
                    if (allDay) {
                        val first = java.time.Instant.ofEpochMilli(c.getLong(1)).atZone(ZoneOffset.UTC).toLocalDate()
                        val last = java.time.Instant.ofEpochMilli(c.getLong(2) - 1).atZone(ZoneOffset.UTC).toLocalDate()
                        if (date < first || date > last) continue
                    }
                    out += CalendarEvent(c.getString(0)?.takeIf { it.isNotBlank() } ?: "(No title)", c.getLong(1), c.getLong(2), allDay)
                }
            }
            out.sortedWith(compareBy({ !it.allDay }, { it.begin }))
        }.getOrDefault(emptyList())
    }
}
