package com.raghu.croptriage.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.scan.ScanRepository
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.designsystem.prettyLabel
import com.raghu.croptriage.core.model.Scan
import com.raghu.croptriage.core.model.ScanStatus
import com.raghu.croptriage.core.model.UNKNOWN_LABEL
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class HistoryRow(val scan: Scan, val title: String)

data class HistoryUiState(val loading: Boolean = true, val rows: List<HistoryRow> = emptyList(), val waitingForNetwork: Int = 0)

@HiltViewModel
class HistoryViewModel @Inject constructor(scans: ScanRepository, kb: KnowledgeBase, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<HistoryUiState> = combine(scans.observeAll(), scans.observeQueuedCount(), settings.settings) { list, queued, s ->
        Triple(list, queued, s.language)
    }.mapLatest { (list, queued, lang) ->
        val names = HashMap<String, String>()
        suspend fun title(label: String) = names.getOrPut(label) {
            if (label == UNKNOWN_LABEL) "Not recognised" else kb.card(label, lang)?.title ?: prettyLabel(label)
        }
        HistoryUiState(
            loading = false,
            rows = list.map { scan ->
                val label = if (scan.status == ScanStatus.REVIEWED) scan.expertLabel else scan.best?.label
                HistoryRow(scan, label?.let { title(it) } ?: "Unknown")
            },
            waitingForNetwork = queued,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())
}
