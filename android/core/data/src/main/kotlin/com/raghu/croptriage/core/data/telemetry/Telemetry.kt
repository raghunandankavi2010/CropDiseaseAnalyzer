package com.raghu.croptriage.core.data.telemetry

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import com.raghu.croptriage.core.database.TelemetryDao
import com.raghu.croptriage.core.database.TelemetryEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Event names used in the benchmark tables (docs/benchmarks.md). */
object Metric {
    const val VISION_LOAD = "vision_load"
    const val VISION_PREPROCESS = "vision_preprocess"
    const val VISION_INFERENCE = "vision_inference"
    const val SLM_LOAD = "slm_load"
    const val SLM_FIRST_TOKEN = "slm_first_token"
    const val SLM_DECODE_SPEED = "slm_decode_speed"
    const val PSS = "pss"
    const val BATTERY_CHARGE = "battery_charge"
    const val GUARD_BLOCKED = "guard_blocked"
}

/**
 * Local-only telemetry: every measurement is a row in Room, shown in the debug overlay and exported as
 * CSV for the README. Nothing leaves the phone.
 */
@Singleton
class Telemetry @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: TelemetryDao,
) {
    suspend fun log(event: String, value: Double, unit: String, detail: String = "") =
        dao.insert(TelemetryEntity(ts = System.currentTimeMillis(), event = event, value = value, unit = unit, detail = detail))

    /** Memory and battery right now, logged after each scan or answer so drain over N scans can be computed. */
    suspend fun logDeviceState(detail: String) {
        log(Metric.PSS, Debug.getPss() / 1024.0, "MB", detail)
        val bm = context.getSystemService(BatteryManager::class.java)
        val microAh = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        if (microAh > 0) log(Metric.BATTERY_CHARGE, microAh / 1000.0, "mAh", detail)
    }

    fun recent(limit: Int = 200): Flow<List<TelemetryEntity>> = dao.observeRecent(limit)

    suspend fun clear() = dao.clear()

    /** Writes all rows to a CSV in the app cache, with the device described in the first line. */
    suspend fun exportCsv(): File {
        val file = File(context.cacheDir, "telemetry.csv")
        file.bufferedWriter().use { w ->
            w.appendLine("# ${Build.MANUFACTURER} ${Build.MODEL}, SoC ${if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "?"}, Android ${Build.VERSION.RELEASE}")
            w.appendLine("ts,event,value,unit,detail")
            dao.all().forEach { w.appendLine("${it.ts},${it.event},${it.value},${it.unit},\"${it.detail.replace("\"", "'")}\"") }
        }
        return file
    }
}

/** Median and 90th percentile of [values], the two numbers every latency table reports. */
fun percentiles(values: List<Double>): Pair<Double, Double>? {
    if (values.isEmpty()) return null
    val s = values.sorted()
    fun at(q: Double) = s[((s.size - 1) * q).toInt()]
    return at(0.5) to at(0.9)
}
