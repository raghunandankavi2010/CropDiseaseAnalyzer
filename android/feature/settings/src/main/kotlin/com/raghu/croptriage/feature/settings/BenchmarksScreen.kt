package com.raghu.croptriage.feature.settings

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BenchmarksScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val rows by viewModel.metrics.collectAsStateWithLifecycle()
    val battery by viewModel.batteryPerScan.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Benchmarks") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            val file = viewModel.exportCsv()
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }, "Export telemetry"))
                        }
                    }) { Icon(Icons.Default.Share, "Export as CSV") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Measured on this phone. Run 20 scans in a row for the battery figure.", style = MaterialTheme.typography.bodySmall)
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row { listOf("Metric" to 150, "Backend" to 70, "n" to 40, "Median" to 80, "p90" to 80, "Unit" to 60).forEach { (h, w) -> Cell(h, w, bold = true) } }
                HorizontalDivider()
                rows.forEach { r ->
                    Row {
                        Cell(r.event, 150); Cell(r.detail, 70); Cell("${r.count}", 40)
                        Cell(fmt(r.median), 80); Cell(fmt(r.p90), 80); Cell(r.unit, 60)
                    }
                }
            }
            battery?.let { Text("Battery per scan: ${fmt(it)} mAh", style = MaterialTheme.typography.titleSmall) }
            OutlinedButton(onClick = viewModel::clearTelemetry) { Text("Clear measurements") }
        }
    }
}

@Composable
private fun Cell(text: String, width: Int, bold: Boolean = false) =
    Text(text, Modifier.width(width.dp).padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.SemiBold else null)

private fun fmt(v: Double) = String.format(Locale.US, if (v >= 100) "%.0f" else "%.1f", v)
