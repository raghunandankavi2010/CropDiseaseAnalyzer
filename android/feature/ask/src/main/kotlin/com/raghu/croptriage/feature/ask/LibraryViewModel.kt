package com.raghu.croptriage.feature.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.model.TreatmentCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class LibraryUiState(val query: String = "", val results: List<TreatmentCard> = emptyList(), val searching: Boolean = false)

/** All cards, or the best matches for typed symptoms (offline full-text search). */
@OptIn(FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(kb: KnowledgeBase, settings: SettingsRepository) : ViewModel() {
    val query = MutableStateFlow("")

    val state: StateFlow<LibraryUiState> = combine(query.debounce(250), settings.settings) { q, s -> q to s.language }
        .mapLatest { (q, lang) ->
            val cards = if (q.isBlank()) kb.all(lang) else kb.search(q, lang, limit = 5)
            LibraryUiState(q, cards, searching = q.isNotBlank())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())
}
