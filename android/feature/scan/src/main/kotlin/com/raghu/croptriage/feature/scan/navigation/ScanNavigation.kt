package com.raghu.croptriage.feature.scan.navigation

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.raghu.croptriage.feature.scan.ResultScreen
import com.raghu.croptriage.feature.scan.ResultViewModel
import com.raghu.croptriage.feature.scan.ScanScreen
import kotlinx.serialization.Serializable

@Serializable
data object ScanKey : NavKey

@Serializable
data class ResultKey(val scanId: String) : NavKey

fun EntryProviderScope<NavKey>.scanEntries(onResult: (String) -> Unit, onBack: () -> Unit, onAsk: (String) -> Unit) {
    entry<ScanKey> { ScanScreen(onResult = onResult) }
    entry<ResultKey> { key ->
        ResultScreen(
            viewModel = hiltViewModel<ResultViewModel, ResultViewModel.Factory>(key = key.scanId, creationCallback = { it.create(key.scanId) }),
            onBack = onBack,
            onAsk = onAsk,
        )
    }
}
