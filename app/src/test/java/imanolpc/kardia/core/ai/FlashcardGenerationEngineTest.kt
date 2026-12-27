package imanolpc.kardia.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardGenerationEngineTest {

    @Test
    fun splitIntoChunks_handlesEmptyText() {
        val result = FlashcardGenerationEngine.splitIntoChunks("   \n\n  ")
        assertTrue(result.chunks.isEmpty())
        assertFalse(result.wasTruncated)
        assertEquals(0, result.totalOriginalChunks)
    }

    @Test
    fun splitIntoChunks_splitsMultipleParagraphsAndSignalsTruncation() {
        val paragraphs = (1..10).joinToString("\n\n") { idx ->
            "Párrafo número $idx con información relevante de biología celular y metabolismo energético."
        }
        val result = FlashcardGenerationEngine.splitIntoChunks(paragraphs, maxChunks = 8, maxChunkChars = 1200)
        assertEquals(8, result.chunks.size)
        assertTrue(result.wasTruncated)
        assertEquals(10, result.totalOriginalChunks)
    }

    @Test
    fun splitIntoChunks_splitsOversizedSingleParagraphWithoutExceedingLimit() {
        val sentence = "La mitocondria produce ATP mediante fosforilación oxidativa en la membrana interna. "
        val hugeParagraph = sentence.repeat(35) // > 2800 chars, sin saltos de línea
        val result = FlashcardGenerationEngine.splitIntoChunks(hugeParagraph, maxChunks = 8, maxChunkChars = 600)

        assertTrue(result.chunks.size >= 4)
        assertTrue(result.chunks.all { it.length <= 600 })
    }

    @Test
    fun stripThinkingBlocks_removesClosedAndUnclosedThinkTags() {
        val closed = "<think>razonamiento interno largo</think>\nQ: ¿Qué sintetiza la mitocondria?\nA: ATP"
        assertEquals("Q: ¿Qué sintetiza la mitocondria?\nA: ATP", FlashcardGenerationEngine.stripThinkingBlocks(closed))

        val unclosed = "Q: ¿Capital de Francia?\nA: París\n<think>verificando..."
        assertEquals("Q: ¿Capital de Francia?\nA: París", FlashcardGenerationEngine.stripThinkingBlocks(unclosed))
    }

    @Test
    fun parseFlashcardsForChunk_parsesStandardAndSpanishFormatsAndDeduplicates() {
        val source = "La fotosíntesis ocurre en los cloroplastos de las células vegetales."
        val llmOutput = """
            1. **Q:** ¿Dónde ocurre la fotosíntesis?
            **A:** La respuesta es: en los cloroplastos.
            ---
            Q: ¿Dónde ocurre la fotosíntesis?
            A: Cloroplastos
            ---
            Pregunta: ¿Qué células realizan este proceso?
            Respuesta: Células vegetales
        """.trimIndent()

        val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = llmOutput,
            sourceParagraph = source,
            allowClozeComplement = false
        )

        assertEquals(2, cards.size)
        assertEquals("¿Dónde ocurre la fotosíntesis?", cards[0].front)
        assertEquals("en los cloroplastos", cards[0].back)
        assertEquals("¿Qué células realizan este proceso?", cards[1].front)
        assertEquals("Células vegetales", cards[1].back)
    }

    @Test
    fun parseFlashcardsForChunk_rejectsPlaceholdersAndNeverFabricatesClozeOnFailure() {
        val source = "El ADN contiene la información genética de los seres vivos."
        val placeholderOutput = """
            Q: [Pregunta directa]
            A: [Respuesta breve]
        """.trimIndent()

        assertTrue(
            FlashcardGenerationEngine.parseFlashcardsForChunk(placeholderOutput, source).isEmpty()
        )
        assertTrue(
            FlashcardGenerationEngine.parseFlashcardsForChunk("", source).isEmpty()
        )
        assertTrue(
            FlashcardGenerationEngine.parseFlashcardsForChunk("Texto libre sin formato válido", source).isEmpty()
        )
    }

    @Test
    fun parseFlashcardsForChunk_addsClozeComplementOnlyWhenLlmSucceededAndAnswerMatchesSource() {
        val source = "La mitocondria genera energía química en forma de ATP. Se encuentra en células eucariotas."
        val llmOutput = """
            Q: ¿Qué molécula energética genera la mitocondria?
            A: ATP
        """.trimIndent()

        val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(llmOutput, source, allowClozeComplement = true)
        assertEquals(2, cards.size)
        assertTrue(cards[1].front.contains("_______"))
        assertEquals("ATP", cards[1].back)
    }

    @Test
    fun cleanAnswer_preservesTechnicalAnswersUpToTenWords() {
        val technical = "Sistema nervioso central y sistema nervioso periférico"
        assertEquals(technical, FlashcardGenerationEngine.cleanAnswer("La respuesta es: $technical."))
        assertEquals("Sistema Internacional", FlashcardGenerationEngine.cleanAnswer("Sistema Internacional.---"))
    }
}
