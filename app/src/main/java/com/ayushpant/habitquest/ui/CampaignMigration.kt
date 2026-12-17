package com.ayushpant.habitquest.ui

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.ayushpant.habitquest.data.AppDatabase
import com.ayushpant.habitquest.data.CampaignStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.resume

/** Read the previous APK's exact origin once, including for users who open Backup before World. */
@SuppressLint("SetJavaScriptEnabled")
private suspend fun importCampaign(context: Context, db: AppDatabase) {
    if (withContext(Dispatchers.IO) { db.campaign().get() != null }) return
    val web = WebView(context)
    try {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            blockNetworkLoads = true
            allowFileAccess = false
            allowContentAccess = false
        }
        val legacy = suspendCancellableCoroutine<String?> { continuation ->
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript("({legacy: localStorage.getItem('habit-quest:campaign:v1')})") { result ->
                        if (continuation.isActive) continuation.resumeWith(runCatching {
                            val value = JSONObject(result).get("legacy")
                            if (value == JSONObject.NULL) null else value as String
                        })
                    }
                }
            }
            web.loadDataWithBaseURL("https://appassets.androidplatform.net/vale/migrate", "<html></html>", "text/html", "utf-8", null)
        }
        withContext(Dispatchers.IO) { CampaignStore(db).migrateLegacy(legacy) }
        if (legacy != null) suspendCancellableCoroutine { continuation ->
            web.evaluateJavascript("localStorage.removeItem('habit-quest:campaign:v1')") {
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
    } finally {
        web.destroy()
    }
}

@Composable
fun campaignReady(db: AppDatabase, onRestored: () -> Unit): Boolean {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(db, attempt) {
        error = false
        try {
            importCampaign(context, db)
            ready = true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = true }
    }
    if (ready) return true
    if (error) Column {
        Text("Your saved journey could not be opened. Your previous save is still on this device.")
        Button(onClick = { attempt++ }) { Text("Try again") }
        ProgressBackupSection(db, onRestored = { onRestored(); attempt++ }, allowExport = false)
    } else Text("Opening Habit Quest…")
    return false
}
