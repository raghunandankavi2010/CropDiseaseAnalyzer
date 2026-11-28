package com.raghu.croptriage.core.data.kb

import android.content.Context
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.database.CardDao
import com.raghu.croptriage.core.database.CardEntity
import com.raghu.croptriage.core.model.AppLanguage
import com.raghu.croptriage.core.model.TreatmentCard
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The file format written by kb/build_kb.py: every card in every language, plus a version. */
@Serializable
data class KbFile(val version: String, val cards: List<TreatmentCard>)

/**
 * Vetted treatment cards. Shipped in the APK as assets/kb.json and replaceable by a newer, checksummed
 * kb.json from the backend. Imported into Room (with a full-text index) whenever the version changes.
 */
@Singleton
class KnowledgeBase @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: CardDao,
    private val settings: SettingsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val downloaded get() = File(context.filesDir, "kb/kb.json")

    /** Imports the newest available KB if Room holds an older one. Cheap when nothing changed. */
    suspend fun ensureLoaded() = lock.withLock {
        val file = listOfNotNull(readDownloaded(), readBundled()).maxByOrNull { it.version } ?: return@withLock
        if (settings.kbVersion() == file.version) return@withLock
        dao.replaceAll(file.cards.map { it.toEntity() })
        settings.setKbVersion(file.version)
    }

    /** Installs a downloaded kb.json (already checksum-verified) and imports it. */
    suspend fun install(text: String) {
        val parsed = json.decodeFromString(KbFile.serializer(), text) // reject a broken file before replacing anything
        require(parsed.cards.isNotEmpty()) { "empty knowledge base" }
        downloaded.parentFile?.mkdirs()
        val tmp = File(downloaded.path + ".tmp").apply { writeText(text) }
        check(tmp.renameTo(downloaded))
        ensureLoaded()
    }

    suspend fun version(): String? = settings.kbVersion()

    /** The card for [classId] in [language], falling back to English when not translated yet. */
    suspend fun card(classId: String, language: AppLanguage): TreatmentCard? {
        ensureLoaded()
        return dao.get(classId, language.tag)?.toCard()
    }

    suspend fun all(language: AppLanguage): List<TreatmentCard> {
        ensureLoaded()
        return dao.all(language.tag).map { it.toCard() }.ifEmpty { dao.all("en").map { it.toCard() } }
    }

    /** Symptom search over the cards in [language]; each word is matched as a prefix ("yellow spots" finds "yellowing spot"). */
    suspend fun search(query: String, language: AppLanguage, limit: Int = 3): List<TreatmentCard> {
        ensureLoaded()
        val fts = ftsQuery(query) ?: return emptyList()
        return dao.search(fts, query.trim(), language.tag, limit).map { it.toCard() }
    }

    private fun readBundled(): KbFile? = runCatching {
        context.assets.open("kb.json").bufferedReader().use { json.decodeFromString(KbFile.serializer(), it.readText()) }
    }.getOrNull()

    private fun readDownloaded(): KbFile? = downloaded.takeIf { it.isFile }?.let {
        runCatching { json.decodeFromString(KbFile.serializer(), it.readText()) }.getOrNull()
    }

    private fun TreatmentCard.toEntity() = CardEntity(
        classId = classId, lang = lang, crop = crop, title = title,
        searchText = (symptoms + summary + organic + cultural).joinToString(" "),
        bodyJson = json.encodeToString(TreatmentCard.serializer(), this),
    )

    private fun CardEntity.toCard() = json.decodeFromString(TreatmentCard.serializer(), bodyJson)

    companion object {
        /**
         * Turns free text into a safe FTS4 query: words OR-ed, each as a prefix. Strips FTS syntax
         * characters so a farmer's typing can never break the query. Null when nothing is left.
         */
        fun ftsQuery(text: String): String? {
            val words = text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length >= 2 }.distinct()
            return words.takeIf { it.isNotEmpty() }?.joinToString(" OR ") { "$it*" }
        }
    }
}
