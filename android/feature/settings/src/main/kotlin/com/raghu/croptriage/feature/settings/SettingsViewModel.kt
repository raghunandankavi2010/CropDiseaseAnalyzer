package com.raghu.croptriage.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raghu.croptriage.core.data.assistant.AssistantAvailability
import com.raghu.croptriage.core.data.assistant.AssistantRepository
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.data.settings.UserSettings
import com.raghu.croptriage.core.data.sync.SyncScheduler
import com.raghu.croptriage.core.data.telemetry.Telemetry
import com.raghu.croptriage.core.data.telemetry.percentiles
import com.raghu.croptriage.core.database.TelemetryEntity
import com.raghu.croptriage.core.ml.LeafClassifier
import com.raghu.croptriage.core.ml.VisionModelMeta
import com.raghu.croptriage.core.model.AppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MetricRow(val event: String, val unit: String, val count: Int, val median: Double, val p90: Double, val detail: String)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val assistant: AssistantRepository,
    private val classifier: LeafClassifier,
    private val kb: KnowledgeBase,
    private val sync: SyncScheduler,
    private val telemetry: Telemetry,
) : ViewModel() {
    val user: StateFlow<UserSettings> = settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())
    val assistantState: StateFlow<AssistantAvailability?> = assistant.availability().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val visionMeta: VisionModelMeta? get() = classifier.installedMeta()
    suspend fun kbVersion() = kb.version()

    val metrics: StateFlow<List<MetricRow>> = telemetry.recent(2000).map(::summarize)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Battery used per scan, from the charge counter logged after each scan (needs 2+ scans). */
    val batteryPerScan: StateFlow<Double?> = telemetry.recent(2000).map { rows ->
        val charge = rows.filter { it.event == "battery_charge" && it.detail == "after_scan" }.sortedBy { it.ts }
        if (charge.size < 2) null else (charge.first().value - charge.last().value) / (charge.size - 1)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setLanguage(l: AppLanguage) = viewModelScope.launch { settings.setLanguage(l) }
    fun setWifiOnly(v: Boolean) = viewModelScope.launch { settings.setWifiOnly(v); sync.schedulePeriodic() }
    fun setDebugOverlay(v: Boolean) = viewModelScope.launch { settings.setDebugOverlay(v) }
    fun checkForUpdates() = sync.refreshNow()
    fun downloadAssistant() = assistant.download()
    fun deleteAssistant() = viewModelScope.launch { assistant.deleteModel() }
    fun clearTelemetry() = viewModelScope.launch { telemetry.clear() }
    suspend fun exportCsv(): File = telemetry.exportCsv()

    private fun summarize(rows: List<TelemetryEntity>): List<MetricRow> =
        rows.groupBy { it.event to it.detail.takeIf { d -> d in listOf("GPU", "CPU", "NPU") }.orEmpty() }
            .mapNotNull { (key, list) ->
                val (median, p90) = percentiles(list.map { it.value }) ?: return@mapNotNull null
                MetricRow(key.first, list.first().unit, list.size, median, p90, key.second)
            }
            .sortedBy { it.event }
}
