package com.raghu.croptriage.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

/** Latest measurement per metric, drawn over the app when "Debug overlay" is on. */
@Composable
fun DebugOverlay(modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val user by viewModel.user.collectAsStateWithLifecycle()
    val rows by viewModel.metrics.collectAsStateWithLifecycle()
    if (!user.showDebugOverlay) return
    val text = rows.joinToString("\n") { "${it.event}${if (it.detail.isNotEmpty()) "/${it.detail}" else ""}: ${String.format(Locale.US, "%.1f", it.median)} ${it.unit}" }
        .ifEmpty { "no measurements yet" }
    Text(
        text,
        modifier.statusBarsPadding().padding(8.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(8.dp),
        color = Color(0xFF9BE59A), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall,
    )
}
