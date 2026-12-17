package com.ayushpant.habitquest.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ayushpant.habitquest.data.AppDatabase
import com.ayushpant.habitquest.data.CampaignStore
import com.ayushpant.habitquest.data.JournalEntry
import com.ayushpant.habitquest.data.Habit
import com.ayushpant.habitquest.data.Session
import com.ayushpant.habitquest.data.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val ORIGIN = "https://appassets.androidplatform.net"
private const val GAME = "$ORIGIN/vale/habit-quest.html"
private const val ATLAS = "$ORIGIN/vale/habit-quest-characters.html"
private val destinations = mapOf(
    "today" to "today", "journal" to "journal", "history" to "history", "habit" to "habit/0",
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
        return JSONObject().put("revision", save.revision).put("payload", save.payload).toString()
    }

    @JavascriptInterface fun save(revision: String, payload: String): Boolean = store.write(revision, payload)
}

private class CampaignClient(
    private val context: Context,
    private val navigate: (String) -> Unit,
) : WebViewClient() {
    private var snapshot: String? = null
    private var loaded = false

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
        loaded = url.substringBefore('#') == GAME
        if (loaded) publish(view)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        if (request.isForMainFrame && local(uri)) {
            if (uri.toString().substringBefore('#') in setOf(ATLAS, GAME)) return false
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
fun WorldScreen(db: AppDatabase, onNavigate: (String) -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val navigate by rememberUpdatedState(onNavigate)
    val client = remember(context) { CampaignClient(context) { navigate(it) } }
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
            loadUrl("$GAME#world")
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
        if (view.url?.substringBefore('#') == ATLAS) view.loadUrl("$GAME#world")
        else view.evaluateJavascript("Boolean(window.habitQuestBack && window.habitQuestBack())") {
            if (it != "true") onExit()
        }
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize(),
        onRelease = { it.destroy() }, update = { client.update(it, data) })
}
