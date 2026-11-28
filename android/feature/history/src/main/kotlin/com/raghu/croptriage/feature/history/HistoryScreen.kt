package com.raghu.croptriage.feature.history

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raghu.croptriage.core.designsystem.StatusColors
import com.raghu.croptriage.core.designsystem.StatusPill
import com.raghu.croptriage.core.designsystem.rememberLocalImage
import com.raghu.croptriage.core.model.ScanStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onOpenScan: (String) -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("My scans") }) }) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.rows.isEmpty() -> Empty(Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.waitingForNetwork > 0) item { OfflineBanner(state.waitingForNetwork) }
                items(state.rows, key = { it.scan.id }) { row -> ScanRow(row, onClick = { onOpenScan(row.scan.id) }) }
            }
        }
    }
}

@Composable
private fun ScanRow(row: HistoryRow, onClick: () -> Unit) {
    val thumb by rememberLocalImage(row.scan.imagePath, 160)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    DateUtils.getRelativeTimeSpanString(row.scan.createdAtMillis).toString(),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPillFor(row.scan.status)
            }
        }
    }
}

@Composable
private fun StatusPillFor(status: ScanStatus) {
    val (text, color) = when (status) {
        ScanStatus.ANSWERED -> "Answered on phone" to StatusColors.good
        ScanStatus.QUEUED -> "Waiting for network" to StatusColors.warning
        ScanStatus.UPLOADED -> "With expert" to MaterialTheme.colorScheme.tertiary
        ScanStatus.REVIEWED -> "Expert replied" to MaterialTheme.colorScheme.primary
    }
    StatusPill(text, color)
}

@Composable
private fun OfflineBanner(count: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CloudOff, null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (count == 1) "1 photo will be sent to an expert when you're online." else "$count photos will be sent to an expert when you're online.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Empty(modifier: Modifier) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Spa, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(12.dp))
        Text("No scans yet", style = MaterialTheme.typography.titleLarge)
        Text("Photograph a sick leaf from the Scan tab. It works without internet.", textAlign = TextAlign.Center, color = Color.Unspecified)
    }
}
