package com.ayushpant.habitquest.ui

import com.ayushpant.habitquest.scoring.PauseRules
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.DialogInterface
import android.net.Uri
import android.text.format.DateFormat
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ayushpant.habitquest.data.AppDatabase
import com.ayushpant.habitquest.data.CampaignStore
import com.ayushpant.habitquest.data.Habit
import com.ayushpant.habitquest.data.HabitRepository
import com.ayushpant.habitquest.data.JournalEntry
import com.ayushpant.habitquest.data.Session
import com.ayushpant.habitquest.data.Task
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val ORIGIN = "https://appassets.androidplatform.net"
private const val GAME = "$ORIGIN/vale/habit-quest.html"
private const val ATLAS = "$ORIGIN/vale/habit-quest-characters.html"
private val destinations = mapOf(
    "focus-review" to "focus-review",
    "world" to "world", "companion" to "companion", "insights" to "insights", "today" to "today", "journal" to "journal", "history" to "history", "habit" to "habit/0",
    "task" to "task/0", "settings" to "settings", "zones" to "zones",
)

private fun minute(time: Long): Int =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalTime().toSecondOfDay() / 60

private fun <T> List<T>.rows(convert: (T) -> JSONObject) = JSONArray().apply {
    for (row in this@rows) put(convert(row))
}

internal fun worldSnapshot(habits: List<Habit>, sessions: List<Session>, tasks: List<Task>, journal: List<JournalEntry>) =
    JSONObject().apply {
        put("journal", JSONObject().apply {
            journal.forEach { put(it.day.toEpochDay().toString(), JSONObject().put("score", it.score ?: 0).put("note", it.note)) }
        })
        // Easy-week pauses as epoch-day ranges: the World's own streak engine must treat them as rest days too.
        put("paused", org.json.JSONArray().apply {
            PauseRules.all().forEach { put(org.json.JSONArray().put(it.first.toEpochDay()).put(it.second.toEpochDay())) }
        })
        put("habits", habits.rows { h ->
            JSONObject().put("id", h.id).put("name", h.name).put("type", h.type.name)
                .put("created", h.createdDate.toEpochDay()).put("active", h.active)
                .put("mask", h.mbsMask).put("daysMask", h.daysMask)
                .put("ws", h.windowStart.toSecondOfDay() / 60).put("we", h.windowEnd.toSecondOfDay() / 60)
        })
        put("sessions", sessions.rows { s ->
            JSONObject().put("id", s.id).put("habitId", s.habitId).put("day", s.day.toEpochDay())
                .put("start", minute(s.startTime)).put("end", s.endTime?.let(::minute))
                .put("status", s.status.name).put("source", s.source.name).put("evidence", s.evidenceFound)
        })
        put("tasks", tasks.rows { t ->
            JSONObject().put("id", t.id).put("name", t.name).put("mask", t.mbsMask)
                .put("created", t.createdDate.toEpochDay()).put("due", t.dueDate.toEpochDay())
                .put("active", t.active).put("doneDay", t.doneDay?.toEpochDay())
                .put("doneMin", t.doneAt?.let(::minute))
        })
    }.toString()

// Android calls these two synchronous methods on its private WebView bridge thread.
private class WorldPersistence(private val store: CampaignStore) {
    @JavascriptInterface fun open(): String {
        val save = store.open()
        return JSONObject().put("revision", save.revision).put("payload", save.payload)
            .put("firstRewardDay", store.firstRewardDay(save)?.toEpochDay()).toString()
    }

    @JavascriptInterface fun save(revision: String, payload: String): Boolean = store.write(revision, payload)
}

