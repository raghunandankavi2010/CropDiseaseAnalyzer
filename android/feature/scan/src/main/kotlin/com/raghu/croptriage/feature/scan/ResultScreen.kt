package com.raghu.croptriage.feature.scan

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raghu.croptriage.core.designsystem.BulletList
import com.raghu.croptriage.core.designsystem.ConfidenceBar
import com.raghu.croptriage.core.designsystem.SectionCard
import com.raghu.croptriage.core.designsystem.StatusColors
import com.raghu.croptriage.core.designsystem.TreatmentCardView
import com.raghu.croptriage.core.designsystem.rememberLocalImage
import com.raghu.croptriage.core.model.SAFE_GENERAL_STEPS
import com.raghu.croptriage.core.model.ScanStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(viewModel: ResultViewModel, onBack: () -> Unit, onAsk: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Result") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete this scan") } },
            )
        },
    ) { padding ->
        when (val s = state) {
            ResultUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            ResultUiState.Missing -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("This scan was deleted.") }
            is ResultUiState.Ready -> ResultBody(s, Modifier.padding(padding), onAsk = onAsk, onAskExpert = viewModel::askExpert)
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this scan?") },
        text = { Text("The photo and result are removed from this phone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; viewModel.delete(onBack) }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ResultBody(s: ResultUiState.Ready, modifier: Modifier, onAsk: (String) -> Unit, onAskExpert: () -> Unit) {
    val photo by rememberLocalImage(s.scan.imagePath, 720)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        photo?.let {
            Image(it, "Your leaf photo", Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
        }
        when (s.scan.status) {
            ScanStatus.REVIEWED -> ExpertVerdict(s)
            ScanStatus.ANSWERED -> Confident(s)
            ScanStatus.QUEUED, ScanStatus.UPLOADED -> Uncertain(s)
        }
        s.card?.let { card ->
            Text(card.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            TreatmentCardView(card)
            Button(onClick = { onAsk(card.classId) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Forum, null)
                Spacer(Modifier.width(8.dp))
                Text("Ask a question about this")
            }
        }
        if (s.scan.status == ScanStatus.ANSWERED) OutlinedButton(onClick = onAskExpert, Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PersonSearch, null)
            Spacer(Modifier.width(8.dp))
            Text("Doesn't look right? Ask an expert")
        }
    }
}

@Composable
private fun Confident(s: ResultUiState.Ready) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Most likely", style = MaterialTheme.typography.labelLarge)
            Text(s.names.first(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            s.scan.top.zip(s.names).forEach { (p, name) -> ConfidenceBar(name, p.confidence, s.threshold) }
            Text("Checked on this phone with model ${s.scan.modelVersion}.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Uncertain(s: ResultUiState.Ready) {
    val waiting = s.scan.status == ScanStatus.QUEUED
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.HourglassTop, null, tint = StatusColors.warning)
                Spacer(Modifier.width(8.dp))
                Text("Not sure. Sent to an expert.", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(
                if (waiting) "Waiting for a network connection. The photo will be sent automatically; you'll get a notification when an expert replies."
                else "An expert has the photo. You'll get a notification when they reply.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text("The model's guesses (not confident enough to act on):", style = MaterialTheme.typography.labelLarge)
            s.scan.top.zip(s.names).forEach { (p, name) -> ConfidenceBar(name, p.confidence, s.threshold) }
        }
    }
    SectionCard("Meanwhile, safe steps", Icons.Default.Verified) { BulletList(SAFE_GENERAL_STEPS) }
}

@Composable
private fun ExpertVerdict(s: ResultUiState.Ready) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Verified, null, tint = StatusColors.good)
                Spacer(Modifier.width(8.dp))
                Text("Expert's answer", style = MaterialTheme.typography.labelLarge)
            }
            Text(s.expertName ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            s.scan.expertNote?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}
