package com.raghu.croptriage.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerGuardTest {
    private val card = TreatmentCard(
        classId = "tomato_early_blight", crop = "tomato", lang = "en", title = "Early blight",
        summary = "Fungal disease.", symptoms = listOf("Brown rings"), cultural = listOf("Rotate crops for 2 years"),
        organic = emptyList(), chemical = listOf(ChemicalOption("Mancozeb 75 WP", "2.5 g per litre", "every 10 days")),
        safety = emptyList(), sourceTitle = "src", sourceUrl = "", checkedOn = "2026-11-28", reviewed = false,
    )

    @Test fun numbersFromTheCardAreAllowed() {
        assertTrue(AnswerGuard.isSafe("Spray Mancozeb at 2.5 g per litre every 10 days.", card))
    }

    @Test fun commaDecimalMatchesDotDecimal() {
        assertTrue(AnswerGuard.isSafe("2,5 g per litre", card))
    }

    @Test fun inventedDoseIsCaught() {
        assertEquals(setOf("3"), AnswerGuard.inventedNumbers("Use 3 ml per litre", card))
    }

    @Test fun trailingZeroOnIntegerIsNotStripped() {
        // "100" must not be read as "1", which would wrongly match nothing or the wrong number.
        assertFalse(AnswerGuard.isSafe("Spray 100 g", card))
    }

    @Test fun answerWithoutNumbersIsSafe() {
        assertTrue(AnswerGuard.isSafe("Remove the lower leaves first.", card))
    }
}
