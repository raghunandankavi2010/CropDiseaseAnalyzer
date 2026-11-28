package com.raghu.croptriage.feature.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.scan.ScanRepository
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.model.Scan
import com.raghu.croptriage.core.model.ScanStatus
import com.raghu.croptriage.core.model.TreatmentCard
import com.raghu.croptriage.core.model.UNKNOWN_LABEL
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ResultUiState {
    data object Loading : ResultUiState
    data object Missing : ResultUiState
    data class Ready(
        val scan: Scan,
        /** The card to show: for the expert's label once reviewed, else the model's (only when confident). */
        val card: TreatmentCard?,
        /** Display names for the top predictions, in order. */
        val names: List<String>,
        val expertName: String?,
        val threshold: Float,
    ) : ResultUiState
}

@HiltViewModel(assistedFactory = ResultViewModel.Factory::class)
class ResultViewModel @AssistedInject constructor(
    @Assisted private val scanId: String,
    private val scans: ScanRepository,
    private val kb: KnowledgeBase,
    settings: SettingsRepository,
) : ViewModel() {

    val state: StateFlow<ResultUiState> = combine(scans.observe(scanId), settings.settings) { scan, s -> scan to s.language }
        .mapLatest { (scan, lang) ->
            if (scan == null) return@mapLatest ResultUiState.Missing
            val cardLabel = when (scan.status) {
                ScanStatus.REVIEWED -> scan.expertLabel
                ScanStatus.ANSWERED -> scan.best?.label
                else -> null // uncertain: never show a chemical card for a guess
            }
            suspend fun name(label: String) = if (label == UNKNOWN_LABEL) null else kb.card(label, lang)?.title
            ResultUiState.Ready(
                scan = scan,
                card = cardLabel?.let { kb.card(it, lang) },
                names = scan.top.map { name(it.label) ?: com.raghu.croptriage.core.designsystem.prettyLabel(it.label) },
                expertName = scan.expertLabel?.let { name(it) ?: com.raghu.croptriage.core.designsystem.prettyLabel(it) },
                threshold = scans.threshold(),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ResultUiState.Loading)

    fun askExpert() = viewModelScope.launch { scans.askExpert(scanId) }

    fun delete(onDone: () -> Unit) = viewModelScope.launch { scans.delete(scanId); onDone() }

    @AssistedFactory
    interface Factory { fun create(scanId: String): ResultViewModel }
}
