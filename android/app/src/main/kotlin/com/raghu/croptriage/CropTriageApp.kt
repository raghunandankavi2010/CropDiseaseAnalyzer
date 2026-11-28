package com.raghu.croptriage

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.sync.Notifications
import com.raghu.croptriage.core.data.sync.SyncScheduler
import com.raghu.croptriage.core.ml.SlmEngine
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class CropTriageApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var sync: SyncScheduler
    @Inject lateinit var kb: KnowledgeBase
    @Inject lateinit var slm: SlmEngine

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scope.launch {
            kb.ensureLoaded() // import the bundled treatment cards on first run
            sync.schedulePeriodic()
        }
        // The language model holds ~1 GB; free it as soon as the app leaves the screen.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) = slm.release()
        })
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) slm.release()
    }
}
