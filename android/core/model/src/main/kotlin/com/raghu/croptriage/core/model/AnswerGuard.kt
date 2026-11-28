package com.raghu.croptriage.core.model

/**
 * The last safety net on language-model answers: an answer may only state numbers (doses, intervals,
 * days) that appear in the card it was grounded on. A 1B-parameter model can invent "3 ml per litre";
 * if it does, the answer is replaced with a pointer back to the card.
 */
object AnswerGuard {
    private val number = Regex("""\d+(?:[.,]\d+)?""")

    /** Numbers in [answer] that do not appear anywhere in [card]. Empty means the answer is allowed. */
    fun inventedNumbers(answer: String, card: TreatmentCard): Set<String> {
        val allowed = number.findAll(card.fullText).map { normalize(it.value) }.toSet()
        return number.findAll(answer).map { normalize(it.value) }.filterNot { it in allowed }.toSet()
    }

    fun isSafe(answer: String, card: TreatmentCard) = inventedNumbers(answer, card).isEmpty()

    // "2,5", "2.5" and "2.50" are the same dose; trailing zeros only matter after a decimal point.
    private fun normalize(n: String): String {
        val dot = n.replace(',', '.')
        return if ('.' in dot) dot.trimEnd('0').trimEnd('.') else dot
    }
}
