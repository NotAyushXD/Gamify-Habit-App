package com.ayushpant.habitquest.ui

import android.app.TimePickerDialog
import android.content.DialogInterface
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ayushpant.habitquest.data.AppDatabase
import com.ayushpant.habitquest.data.CampaignSave
import com.ayushpant.habitquest.data.CreatureLine
import com.ayushpant.habitquest.data.Habit
import com.ayushpant.habitquest.data.HabitRepository
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class PastFocusReviewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun dismissDoesNotLogAHabit() = review(confirm = false)

    @Test
    fun confirmUsesTheSavedDateAndTime() = review(confirm = true)

    private fun review(confirm: Boolean) {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = HabitRepository(db)
        val day = repo.today().minusDays(1)
        val id = runBlocking {
            val yesterday = java.time.Clock.fixed(day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(), java.time.ZoneId.systemDefault())
            HabitRepository(db, yesterday).saveHabit(Habit(name = "Read", windowStart = LocalTime.NOON, windowEnd = LocalTime.of(13, 0),
                basePoints = 10, creatureLine = CreatureLine.CALM, daysMask = 127, createdDate = day))
        }
        val focus = """{"day":${day.toEpochDay()},"startMin":1438,"habitId":$id,"end":1}"""
        db.campaign().put(CampaignSave(revision = "test", payload = """{"db":{"focus":$focus}}"""))
        val open = mutableStateOf(true)
        compose.setContent {
            if (open.value) PastFocusReview(db, repo, { open.value = false }) { habit, date, time ->
                runBlocking { repo.confirmPastFocus(habit, date, time) }
            }
        }
        compose.waitUntil(10000) { (ShadowDialog.getLatestDialog() as? TimePickerDialog)?.isShowing == true }
        val picker = ShadowDialog.getLatestDialog() as TimePickerDialog
        assertTrue(runBlocking { db.sessions().getConfirmed(id, day) }.isEmpty())
        compose.runOnIdle {
            if (confirm) picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            else picker.cancel()
        }
        // The positive button and dismissal callbacks run on Android's main queue.
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitUntil(5000) { !open.value }
        val sessions = runBlocking { db.sessions().getConfirmed(id, day) }
        if (confirm) assertEquals(LocalTime.of(23, 58), repo.localTimeOf(sessions.single().startTime))
        else assertTrue(sessions.isEmpty())
        assertTrue(runBlocking { db.sessions().getConfirmed(id, repo.today()) }.isEmpty())
        compose.waitForIdle()
        db.close()
    }
}