private class CampaignClient(
    private val context: Context,
    private var section: String,
    private var appearance: String,
    private val navigate: (String) -> Unit,
) : WebViewClient() {
    private var snapshot: String? = null
    private var loaded = false
    fun startUrl() = "$GAME?appearance=$appearance#$section"

    fun appearance(view: WebView, value: String) {
        if (appearance == value) return
        appearance = value
        if (loaded) applyAppearance(view)
    }

    private fun applyAppearance(view: WebView) {
        view.evaluateJavascript("window.dispatchEvent(new CustomEvent('habitquest-appearance',{detail:'$appearance'}))", null)
    }

    fun select(view: WebView, next: String) {
        if (section == next) return
        section = next
        if (view.url?.substringBefore('#')?.substringBefore('?') == GAME) {
            view.evaluateJavascript("location.replace('#$next')", null)
        } else view.loadUrl(startUrl())
    }

    fun update(view: WebView, next: String?) {
        if (snapshot == next) return
        snapshot = next
        if (loaded) publish(view)
    }

    private fun publish(view: WebView) {
        val data = snapshot ?: return
        view.evaluateJavascript(
            "window.habitQuestSnapshot = JSON.parse(" + JSONObject.quote(data) +
                "); window.dispatchEvent(new Event('habitquest-data'));", null,
        )
    }

    override fun onPageFinished(view: WebView, url: String) {
        loaded = url.substringBefore('#').substringBefore('?') == GAME
        if (loaded) { applyAppearance(view); publish(view) }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        if (request.isForMainFrame && local(uri)) {
            if (uri.toString().substringBefore('#').substringBefore('?') in setOf(ATLAS, GAME)) return false
            if (uri.path.orEmpty().startsWith("/native/")) destinations[uri.lastPathSegment]?.let(navigate)
        }
        return true
    }

    private fun local(uri: Uri) = uri.scheme == "https" && uri.encodedAuthority == "appassets.androidplatform.net"

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
        val uri = request.url
        val path = uri.path.orEmpty()
        if (local(uri) && path.startsWith("/vale/") && path.split('/').none { it == ".." || it == "." }) {
            try {
                val mime = when (val ext = path.substringAfterLast('.')) {
                    "js" -> "application/javascript"
                    "css" -> "text/css"
                    else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                }
                val headers = mapOf("Content-Security-Policy" to "frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'")
                return WebResourceResponse(mime, null, 200, "OK", headers, context.assets.open(path.drop(1)))
            } catch (_: IOException) { /* Return a local 404 for missing assets. */ }
        }
        return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(byteArrayOf()))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WorldScreen(db: AppDatabase, repo: HabitRepository, section: String, onNavigate: (String) -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val navigate by rememberUpdatedState(onNavigate)
    val exit by rememberUpdatedState(onExit)
    val background = MaterialTheme.colorScheme.background
    val appearance = if (background.luminance() > .5f) "light" else "dark"
    var reviewing by remember { mutableStateOf(false) }
    val client = remember(context) { CampaignClient(context, section, appearance) {
        if (it == "focus-review") reviewing = true else navigate(it)
    } }
    val focusScope = rememberCoroutineScope()
    if (reviewing) PastFocusReview(db, repo, { reviewing = false }) { id, day, time ->
        focusScope.launch { repo.confirmPastFocus(id, day, time) }
    }
    val data by remember(db) {
        combine(db.habits().observeAll(),
            db.sessions().observeConfirmedBetween(LocalDate.of(1970, 1, 1), LocalDate.of(9999, 12, 31)),
            db.tasks().observeForWorld(), db.journal().observeAll(), ::worldSnapshot).flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val view = remember(context, client) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            addJavascriptInterface(WorldPersistence(CampaignStore(db)), "ValeCampaign")
            webViewClient = client
            // Match the first frame of the Vale artwork before WebView has a document.
            setBackgroundColor(0xFF234B42.toInt())
            loadUrl(client.startUrl())
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    view.evaluateJavascript("window.dispatchEvent(new Event('pagehide'))", null)
                    view.onPause()
                }
                Lifecycle.Event.ON_RESUME -> view.onResume()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    BackHandler {
        if (view.url?.substringBefore('#')?.substringBefore('?') == ATLAS) {
            val history = view.copyBackForwardList()
            val previous = if (history.currentIndex > 0) history.getItemAtIndex(history.currentIndex - 1).url else null
            if (previous?.substringBefore('#')?.substringBefore('?') == GAME) view.goBack()
            else view.loadUrl(client.startUrl())
        }
        else view.evaluateJavascript("Boolean(window.habitQuestBack && window.habitQuestBack())") {
            if (it != "true" && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) exit()
        }
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize(),
        onRelease = { it.destroy() }, update = {
            client.appearance(it, appearance); client.select(it, section); client.update(it, data)
        })
}

// The page may request a review, never a write. Read the timer from the saved
// campaign and require an explicit tap in the native time picker.
@Composable
fun PastFocusReview(
    db: AppDatabase,
    repo: HabitRepository,
    close: () -> Unit,
    confirm: (Long, LocalDate, LocalTime) -> Unit,
) {
    val context = LocalContext.current
    val payload by remember(db) { db.campaign().observePayload() }.collectAsStateWithLifecycle(initialValue = null)
    val focus = remember(payload) {
        payload?.let { runCatching { JSONObject(it).getJSONObject("db").optJSONObject("focus") }.getOrNull() }
    }
    val id = focus?.optLong("habitId") ?: 0L
    val end = focus?.optLong("end") ?: 0L
    val day = focus?.optLong("day")?.takeIf { it in 0..repo.today().toEpochDay() }?.let(LocalDate::ofEpochDay)
    var habit by remember(id, day, end) { mutableStateOf<Habit?>(null) }
    LaunchedEffect(payload != null, id, day, end) {
        if (payload == null) return@LaunchedEffect
        if (day == null) { close(); return@LaunchedEffect }
        val item = repo.getHabit(id)
        if (item == null || !item.active || day < item.createdDate || day >= repo.today() ||
            end <= 0 || end > System.currentTimeMillis()) close()
        else habit = item
    }
    val item = habit ?: return
    if (day == null) return
    DisposableEffect(id, day, end) {
        val minute = focus.optInt("startMin", -1)
        val time = if (minute in 0..1439) LocalTime.ofSecondOfDay(minute * 60L) else item.windowStart
        val picker = TimePickerDialog(context, { _, h, m ->
            confirm(id, day, LocalTime.of(h, m))
        }, time.hour, time.minute, DateFormat.is24HourFormat(context))
        picker.setTitle(item.name + " · " + day.format(DateTimeFormatter.ofPattern("d MMM yyyy")))
        picker.setOnDismissListener { close() }
        picker.show()
        picker.getButton(DialogInterface.BUTTON_POSITIVE).text = "Confirm habit"
        onDispose { picker.setOnDismissListener(null); picker.dismiss() }
    }
}
