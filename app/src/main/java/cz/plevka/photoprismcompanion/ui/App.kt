package cz.plevka.photoprismcompanion.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import cz.plevka.photoprismcompanion.data.prefs.AppSettings
import cz.plevka.photoprismcompanion.data.prefs.SettingsStore
import cz.plevka.photoprismcompanion.sync.SyncRunner
import cz.plevka.photoprismcompanion.sync.SyncScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun App() {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    var status by remember { mutableStateOf("Ready") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            settings = settings.copy(sourceTreeUri = uri.toString())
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
                Text("PhotoPrism Companion", style = MaterialTheme.typography.headlineSmall)
                Text("One-way upload with a permanent local ledger.", style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()

                Text("Source", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (settings.sourceTreeUri.isBlank()) "No folder selected"
                    else settings.sourceTreeUri,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = { picker.launch(null) }) {
                    Text("Choose source folder")
                }

                HorizontalDivider()
                Text("Destination", style = MaterialTheme.typography.titleMedium)
                Field("Host", settings.host) { settings = settings.copy(host = it) }
                Field("Port", settings.port.toString(), KeyboardType.Number) {
                    settings = settings.copy(port = it.toIntOrNull() ?: 445)
                }
                Field("Share", settings.share) { settings = settings.copy(share = it) }
                Field("Inbox path", settings.inboxPath) { settings = settings.copy(inboxPath = it) }
                Field("Device name", settings.deviceName) { settings = settings.copy(deviceName = it) }
                Field("Domain", settings.domain) { settings = settings.copy(domain = it) }
                Field("User", settings.user) { settings = settings.copy(user = it) }
                Field("Password", settings.password, KeyboardType.Password) {
                    settings = settings.copy(password = it)
                }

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
                            scope.launch {
                                status = "Syncing..."
                                status = try {
                                    val result = withContext(Dispatchers.IO) {
                                        SyncRunner.run(context, settings)
                                    }
                                    "Uploaded ${result.uploaded}, skipped ${result.skipped}, failed ${result.failed}"
                                } catch (t: Throwable) {
                                    "Error: ${t.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Sync now") }
                }

                Button(
                    onClick = {
                        store.save(settings)
                        SyncScheduler.schedule(context)
                        status = "Daily sync scheduled (Wi-Fi only)"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Schedule daily") }

                Text(status, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
            }
        }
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
            androidx.compose.ui.text.input.VisualTransformation.None
        },
        modifier = Modifier.fillMaxWidth()
    )
}
