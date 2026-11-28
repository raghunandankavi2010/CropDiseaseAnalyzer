package com.raghu.croptriage.core.database

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/** One photo the farmer took. `top_json` holds the top-3 predictions as JSON (small, always read whole). */
@Entity(tableName = "scan", indices = [Index("status"), Index("created_at")])
data class ScanEntity(
    @PrimaryKey val id: String,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long,
    @androidx.room.ColumnInfo(name = "image_path") val imagePath: String,
    val crop: String,
    @androidx.room.ColumnInfo(name = "top_json") val topJson: String,
    @androidx.room.ColumnInfo(name = "model_version") val modelVersion: String,
    val status: String,
    @androidx.room.ColumnInfo(name = "expert_label") val expertLabel: String? = null,
    @androidx.room.ColumnInfo(name = "expert_note") val expertNote: String? = null,
)

/** A vetted treatment card in one language. `body_json` is the full card; the columns are for lookup and search. */
@Entity(tableName = "card", primaryKeys = ["class_id", "lang"])
data class CardEntity(
    @androidx.room.ColumnInfo(name = "class_id") val classId: String,
    val lang: String,
    val crop: String,
    val title: String,
    @androidx.room.ColumnInfo(name = "search_text") val searchText: String,
    @androidx.room.ColumnInfo(name = "body_json") val bodyJson: String,
)

/** Full-text index over [CardEntity] for typed or spoken symptom search (FTS4 ships with every Android SQLite). */
// Default "simple" tokenizer on purpose: it keeps every non-ASCII character inside a token, so Kannada and
// Hindi words with vowel signs stay whole (unicode61 may split on combining marks).
@Fts4(contentEntity = CardEntity::class)
@Entity(tableName = "card_fts")
data class CardFts(
    val title: String,
    @androidx.room.ColumnInfo(name = "search_text") val searchText: String,
)

/** One measurement for the benchmark tables (latency, memory, battery). */
@Entity(tableName = "telemetry", indices = [Index("event")])
data class TelemetryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    val event: String,
    val value: Double,
    val unit: String,
    val detail: String = "",
)
