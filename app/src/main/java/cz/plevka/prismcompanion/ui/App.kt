package cz.plevka.prismcompanion.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cz.plevka.prismcompanion.data.ledger.LedgerDatabase
import cz.plevka.prismcompanion.data.ledger.RUN_FAILED
import cz.plevka.prismcompanion.data.ledger.RUN_PARTIAL
import cz.plevka.prismcompanion.data.ledger.RUN_RUNNING
import cz.plevka.prismcompanion.data.ledger.RUN_SUCCESS
import cz.plevka.prismcompanion.data.ledger.SyncRun
import cz.plevka.prismcompanion.data.prefs.AppSettings
import cz.plevka.prismcompanion.data.prefs.FolderPair
import cz.plevka.prismcompanion.data.prefs.SettingsStore
import cz.plevka.prismcompanion.sync.SyncScheduler
import java.text.SimpleDateFormat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun App() {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    val runDao = remember { LedgerDatabase.get(context).syncRunDao() }
    val history by remember { runDao.recent(20) }.collectAsState(initial = emptyList<SyncRun>())
    var settings by remember { mutableStateOf(store.load()) }
    var timesText by remember {
        mutableStateOf(settings.schedule.times.joinToString(", "))
    }
    var editingPair by remember { mutableStateOf<FolderPair?>(null) }
    val currentEditing by rememberUpdatedState(editingPair)
    var status by remember { mutableStateOf("Ready") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            currentEditing?.let {
                editingPair = it.copy(sourceTreeUri = uri.toString())
            }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Prism Companion", style = MaterialTheme.typography.headlineSmall)
                Text("Works with PhotoPrism. One-way upload with a permanent local ledger.", style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Folder pairs", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = {
                            editingPair = FolderPair(
                                name = "New source",
                                sourceTreeUri = "",
                                targetSubdir = "new-source"
                            )
                        }
                    ) { Text("Add") }
                }

                if (settings.pairs.isEmpty()) {
                    Text("No sources yet. Add Camera, Screenshots, Downloads, etc.")
                }
                settings.pairs.forEach { pair ->
                    val run by remember(pair.id) {
                        runDao.latestForPair(pair.id)
                    }.collectAsState(initial = null)
                    PairCard(
                        pair = pair,
                        run = run,
                        onEdit = { editingPair = pair },
                        onEnabled = { enabled ->
                            settings = settings.copy(
                                pairs = settings.pairs.map {
                                    if (it.id == pair.id) it.copy(enabled = enabled) else it
                                }
                            )
                            store.save(settings)
                        }
                    )
                }

                HorizontalDivider()
                Text("Destination", style = MaterialTheme.typography.titleMedium)
                Field("Host", settings.host) { settings = settings.copy(host = it) }
                Field("Port", settings.port.toString(), KeyboardType.Number) {
                    settings = settings.copy(port = it.toIntOrNull() ?: 445)
                }
                Field("Share", settings.share) { settings = settings.copy(share = it) }
                Field("Inbox path", settings.inboxPath) { settings = settings.copy(inboxPath = it) }
                Field("Device ID", settings.deviceId) { id ->
                    val previousDefault = "_incoming/${settings.deviceId}"
                    settings = settings.copy(
                        deviceId = id.trim(),
                        inboxPath = if (settings.inboxPath == previousDefault) {
                            "_incoming/${id.trim()}"
                        } else {
                            settings.inboxPath
                        }
                    )
                }
                Text(
                    "Set the ID of an existing device to restore its ledger. Changing it starts a new ledger.",
                    style = MaterialTheme.typography.bodySmall
                )
                Field("Domain", settings.domain) { settings = settings.copy(domain = it) }
                Field("User", settings.user) { settings = settings.copy(user = it) }
                Field("Password", settings.password, KeyboardType.Password) {
                    settings = settings.copy(password = it)
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Schedule", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = settings.schedule.enabled,
                        onCheckedChange = {
                            settings = settings.copy(schedule = settings.schedule.copy(enabled = it))
                        }
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_LABELS.forEachIndexed { index, label ->
                        val day = index + 1
                        FilterChip(
                            selected = day in settings.schedule.days,
                            onClick = {
                                val days = settings.schedule.days.toMutableSet()
                                if (day in days) days.remove(day) else days.add(day)
                                settings = settings.copy(schedule = settings.schedule.copy(days = days))
                            },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = timesText,
                    onValueChange = {
                        timesText = it
                        settings = settings.copy(
                            schedule = settings.schedule.copy(times = parseTimes(it))
                        )
                    },
                    label = { Text("Times (HH:mm, comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val next = SyncScheduler.nextRun(ZonedDateTime.now(), settings.schedule)
                Text(
                    if (next == null) "No next run"
                    else "Next run: ${next.format(DateTimeFormatter.ofPattern("EEE yyyy-MM-dd HH:mm"))}",
                    style = MaterialTheme.typography.bodySmall
                )

                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            store.save(settings)
                            status = "Settings saved"
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save") }

                    Button(
                        onClick = {
                            store.save(settings)
                            SyncScheduler.syncNow(context)
                            status = "Sync started. Check the notification."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Sync now") }
                }
                Button(
                    onClick = {
                        store.save(settings)
                        SyncScheduler.scheduleNext(context, settings.schedule)
                        status = if (settings.schedule.enabled) "Schedule applied" else "Schedule disabled"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply schedule") }

                HorizontalDivider()
                Text("Recent syncs", style = MaterialTheme.typography.titleMedium)
                if (history.isEmpty()) {
                    Text("No sync runs yet")
                } else {
                    history.forEach { HistoryRow(it) }
                }

                Text(status, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    editingPair?.let { pair ->
        PairDialog(
            pair = pair,
            onDismiss = { editingPair = null },
            onChange = { editingPair = it },
            onChooseSource = { picker.launch(null) },
            onDelete = {
                settings = settings.copy(pairs = settings.pairs.filterNot { it.id == pair.id })
                store.save(settings)
                editingPair = null
            },
            onSave = {
                val exists = settings.pairs.any { it.id == pair.id }
                val pairs = if (exists) {
                    settings.pairs.map { if (it.id == pair.id) pair else it }
                } else {
                    settings.pairs + pair
                }
                settings = settings.copy(pairs = pairs)
                store.save(settings)
                editingPair = null
            }
        )
    }
}

@Composable
private fun PairCard(
    pair: FolderPair,
    run: SyncRun?,
    onEdit: () -> Unit,
    onEnabled: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(pair.name, style = MaterialTheme.typography.titleMedium)
                Switch(checked = pair.enabled, onCheckedChange = onEnabled)
            }
            Text(
                pair.sourceTreeUri.ifBlank { "No folder selected" },
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Target: ${pair.targetSubdir.ifBlank { "(inbox root)" }}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                runStatusText(run),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(onClick = onEdit) { Text("Edit") }
        }
    }
}

@Composable
private fun PairDialog(
    pair: FolderPair,
    onDismiss: () -> Unit,
    onChange: (FolderPair) -> Unit,
    onChooseSource: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Folder pair") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pair.name,
                    onValueChange = { onChange(pair.copy(name = it)) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pair.targetSubdir,
                    onValueChange = { onChange(pair.copy(targetSubdir = it)) },
                    label = { Text("Target subfolder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    pair.sourceTreeUri.ifBlank { "No folder selected" },
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = onChooseSource) { Text("Choose source folder") }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Enabled")
                    Switch(
                        checked = pair.enabled,
                        onCheckedChange = { onChange(pair.copy(enabled = it)) }
                    )
                }
                TextButton(onClick = onDelete) { Text("Delete pair") }
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun HistoryRow(run: SyncRun) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(run.pairName, style = MaterialTheme.typography.titleSmall)
            Text(
                SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(run.startedAt)),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            "${run.status}: ${run.uploaded} uploaded, ${run.skipped} skipped, ${run.failed} failed",
            style = MaterialTheme.typography.bodySmall
        )
        if (!run.error.isNullOrBlank()) {
            Text(
                run.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private fun runStatusText(run: SyncRun?): String {
    if (run == null) return "Never synced"
    return when (run.status) {
        RUN_RUNNING -> "Syncing ${run.processed}/${run.total}"
        RUN_SUCCESS -> "Last run: ${run.uploaded} uploaded, ${run.skipped} skipped"
        RUN_PARTIAL -> "Last run partial: ${run.uploaded} uploaded, ${run.failed} failed"
        RUN_FAILED -> "Last run failed: ${run.error ?: "unknown error"}"
        else -> run.status
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (keyboardType == KeyboardType.Password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        modifier = Modifier.fillMaxWidth()
    )
}

private fun parseTimes(raw: String): List<String> =
    raw.split(',').mapNotNull { part ->
        val pieces = part.trim().split(':')
        if (pieces.size != 2) return@mapNotNull null
        val hour = pieces[0].toIntOrNull() ?: return@mapNotNull null
        val minute = pieces[1].toIntOrNull() ?: return@mapNotNull null
        if (hour !in 0..23 || minute !in 0..59) return@mapNotNull null
        String.format(Locale.US, "%02d:%02d", hour, minute)
    }

private val DAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
