package com.raghu.croptriage.feature.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raghu.croptriage.core.data.assistant.AnswerState
import com.raghu.croptriage.core.data.assistant.AssistantAvailability
import com.raghu.croptriage.core.data.sync.DownloadState
import com.raghu.croptriage.core.designsystem.StatusColors
import java.util.Locale

private val SUGGESTIONS = listOf(
    "How do I stop it spreading?",
    "Which organic option should I try first?",
    "When is the best time to spray?",
    "Is it safe to eat the fruit?",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskScreen(viewModel: AskViewModel, onBack: () -> Unit) {
    val card by viewModel.card.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val turns by viewModel.turns.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(turns.size, (turns.lastOrNull()?.answer as? AnswerState.Streaming)?.text?.length) {
        if (turns.isNotEmpty()) list.animateScrollToItem(turns.size)
    }
    fun send(q: String) { viewModel.ask(q); input = "" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ask about ${card?.title ?: ""}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            when (val a = availability) {
                null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                AssistantAvailability.Unsupported -> Notice(
                    "This phone doesn't have enough memory for the offline assistant. The treatment card has everything you need; for more help, ask an expert from the scan result.",
                )
                is AssistantAvailability.NeedsDownload -> DownloadPrompt(a, viewModel::download, viewModel::cancelDownload)
                AssistantAvailability.Ready -> {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Text(
                                "Answers come only from the vetted card for this disease and run fully on your phone. Doses on the card always win.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(turns) { turn -> Turn(turn) }
                    }
                    if (turns.isEmpty()) LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SUGGESTIONS) { s -> SuggestionChip(onClick = { send(s) }, label = { Text(s) }) }
                    }
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                            placeholder = { Text("Type your question") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send(input) }),
                            maxLines = 3,
                        )
                        IconButton(onClick = { send(input) }, enabled = input.isNotBlank() && !viewModel.busy) {
                            Icon(Icons.AutoMirrored.Filled.Send, "Send")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Turn(turn: ChatTurn) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                turn.question,
                Modifier.widthIn(max = 300.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)).padding(12.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        val bubble = Modifier.widthIn(max = 320.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp)).padding(12.dp)
        when (val a = turn.answer) {
            AnswerState.Loading -> Row(bubble, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(8.dp))
                Text("Starting the assistant…")
            }
            is AnswerState.Streaming -> Text(a.text, bubble, style = MaterialTheme.typography.bodyLarge)
            is AnswerState.Done -> Column(bubble) {
                if (a.blocked) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GppMaybe, null, tint = StatusColors.warning)
                    Spacer(Modifier.size(6.dp))
                    Text("Answer withheld by the safety check", style = MaterialTheme.typography.labelMedium, color = StatusColors.warning)
                }
                Text(a.text, style = MaterialTheme.typography.bodyLarge)
            }
            is AnswerState.Failed -> Text(a.message, bubble, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DownloadPrompt(a: AssistantAvailability.NeedsDownload, onDownload: () -> Unit, onCancel: () -> Unit) {
    val mb = String.format(Locale.US, "%.0f", a.spec.sizeBytes / 1e6)
    Card(Modifier.padding(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Offline assistant", style = MaterialTheme.typography.titleLarge)
            Text("Answers follow-up questions about this card, on your phone, without internet. It's a one-time $mb MB download over Wi-Fi.")
            when (val d = a.download) {
                DownloadState.Idle -> Button(onClick = onDownload) { Icon(Icons.Default.Download, null); Spacer(Modifier.size(8.dp)); Text("Download ($mb MB, Wi-Fi)") }
                DownloadState.Waiting -> {
                    Text("Waiting for Wi-Fi…")
                    TextButton(onClick = onCancel) { Text("Cancel") }
                }
                is DownloadState.Running -> {
                    LinearProgressIndicator(progress = { d.progress }, Modifier.fillMaxWidth())
                    Text("${(d.progress * 100).toInt()}% · you can leave this screen")
                    TextButton(onClick = onCancel) { Text("Cancel") }
                }
                DownloadState.Failed -> {
                    Text("The download failed its safety check or was interrupted.", color = MaterialTheme.colorScheme.error)
                    Button(onClick = onDownload) { Text("Try again") }
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String) {
    Card(Modifier.padding(16.dp)) { Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
}
