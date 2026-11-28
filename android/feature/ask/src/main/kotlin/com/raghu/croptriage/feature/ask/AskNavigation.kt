package com.raghu.croptriage.feature.ask

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object LibraryKey : NavKey

@Serializable
data class CardKey(val classId: String) : NavKey

@Serializable
data class AskKey(val classId: String) : NavKey

fun EntryProviderScope<NavKey>.askEntries(onOpenCard: (String) -> Unit, onAsk: (String) -> Unit, onBack: () -> Unit) {
    entry<LibraryKey> { LibraryScreen(onOpenCard = onOpenCard) }
    entry<CardKey> { key ->
        CardScreen(
            viewModel = hiltViewModel<AskViewModel, AskViewModel.Factory>(key = "card-${key.classId}", creationCallback = { it.create(key.classId) }),
            onBack = onBack,
            onAsk = onAsk,
        )
    }
    entry<AskKey> { key ->
        AskScreen(
            viewModel = hiltViewModel<AskViewModel, AskViewModel.Factory>(key = "ask-${key.classId}", creationCallback = { it.create(key.classId) }),
            onBack = onBack,
        )
    }
}
