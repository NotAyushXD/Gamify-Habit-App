package com.ayushpant.habitquest.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ayushpant.habitquest.data.AppDatabase
import com.ayushpant.habitquest.data.ProgressBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun ProgressBackupSection(db: AppDatabase, onRestored: () -> Unit, allowExport: Boolean = true) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    fun transfer(uri: Uri, restore: Boolean) {
        busy = true
        message = if (restore) "Restoring…" else "Saving backup…"
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val backup = ProgressBackup(db)
                    if (restore) checkNotNull(resolver.openInputStream(uri)).use { backup.restore(it) }
                    else checkNotNull(resolver.openOutputStream(uri, "wt")).use { backup.export(it) }
                }
                if (restore) onRestored()
                message = if (restore) "Progress restored." else "Backup saved."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                message = if (restore) "Could not restore this file. Your current progress is safe." else "Could not save the backup. Try another location."
            } finally { busy = false }
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { transfer(it, false) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pending = uri?.toString() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Progress backup", style = MaterialTheme.typography.titleMedium)
            Text("Save your habits, journal and journey together. Choose a private location outside the app so you can restore them after reinstalling.")
            Row {
                if (allowExport) TextButton(enabled = !busy, onClick = { create.launch("habit-quest-${LocalDate.now()}.json") }) { Text("Save backup") }
                TextButton(enabled = !busy, onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Restore backup") }
            }
            if (message.isNotEmpty()) Text(message)
        }
    }
    pending?.let { file ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Replace current progress?") },
            text = { Text("Restoring this backup replaces the habits, journal, rewards and campaign on this device.") },
            confirmButton = { TextButton(onClick = { pending = null; transfer(Uri.parse(file), true) }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } })
    }
}
