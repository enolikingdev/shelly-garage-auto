package io.github.enolikingdev.shellygarage.arrival

import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerParserTest {
    private fun check(expected: Answer, vararg said: String) =
        assertEquals(expected, AnswerParser.parse(said.toList()))

    @Test fun yes() {
        check(Answer.YES, "igen")
        check(Answer.YES, "Igen, nyisd ki!")
        check(Answer.YES, "igen", "idén")
    }

    @Test fun no() {
        check(Answer.NO, "nem")
        check(Answer.NO, "ne nyisd ki")
        check(Answer.NO, "Mégse")
    }

    @Test fun anyNoWins() = check(Answer.NO, "igen", "nem")

    @Test fun unclearNeverOpens() {
        check(Answer.UNKNOWN)
        check(Answer.UNKNOWN, "")
        check(Answer.UNKNOWN, "idegen")
        check(Answer.UNKNOWN, "idén", "igen")
    }

    @Test fun ownQuestionIsNotAnAnswer() = check(Answer.UNKNOWN, "nyissam a garázst")
}
