package com.raghu.croptriage.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raghu.croptriage.core.data.assistant.AssistantAvailability
import com.raghu.croptriage.core.data.sync.DownloadState
import com.raghu.croptriage.core.model.AppLanguage
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onOpenBenchmarks: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val user by viewModel.user.collectAsStateWithLifecycle()
    val assistant by viewModel.assistantState.collectAsStateWithLifecycle()
    val kbVersion by produceState<String?>(null) { value = viewModel.kbVersion() }
    val meta = viewModel.visionMeta

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Section("Language") {
                Text("Treatment cards are shown in this language (English when a card isn't translated yet).", style = MaterialTheme.typography.bodySmall)
                AppLanguage.entries.forEach { l ->
                    Row(
                        Modifier.fillMaxWidth().selectable(user.language == l, role = Role.RadioButton) { viewModel.setLanguage(l) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = user.language == l, onClick = null)
                        Text(l.nativeName, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Section("Sending photos to experts") {
                Toggle("Only use Wi-Fi", "Keep mobile data for calls; photos wait for Wi-Fi.", user.wifiOnlyUploads, viewModel::setWifiOnly)
            }
            Section("Offline assistant") {
                when (val a = assistant) {
                    null -> Unit
                    AssistantAvailability.Unsupported -> Text("Not available on this phone (needs more memory). Treatment cards work without it.")
                    AssistantAvailability.Ready -> {
                        Text("Installed. Answers questions about a card without internet.")
                        OutlinedButton(onClick = viewModel::deleteAssistant) { Text("Delete to free space") }
                    }
                    is AssistantAvailability.NeedsDownload -> {
                        val mb = String.format(Locale.US, "%.0f", a.spec.sizeBytes / 1e6)
                        Text("${a.spec.name}, $mb MB. Downloads over Wi-Fi only.")
                        when (val d = a.download) {
                            is DownloadState.Running -> LinearProgressIndicator(progress = { d.progress }, Modifier.fillMaxWidth())
                            DownloadState.Waiting -> Text("Waiting for Wi-Fi…")
                            else -> Button(onClick = viewModel::downloadAssistant) { Text("Download") }
                        }
                    }
                }
            }
            Section("Models") {
                Info("Disease model", meta?.let { "${it.version} (${it.crop}, ${it.labels.size} classes)" } ?: "Not installed")
                Info("Confidence needed", meta?.let { "${(it.threshold * 100).toInt()}% (calibrated, T=${it.temperature})" } ?: "-")
                Info("Treatment cards", kbVersion ?: "-")
                OutlinedButton(onClick = viewModel::checkForUpdates) { Text("Check for updates now") }
            }
            Section("For developers") {
                Toggle("Debug overlay", "Shows model latency and memory on screen.", user.showDebugOverlay, viewModel::setDebugOverlay)
                TextButton(onClick = onOpenBenchmarks) { Text("Benchmarks") }
            }
            Text(
                "CropTriage gives first-line guidance only. Always follow the product label, and confirm with your local Krishi Vigyan Kendra or agriculture officer before spraying.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
