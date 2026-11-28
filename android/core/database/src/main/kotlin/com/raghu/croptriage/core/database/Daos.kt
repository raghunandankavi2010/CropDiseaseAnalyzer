package com.raghu.croptriage.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {
    @Upsert suspend fun upsert(scan: ScanEntity)

    @Query("SELECT * FROM scan ORDER BY created_at DESC")
    fun observeAll(): Flow<List<ScanEntity>>

    @Query("SELECT * FROM scan WHERE id = :id")
    fun observe(id: String): Flow<ScanEntity?>

    @Query("SELECT * FROM scan WHERE id = :id")
    suspend fun get(id: String): ScanEntity?

    @Query("SELECT * FROM scan WHERE status = :status ORDER BY created_at")
    suspend fun withStatus(status: String): List<ScanEntity>

    @Query("UPDATE scan SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    @Query("UPDATE scan SET status = 'REVIEWED', expert_label = :label, expert_note = :note WHERE id = :id")
    suspend fun setVerdict(id: String, label: String, note: String?)

    @Query("DELETE FROM scan WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM scan WHERE status = 'QUEUED'")
    fun observeQueuedCount(): Flow<Int>
}

@Dao
interface CardDao {
    @Query("SELECT * FROM card WHERE class_id = :classId AND lang IN (:lang, 'en') ORDER BY lang = :lang DESC LIMIT 1")
    suspend fun get(classId: String, lang: String): CardEntity?

    @Query("SELECT * FROM card WHERE lang = :lang ORDER BY title")
    suspend fun all(lang: String): List<CardEntity>

    /** Full-text match; cards whose title contains the query come first (FTS4 has no built-in ranking). */
    @Query(
        """SELECT card.* FROM card JOIN card_fts ON card.rowid = card_fts.rowid
           WHERE card_fts MATCH :query AND card.lang = :lang
           ORDER BY (card.title LIKE '%' || :plain || '%') DESC LIMIT :limit"""
    )
    suspend fun search(query: String, plain: String, lang: String, limit: Int): List<CardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(cards: List<CardEntity>)

    @Query("DELETE FROM card") suspend fun clear()

    /** Swaps the whole knowledge base in one transaction, so a half-imported KB is never visible. */
    @Transaction
    suspend fun replaceAll(cards: List<CardEntity>) {
        clear()
        insertAll(cards)
    }
}

@Dao
interface TelemetryDao {
    @Insert suspend fun insert(row: TelemetryEntity)

    @Query("SELECT * FROM telemetry ORDER BY ts DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TelemetryEntity>>

    @Query("SELECT * FROM telemetry ORDER BY ts")
    suspend fun all(): List<TelemetryEntity>

    @Query("DELETE FROM telemetry") suspend fun clear()
}
