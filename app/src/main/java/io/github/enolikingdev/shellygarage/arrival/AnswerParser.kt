package io.github.enolikingdev.shellygarage.arrival

import java.util.Locale

enum class Answer { YES, NO, UNKNOWN }

/** Decides what a spoken Hungarian reply means. Anything unclear is UNKNOWN and never opens. */
object AnswerParser {

    private val yes = setOf("igen", "nyisd", "nyithatod", "mehet")
    private val no = setOf("nem", "ne", "mégse", "mégsem", "hagyd", "várj", "stop")
    private val separators = Regex("[^\\p{L}]+")

    /**
     * @param hypotheses recognizer results, best first. A "no" word in any of them wins;
     * "yes" only counts in the best one.
     */
    fun parse(hypotheses: List<String>): Answer {
        val words = hypotheses.map { it.lowercase(Locale.ROOT).split(separators).toSet() }
        return when {
            words.any { set -> set.any { it in no } } -> Answer.NO
            words.firstOrNull()?.any { it in yes } == true -> Answer.YES
            else -> Answer.UNKNOWN
        }
    }
}
