package imanolpc.kardia.core.anki

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64

class AnkiApkgCompilerTest {

    @Test
    fun generateStableGuid_isDeterministicAndMatchesSha256Base64Url10Chars() {
        val front = "¿Qué orgánulo celular produce ATP?"
        val digest = MessageDigest.getInstance("SHA-256").digest(front.toByteArray(Charsets.UTF_8))
        val expected = Base64.getUrlEncoder().withoutPadding().encodeToString(digest).take(10)

        val actual1 = AnkiApkgCompiler.generateStableGuid(front)
        val actual2 = AnkiApkgCompiler.generateStableGuid(front)

        assertEquals(10, actual1.length)
        assertEquals(expected, actual1)
        assertEquals(actual1, actual2)
    }

    @Test
    fun calculateAnkiChecksum_matchesFirst4UnsignedBytesOfSha1() {
        val text = "Mitocondria"
        val sha1 = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
        var expected = 0L
        for (i in 0..3) {
            expected = (expected shl 8) or (sha1[i].toLong() and 0xFF)
        }

        val actual = AnkiApkgCompiler.calculateAnkiChecksum(text)
        assertEquals(expected, actual)
        assertTrue(actual >= 0L)
    }

    @Test
    fun buildJsonStructures_produceValidJsonEvenWithQuotesAndNewlinesInDeckName() {
        val trickyDeckName = "Anatomía \"2026\" \\ Tema 1\nResumen"
        val nowSec = 1765580000L

        val confJson = JSONObject(AnkiApkgCompiler.buildConfJson())
        assertEquals(AnkiApkgCompiler.STATIC_MODEL_ID, confJson.getLong("curModel"))

        val modelsJson = JSONObject(AnkiApkgCompiler.buildModelsJson(creationTime = nowSec))
        val modelObj = modelsJson.getJSONObject(AnkiApkgCompiler.STATIC_MODEL_ID.toString())
        assertEquals(AnkiApkgCompiler.STATIC_MODEL_ID, modelObj.getLong("id"))
        assertEquals(3, modelObj.getJSONArray("flds").length())

        val decksJson = JSONObject(AnkiApkgCompiler.buildDecksJson(deckName = trickyDeckName, creationTime = nowSec))
        val deckObj = decksJson.getJSONObject(AnkiApkgCompiler.STATIC_DECK_ID.toString())
        assertEquals(trickyDeckName, deckObj.getString("name"))

        val dconfJson = JSONObject(AnkiApkgCompiler.buildDconfJson(creationTime = nowSec))
        assertTrue(dconfJson.has("1"))
    }

    @Test
    fun formatFrontAndTagsForAnki_handlesMcqTfAndTopicWithoutBreakingGuidInvariants() {
        val mcq = DraftCard(
            id = "1",
            front = "¿Cuál es el plazo de alzada?",
            back = "Un mes",
            cardType = CardType.MCQ,
            options = listOf("10 días", "Un mes", "3 meses", "1 año"),
            topic = "Ley 39/2015"
        )
        val formattedMcq = AnkiApkgCompiler.formatFrontForAnki(mcq)
        assertTrue(formattedMcq.contains("A) 10 días"))
        assertTrue(formattedMcq.contains("B) Un mes"))
        assertTrue(formattedMcq.contains("<br>"))

        val mcqTags = AnkiApkgCompiler.buildTagsForAnki(mcq)
        assertTrue(mcqTags.contains("kardia_mcq"))
        assertTrue(mcqTags.contains("tema_ley_39_2015"))

        val tf = DraftCard(
            id = "2",
            front = "El recurso de alzada dura un mes.",
            back = "Verdadero: Acto expreso",
            cardType = CardType.TF
        )
        assertTrue(AnkiApkgCompiler.formatFrontForAnki(tf).startsWith("[V/F] "))
        assertTrue(AnkiApkgCompiler.buildTagsForAnki(tf).contains("kardia_tf"))

        // guid must remain stable and 10 chars based on card.front
        assertEquals(10, AnkiApkgCompiler.generateStableGuid(mcq.front).length)
    }
}
