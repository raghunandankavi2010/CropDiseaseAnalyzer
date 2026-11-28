package com.raghu.croptriage.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.data.settings.UserSettings
import com.raghu.croptriage.core.model.AppLanguage
import com.raghu.croptriage.feature.ask.AskKey
import com.raghu.croptriage.feature.ask.CardKey
import com.raghu.croptriage.feature.ask.LibraryKey
import com.raghu.croptriage.feature.ask.askEntries
import com.raghu.croptriage.feature.history.HistoryKey
import com.raghu.croptriage.feature.history.historyEntry
import com.raghu.croptriage.feature.scan.navigation.ResultKey
import com.raghu.croptriage.feature.scan.navigation.ScanKey
import com.raghu.croptriage.feature.scan.navigation.scanEntries
import com.raghu.croptriage.feature.settings.BenchmarksKey
import com.raghu.croptriage.feature.settings.DebugOverlay
import com.raghu.croptriage.feature.settings.SettingsKey
import com.raghu.croptriage.feature.settings.settingsEntries
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private enum class TopLevel(val key: NavKey, val label: String, val icon: ImageVector) {
    SCAN(ScanKey, "Scan", Icons.Default.PhotoCamera),
    HISTORY(HistoryKey, "My scans", Icons.Default.History),
    LIBRARY(LibraryKey, "Library", Icons.AutoMirrored.Filled.MenuBook),
    SETTINGS(SettingsKey, "Settings", Icons.Default.Settings),
}

@HiltViewModel
class ShellViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    /** Null until DataStore has loaded, so the first-run dialog doesn't flash for returning users. */
    val user: StateFlow<UserSettings?> = settings.settings.map<UserSettings, UserSettings?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun finishOnboarding(language: AppLanguage) = viewModelScope.launch {
        settings.setLanguage(language)
        settings.setOnboarded()
    }
}

/**
 * App shell: bottom bar on phones, navigation rail on tablets (NavigationSuiteScaffold decides). The
 * back stack and each screen's state and ViewModel survive rotation and process death.
 */
@Composable
fun CropTriageShell(openScan: String?, onScanOpened: () -> Unit, viewModel: ShellViewModel = hiltViewModel()) {
    val backStack = rememberNavBackStack(ScanKey)
    val current = TopLevel.entries.lastOrNull { it.key in backStack } ?: TopLevel.SCAN
    val user by viewModel.user.collectAsStateWithLifecycle()
    fun back() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    LaunchedEffect(openScan) {
        openScan?.let { backStack.clear(); backStack.add(HistoryKey); backStack.add(ResultKey(it)); onScanOpened() }
    }

    Box {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                TopLevel.entries.forEach { dest ->
                    item(
                        selected = dest == current,
                        onClick = { if (dest != current || backStack.size > 1) { backStack.clear(); backStack.add(dest.key) } },
                        icon = { Icon(dest.icon, contentDescription = null) },
                        label = { Text(dest.label) },
                    )
                }
            },
        ) {
            NavDisplay(
                backStack = backStack,
                onBack = { back() },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                entryProvider = entryProvider {
                    scanEntries(onResult = { backStack.add(ResultKey(it)) }, onBack = { back() }, onAsk = { backStack.add(AskKey(it)) })
                    historyEntry(onOpenScan = { backStack.add(ResultKey(it)) })
                    askEntries(onOpenCard = { backStack.add(CardKey(it)) }, onAsk = { backStack.add(AskKey(it)) }, onBack = { back() })
                    settingsEntries(onOpenBenchmarks = { backStack.add(BenchmarksKey) }, onBack = { back() })
                },
            )
        }
        DebugOverlay(Modifier.align(Alignment.TopEnd))
    }

    user?.takeIf { !it.onboarded }?.let { LanguageDialog(initial = it.language, onDone = viewModel::finishOnboarding) }
}

/** First run: pick the language for treatment cards. */
@Composable
private fun LanguageDialog(initial: AppLanguage, onDone: (AppLanguage) -> Unit) {
    var choice by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Choose your language") },
        text = {
            Column {
                Text("Photos are checked on your phone, without internet. Unsure cases are sent to an expert when you're online.", style = MaterialTheme.typography.bodyMedium)
                AppLanguage.entries.forEach { l ->
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().selectable(choice == l, role = Role.RadioButton) { choice = l }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == l, onClick = null)
                        Text(l.nativeName, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(choice) }) { Text("Start") } },
    )
}
