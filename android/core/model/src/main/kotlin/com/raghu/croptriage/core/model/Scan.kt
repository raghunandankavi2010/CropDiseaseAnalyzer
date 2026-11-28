package com.raghu.croptriage.core.model

/** Where a scan is in its life. */
enum class ScanStatus {
    /** Confident on the phone; the card was shown. Never uploaded. */
    ANSWERED,
    /** Uncertain; waiting for a network connection to reach the expert queue. */
    QUEUED,
    /** On the server, waiting for an expert. */
    UPLOADED,
    /** An expert has replied. */
    REVIEWED,
}

data class Scan(
    /** UUID, generated on the phone; also the idempotency key for uploads. */
    val id: String,
    val createdAtMillis: Long,
    val imagePath: String,
    val crop: String,
    val top: List<Prediction>,
    val modelVersion: String,
    val status: ScanStatus,
    val expertLabel: String? = null,
    val expertNote: String? = null,
) {
    val best: Prediction? get() = top.firstOrNull()
}
