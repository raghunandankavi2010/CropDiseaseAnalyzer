package com.raghu.croptriage.feature.history

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HistoryKey : NavKey

fun EntryProviderScope<NavKey>.historyEntry(onOpenScan: (String) -> Unit) {
    entry<HistoryKey> { HistoryScreen(onOpenScan = onOpenScan) }
}
