package com.raghu.croptriage.core.data.sync

import com.raghu.croptriage.core.model.Prediction
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Wire format shared with backend/app/schemas.py. Field names are snake_case on the wire.

@Serializable
data class RegisterResponse(@SerialName("device_id") val deviceId: String, @SerialName("api_key") val apiKey: String)

@Serializable
data class CaseMeta(
    @SerialName("client_case_id") val clientCaseId: String,
    val crop: String,
    val top: List<Prediction>,
    @SerialName("model_version") val modelVersion: String,
    @SerialName("app_version") val appVersion: String,
    val lang: String,
    @SerialName("captured_at") val capturedAt: String,
)

@Serializable
data class CaseCreated(val id: String, @SerialName("client_case_id") val clientCaseId: String, val status: String)

@Serializable
data class Verdict(
    @SerialName("client_case_id") val clientCaseId: String,
    val status: String,
    @SerialName("expert_label") val expertLabel: String? = null,
    @SerialName("expert_note") val expertNote: String? = null,
)

@Serializable
data class VerdictPage(val cases: List<Verdict>, @SerialName("server_time") val serverTime: String)

@Serializable
data class Artifact(
    val kind: String,
    val version: String,
    val url: String,
    val sha256: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("min_app_version") val minAppVersion: Int = 0,
    /** Kind-specific extras: the vision model's meta.json, or the language model's name and RAM need. */
    val meta: JsonObject? = null,
)

@Serializable
data class Manifest(val artifacts: List<Artifact>)
