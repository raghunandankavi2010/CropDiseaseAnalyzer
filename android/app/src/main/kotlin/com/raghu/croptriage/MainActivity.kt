package com.raghu.croptriage

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.raghu.croptriage.core.data.sync.Notifications
import com.raghu.croptriage.core.designsystem.CropTriageTheme
import com.raghu.croptriage.navigation.CropTriageShell
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** A scan to open, from an "expert replied" notification. */
    private val openScan = mutableStateOf<String?>(null)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openScan.value = intent.getStringExtra(Notifications.EXTRA_SCAN_ID)
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            CropTriageTheme {
                CropTriageShell(openScan = openScan.value, onScanOpened = { openScan.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifications.EXTRA_SCAN_ID)?.let { openScan.value = it }
    }
}
