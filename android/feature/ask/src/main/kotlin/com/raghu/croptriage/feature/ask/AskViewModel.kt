package com.raghu.croptriage.feature.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raghu.croptriage.core.data.assistant.AnswerState
import com.raghu.croptriage.core.data.assistant.AssistantAvailability
import com.raghu.croptriage.core.data.assistant.AssistantRepository
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.model.TreatmentCard
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatTurn(val question: String, val answer: AnswerState)

@HiltViewModel(assistedFactory = AskViewModel.Factory::class)
class AskViewModel @AssistedInject constructor(
    @Assisted private val classId: String,
    private val kb: KnowledgeBase,
    private val assistant: AssistantRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    val card: StateFlow<TreatmentCard?> = settings.settings.mapLatest { kb.card(classId, it.language) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val availability: StateFlow<AssistantAvailability?> = assistant.availability()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _turns = MutableStateFlow<List<ChatTurn>>(emptyList())
    val turns: StateFlow<List<ChatTurn>> = _turns.asStateFlow()

    private var job: Job? = null
    val busy get() = job?.isActive == true

    fun ask(question: String) {
        val q = question.trim()
        val c = card.value ?: return
        if (q.isEmpty() || busy) return
        _turns.update { it + ChatTurn(q, AnswerState.Loading) }
        job = viewModelScope.launch {
            val lang = settings.settings.first().language
            assistant.ask(c, q, lang).collect { a -> _turns.update { list -> list.dropLast(1) + ChatTurn(q, a) } }
        }
    }

    fun download() = assistant.download()
    fun cancelDownload() = assistant.cancelDownload()

    @AssistedFactory
    interface Factory { fun create(classId: String): AskViewModel }
}
