package imanolpc.kardia.core.study

import imanolpc.kardia.core.database.ReviewRating
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * Evaluador determinista y local (0 RAM extra) para auto-validar respuestas
 * en tarjetas Test (MCQ), Verdadero/Falso y modo de respuesta escrita.
 */
object AnswerEvaluator {

    data class EvaluationResult(
        val isCorrect: Boolean,
        val similarity: Float,
        val suggestedRating: ReviewRating,
        val feedback: String
    )

    private val stopWords = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas",
        "de", "del", "en", "a", "al", "the", "an", "of", "in", "to"
    )

    fun evaluateMcq(selectedOption: String, correctAnswer: String): EvaluationResult {
        val normSelected = normalizeText(selectedOption)
        val normCorrect = normalizeText(correctAnswer)
        val isMatch = normSelected.isNotEmpty() && normSelected == normCorrect
        return if (isMatch) {
            EvaluationResult(
                isCorrect = true,
                similarity = 1f,
                suggestedRating = ReviewRating.GOOD,
                feedback = "¡Correcto!"
            )
        } else {
            EvaluationResult(
                isCorrect = false,
                similarity = 0f,
                suggestedRating = ReviewRating.AGAIN,
                feedback = "Incorrecto. La correcta era: $correctAnswer"
            )
        }
    }

    fun evaluateTrueFalse(selectedTrue: Boolean, backText: String): EvaluationResult {
        val expectedTrue = parseExpectedTrueFalse(backText)
        val isMatch = expectedTrue != null && selectedTrue == expectedTrue
        return if (isMatch) {
            EvaluationResult(
                isCorrect = true,
                similarity = 1f,
                suggestedRating = ReviewRating.GOOD,
                feedback = "¡Correcto!"
            )
        } else {
            val correctLabel = when (expectedTrue) {
                true -> "Verdadero"
                false -> "Falso"
                null -> backText
            }
            EvaluationResult(
                isCorrect = false,
                similarity = 0f,
                suggestedRating = ReviewRating.AGAIN,
                feedback = "Incorrecto. Era: $correctLabel"
            )
        }
    }

    fun parseExpectedTrueFalse(backText: String): Boolean? {
        val norm = normalizeText(backText)
        return when {
            norm.startsWith("verdadero") || norm.startsWith("true") || norm == "v" -> true
            norm.startsWith("falso") || norm.startsWith("false") || norm == "f" -> false
            else -> null
        }
    }

    fun evaluateTypedAnswer(userInput: String, expectedAnswer: String): EvaluationResult {
        val normUser = normalizeText(userInput)
        val normExpected = normalizeText(expectedAnswer)

        if (normUser.isEmpty()) {
            return EvaluationResult(
                isCorrect = false,
                similarity = 0f,
                suggestedRating = ReviewRating.AGAIN,
                feedback = "No escribiste ninguna respuesta."
            )
        }

        if (normUser == normExpected) {
            return EvaluationResult(
                isCorrect = true,
                similarity = 1f,
                suggestedRating = ReviewRating.GOOD,
                feedback = "¡Respuesta exacta!"
            )
        }

        val userTokens = extractSignificantTokens(normUser)
        val expectedTokens = extractSignificantTokens(normExpected)

        val userCompact = if (userTokens.isNotEmpty()) userTokens.joinToString(" ") else normUser
        val expectedCompact = if (expectedTokens.isNotEmpty()) expectedTokens.joinToString(" ") else normExpected

        val levSim = levenshteinSimilarity(userCompact, expectedCompact)
        val tokenSim = tokenOverlapScore(userTokens, expectedTokens)
        val similarity = max(levSim, tokenSim).coerceIn(0f, 1f)

        val pct = (similarity * 100).toInt()
        return when {
            similarity >= 0.85f -> EvaluationResult(
                isCorrect = true,
                similarity = similarity,
                suggestedRating = ReviewRating.GOOD,
                feedback = "¡Correcto! ($pct% coincidencia)"
            )
            similarity >= 0.60f -> EvaluationResult(
                isCorrect = false,
                similarity = similarity,
                suggestedRating = ReviewRating.HARD,
                feedback = "Casi correcta ($pct% coincidencia). Revisa los detalles."
            )
            else -> EvaluationResult(
                isCorrect = false,
                similarity = similarity,
                suggestedRating = ReviewRating.AGAIN,
                feedback = "No coincide ($pct% coincidencia)."
            )
        }
    }

    internal fun normalizeText(text: String): String {
        val withoutAccents = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return withoutAccents
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractSignificantTokens(normalized: String): List<String> {
        return normalized.split(" ")
            .filter { it.isNotBlank() && it !in stopWords }
    }

    internal fun levenshteinSimilarity(a: String, b: String): Float {
        if (a == b) return 1f
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1f
        val dist = levenshteinDistance(a, b)
        return 1f - (dist.toFloat() / maxLen.toFloat())
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m

        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    internal fun tokenOverlapScore(userTokens: List<String>, expectedTokens: List<String>): Float {
        if (expectedTokens.isEmpty() || userTokens.isEmpty()) return 0f
        val userSet = userTokens.toSet()
        val expectedSet = expectedTokens.toSet()
        val intersection = userSet.count { u ->
            expectedSet.any { e -> u == e || (min(u.length, e.length) >= 4 && levenshteinSimilarity(u, e) >= 0.8f) }
        }
        val recall = intersection.toFloat() / expectedSet.size.toFloat()
        val precision = intersection.toFloat() / userSet.size.toFloat()
        return if (recall + precision == 0f) 0f else (2f * recall * precision) / (recall + precision)
    }
}
