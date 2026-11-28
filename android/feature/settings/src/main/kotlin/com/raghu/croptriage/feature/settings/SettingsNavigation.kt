package com.raghu.croptriage.feature.settings

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingsKey : NavKey

@Serializable
data object BenchmarksKey : NavKey

fun EntryProviderScope<NavKey>.settingsEntries(onOpenBenchmarks: () -> Unit, onBack: () -> Unit) {
    entry<SettingsKey> { SettingsScreen(onOpenBenchmarks = onOpenBenchmarks) }
    entry<BenchmarksKey> { BenchmarksScreen(onBack = onBack) }
}
