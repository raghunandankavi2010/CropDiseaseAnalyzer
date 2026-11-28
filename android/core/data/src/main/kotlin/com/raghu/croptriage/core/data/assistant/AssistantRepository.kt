package com.raghu.croptriage.core.data.assistant

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.raghu.croptriage.core.data.sync.DownloadState
import com.raghu.croptriage.core.data.sync.SyncScheduler
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.data.telemetry.Metric
import com.raghu.croptriage.core.data.telemetry.Telemetry
import com.raghu.croptriage.core.ml.ModelStore
import com.raghu.croptriage.core.ml.SlmEngine
import com.raghu.croptriage.core.ml.SlmEvent
import com.raghu.croptriage.core.ml.SlmException
import com.raghu.croptriage.core.ml.SlmSpec
import com.raghu.croptriage.core.model.AnswerGuard
import com.raghu.croptriage.core.model.AppLanguage
import com.raghu.croptriage.core.model.TreatmentCard
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile

sealed interface AnswerState {
    data object Loading : AnswerState
    data class Streaming(val text: String) : AnswerState
    /** [blocked]: the model stated a number that isn't on the card, so its answer was withheld. */
    data class Done(val text: String, val blocked: Boolean) : AnswerState
    data class Failed(val message: String) : AnswerState
}

/** Whether "Ask more" can be offered, and what stands in the way if not. */
sealed interface AssistantAvailability {
    data object Ready : AssistantAvailability
    data class NeedsDownload(val spec: SlmSpec, val download: DownloadState) : AssistantAvailability
    /** The phone has too little RAM (or is 32-bit); the treatment card still works. */
    data object Unsupported : AssistantAvailability
}

/**
 * Grounded Q&A on one treatment card. The card is the only context; numbers in the answer are checked
 * against the card while it streams, and the answer is cut off the moment one isn't on the card.
 */
@Singleton
class AssistantRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: SlmEngine,
    private val store: ModelStore,
    private val settings: SettingsRepository,
    private val sync: SyncScheduler,
    private val telemetry: Telemetry,
) {
    val loaded = engine.loaded

    fun availability(): Flow<AssistantAvailability> = flow {
        settings.slmSpec.collect { spec ->
            if (!canRun(spec)) emit(AssistantAvailability.Unsupported)
            else if (store.installedSlm(spec) != null) emit(AssistantAvailability.Ready)
            else sync.assistantDownload().transformWhile { state ->
                if (store.installedSlm(spec) != null) {
                    emit(AssistantAvailability.Ready); false
                } else {
                    emit(AssistantAvailability.NeedsDownload(spec, state)); true
                }
            }.collect { emit(it) }
        }
    }

    fun download() = sync.downloadAssistant()
    fun cancelDownload() = sync.cancelAssistantDownload()

    suspend fun deleteModel() {
        engine.release()
        store.deleteSlm()
    }

    fun release() = engine.release()

    fun ask(card: TreatmentCard, question: String, language: AppLanguage): Flow<AnswerState> = flow {
        emit(AnswerState.Loading)
        val spec = settings.slmSpec.first()
        var finished = false
        engine.generate(spec, systemPrompt(card, language), question).transformWhile { event ->
            when (event) {
                is SlmEvent.Partial -> {
                    if (!AnswerGuard.isSafe(completeNumbersOnly(event.text), card)) {
                        blocked(card, event.text); emit(AnswerState.Done(BLOCKED_TEXT, blocked = true)); finished = true; false
                    } else {
                        emit(AnswerState.Streaming(event.text)); true
                    }
                }
                is SlmEvent.Done -> {
                    val safe = AnswerGuard.isSafe(event.text, card)
                    if (!safe) blocked(card, event.text)
                    emit(AnswerState.Done(if (safe) event.text else BLOCKED_TEXT, blocked = !safe))
                    event.stats.loadMs?.let { telemetry.log(Metric.SLM_LOAD, it.toDouble(), "ms", event.stats.backend) }
                    telemetry.log(Metric.SLM_FIRST_TOKEN, event.stats.timeToFirstTokenMs.toDouble(), "ms", event.stats.backend)
                    event.stats.decodeTokensPerSecond?.let { telemetry.log(Metric.SLM_DECODE_SPEED, it, "tok/s", event.stats.backend) }
                    telemetry.logDeviceState("after_answer")
                    finished = true
                    false
                }
            }
        }.collect { emit(it) }
        if (!finished) emit(AnswerState.Done("", blocked = false))
    }.catch { e ->
        emit(AnswerState.Failed(if (e is SlmException) e.message ?: "The assistant failed" else "The assistant failed: ${e.javaClass.simpleName}"))
    }

    private suspend fun blocked(card: TreatmentCard, text: String) =
        telemetry.log(Metric.GUARD_BLOCKED, 1.0, "count", "${card.classId}: ${AnswerGuard.inventedNumbers(completeNumbersOnly(text), card)}")

    private fun canRun(spec: SlmSpec): Boolean {
        val am = context.getSystemService(ActivityManager::class.java)
        val total = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem
        val is64 = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" } // LiteRT-LM ships 64-bit libraries only
        return is64 && total >= spec.minRamBytes
    }

    companion object {
        const val BLOCKED_TEXT =
            "I can't answer that safely. Please follow the doses on the card above, or ask your agriculture officer."

        /** While streaming, a number at the very end may still be growing ("2" before "2.5"); don't judge it yet. */
        fun completeNumbersOnly(partial: String) = partial.replace(Regex("[\\d.,]+$"), "")

        fun systemPrompt(card: TreatmentCard, language: AppLanguage): String = buildString {
            appendLine("You are a crop health assistant helping a farmer. Answer ONLY from the treatment card below.")
            appendLine("Rules:")
            appendLine("- Use at most 5 short, simple sentences.")
            appendLine("- Never state a dose, quantity, interval or any number that is not written on the card.")
            appendLine("- If the card does not answer the question, say so and suggest asking a local agriculture officer.")
            appendLine("- Never recommend a chemical that is not on the card.")
            appendLine("- Answer in ${language.name.lowercase().replaceFirstChar { it.uppercase() }}.")
            appendLine()
            appendLine("TREATMENT CARD: ${card.title} (${card.crop})")
            appendLine(card.summary)
            appendLine("Symptoms: ${card.symptoms.joinToString("; ")}")
            appendLine("Field practices: ${card.cultural.joinToString("; ")}")
            if (card.organic.isNotEmpty()) appendLine("Organic options: ${card.organic.joinToString("; ")}")
            card.chemical.forEach { appendLine("Chemical: ${it.product}, dose ${it.dose}${if (it.interval.isNotBlank()) ", ${it.interval}" else ""}${if (it.notes.isNotBlank()) ". ${it.notes}" else ""}") }
            appendLine("Safety: ${card.safety.joinToString("; ")}")
        }
    }
}
