package com.raghu.croptriage.core.data

import com.raghu.croptriage.core.data.kb.KbFile
import com.raghu.croptriage.core.model.AnswerGuard
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled kb.json (written by kb/build_kb.py) must parse into the app's model and be internally consistent. */
class KbAssetTest {
    private val kb = Json { ignoreUnknownKeys = true }.decodeFromString(KbFile.serializer(), File("src/main/assets/kb.json").readText())

    @Test fun everyCardExistsInEveryLanguage() {
        val byLang = kb.cards.groupBy { it.lang }.mapValues { (_, v) -> v.map { it.classId }.toSet() }
        assertEquals(setOf("en", "kn", "hi"), byLang.keys)
        assertEquals(byLang.getValue("en"), byLang.getValue("kn"))
        assertEquals(byLang.getValue("en"), byLang.getValue("hi"))
    }

    @Test fun chemicalDosesAreIdenticalAcrossLanguages() {
        kb.cards.groupBy { it.classId }.forEach { (id, cards) ->
            val doses = cards.map { c -> c.chemical.map { it.product to it.dose } }.toSet()
            assertEquals("doses differ between languages for $id", 1, doses.size)
        }
    }

    @Test fun everyChemicalHasASourceAndDose() {
        kb.cards.flatMap { c -> c.chemical.map { c to it } }.forEach { (c, chem) ->
            assertTrue("${c.classId}: blank dose", chem.dose.isNotBlank())
            assertTrue("${c.classId}: no source", c.sourceUrl.startsWith("https://"))
        }
    }

    @Test fun aCardNeverTripsItsOwnGuard() {
        kb.cards.forEach { assertTrue(it.classId, AnswerGuard.isSafe(it.fullText, it)) }
    }
}
