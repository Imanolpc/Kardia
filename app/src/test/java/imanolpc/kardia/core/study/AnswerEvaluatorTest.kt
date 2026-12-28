package imanolpc.kardia.core.study

import imanolpc.kardia.core.database.ReviewRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerEvaluatorTest {

    @Test
    fun evaluateMcq_handlesCorrectAndIncorrect() {
        val ok = AnswerEvaluator.evaluateMcq("Un mes", "un mes")
        assertTrue(ok.isCorrect)
        assertEquals(ReviewRating.GOOD, ok.suggestedRating)

        val bad = AnswerEvaluator.evaluateMcq("10 días", "Un mes")
        assertFalse(bad.isCorrect)
        assertEquals(ReviewRating.AGAIN, bad.suggestedRating)
    }

    @Test
    fun evaluateTrueFalse_parsesJustificationPrefix() {
        val back = "Falso: El plazo real es de tres meses."
        val ok = AnswerEvaluator.evaluateTrueFalse(false, back)
        assertTrue(ok.isCorrect)
        assertEquals(ReviewRating.GOOD, ok.suggestedRating)

        val bad = AnswerEvaluator.evaluateTrueFalse(true, back)
        assertFalse(bad.isCorrect)
        assertEquals(ReviewRating.AGAIN, bad.suggestedRating)
    }

    @Test
    fun evaluateTypedAnswer_ignoresAccentsCasePunctuationAndArticles() {
        val exact = AnswerEvaluator.evaluateTypedAnswer("¡Los cloroplastos!", "cloroplastos")
        assertTrue(exact.isCorrect)
        assertEquals(ReviewRating.GOOD, exact.suggestedRating)

        val noAccent = AnswerEvaluator.evaluateTypedAnswer("fosforilacion oxidativa", "La fosforilación oxidativa")
        assertTrue(noAccent.isCorrect)
        assertEquals(ReviewRating.GOOD, noAccent.suggestedRating)
    }

    @Test
    fun evaluateTypedAnswer_scoresPartialAsHardAndWrongAsAgain() {
        val partial = AnswerEvaluator.evaluateTypedAnswer("silencio administrativo", "silencio administrativo positivo")
        assertFalse(partial.isCorrect)
        assertEquals(ReviewRating.HARD, partial.suggestedRating)

        val wrong = AnswerEvaluator.evaluateTypedAnswer("recurso de reposición", "audiencia previa")
        assertFalse(wrong.isCorrect)
        assertEquals(ReviewRating.AGAIN, wrong.suggestedRating)

        val empty = AnswerEvaluator.evaluateTypedAnswer("   ", "ATP")
        assertFalse(empty.isCorrect)
        assertEquals(ReviewRating.AGAIN, empty.suggestedRating)
    }
}
