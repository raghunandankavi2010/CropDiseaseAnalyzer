package com.raghu.croptriage.core.ml

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed class SlmException(message: String) : Exception(message) {
    class NotDownloaded : SlmException("The assistant model isn't downloaded")
    class LowMemory : SlmException("Not enough free memory right now. Close other apps and try again.")
    class TooHot : SlmException("The phone is too hot. Let it cool down, then try again.")
    class Failed(cause: Throwable) : SlmException("The assistant couldn't start: ${cause.javaClass.simpleName}")
}

data class GenerationStats(
    val loadMs: Long?,
    val timeToFirstTokenMs: Long,
    val decodeTokensPerSecond: Double?,
    val backend: String,
)

sealed interface SlmEvent {
    /** The answer so far (whole text, not a delta). */
    data class Partial(val text: String) : SlmEvent
    data class Done(val text: String, val stats: GenerationStats) : SlmEvent
}

/**
 * The optional on-device language model (LiteRT-LM). It takes about 1 GB of memory, so it is loaded
 * only when the farmer asks a question, kept for [IDLE_RELEASE_MS] for follow-ups, then released. It is
 * also released when the app goes to the background ([release]).
 */
@Singleton
class SlmEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ModelStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var engine: Engine? = null
    private var backendName = ""
    private var idleJob: Job? = null

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Streams one answer. [system] holds the rules and the treatment card; [question] is the farmer's text. */
    fun generate(spec: SlmSpec, system: String, question: String): Flow<SlmEvent> = flow {
        lock.withLock {
            idleJob?.cancel()
            var loadMs: Long? = null
            val e = engine ?: run {
                val file = store.installedSlm(spec) ?: throw SlmException.NotDownloaded()
                checkConditions(file)
                val t0 = SystemClock.elapsedRealtime()
                open(file).also { engine = it; _loaded.value = true; loadMs = SystemClock.elapsedRealtime() - t0 }
            }
            val config = ConversationConfig(
                systemInstruction = Contents.of(system),
                samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 0), // greedy: same question, same answer
                thinkingConfig = ThinkingConfig(false), // Qwen3 would otherwise spend the budget "thinking"
            )
            e.createConversation(config).use { conversation ->
                val t0 = SystemClock.elapsedRealtime()
                var firstTokenMs = -1L
                val text = StringBuilder()
                conversation.sendMessageAsync(question).collect { message ->
                    val chunk = message.text()
                    if (chunk.isNotEmpty()) {
                        if (firstTokenMs < 0) firstTokenMs = SystemClock.elapsedRealtime() - t0
                        text.append(chunk)
                        emit(SlmEvent.Partial(clean(text.toString())))
                    }
                }
                @OptIn(com.google.ai.edge.litertlm.ExperimentalApi::class)
                val decodeTps = runCatching { conversation.getBenchmarkInfo().lastDecodeTokensPerSecond }.getOrNull()
                emit(SlmEvent.Done(clean(text.toString()), GenerationStats(loadMs, firstTokenMs.coerceAtLeast(0), decodeTps, backendName)))
            }
            scheduleIdleRelease()
        }
    }.flowOn(Dispatchers.Default)

    /** Frees the model's memory now. Safe to call at any time. */
    fun release() {
        scope.launch { lock.withLock { closeEngine() } }
    }

    private fun scheduleIdleRelease() {
        idleJob = scope.launch {
            delay(IDLE_RELEASE_MS)
            lock.withLock { closeEngine() }
        }
    }

    private fun closeEngine() {
        engine?.let { runCatching { it.close() } }
        engine = null
        _loaded.value = false
    }

    private fun checkConditions(model: File) {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        if (info.availMem < model.length() + HEADROOM_BYTES) throw SlmException.LowMemory()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(PowerManager::class.java)
            if (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) throw SlmException.TooHot()
        }
    }

    /** GPU when the phone has a usable one, else CPU. A failed backend is closed before the next is tried. */
    private fun open(model: File): Engine {
        val cache = File(context.cacheDir, "litertlm").apply { mkdirs() }.path
        var last: Throwable? = null
        for ((name, backend) in listOf("GPU" to { Backend.GPU() }, "CPU" to { Backend.CPU() })) {
            val e = runCatching { Engine(EngineConfig(modelPath = model.absolutePath, backend = backend(), maxNumTokens = MAX_TOKENS, cacheDir = cache)) }
                .getOrElse { last = it; continue }
            try {
                e.initialize()
                backendName = name
                return e
            } catch (t: Throwable) {
                Log.i(TAG, "$name backend unavailable: ${t.javaClass.simpleName}")
                runCatching { e.close() }
                last = t
            }
        }
        throw SlmException.Failed(last ?: IllegalStateException("no backend"))
    }

    private fun Message.text() = contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    companion object {
        private const val TAG = "SlmEngine"
        const val MAX_TOKENS = 2048
        const val IDLE_RELEASE_MS = 120_000L
        private const val HEADROOM_BYTES = 300L * 1024 * 1024

        /** Removes any reasoning block a model emits despite thinking being off. */
        fun clean(text: String): String = text.replace(Regex("(?s)<think>.*?(</think>|$)"), "").trim()
    }
}
