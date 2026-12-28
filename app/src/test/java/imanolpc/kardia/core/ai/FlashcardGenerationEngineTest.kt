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

    @Test
    fun splitIntoChunks_propagatesSectionHeadingsAndSupportsMoreThanEightChunks() {
        val sections = (1..10).joinToString("\n\n") { idx ->
            "# Tema $idx: Biología\n\nPárrafo número $idx con información relevante de biología celular y metabolismo energético."
        }
        val result = FlashcardGenerationEngine.splitIntoChunks(sections)
        assertEquals(10, result.chunks.size)
        assertFalse(result.wasTruncated)
        assertTrue(result.chunks.first().startsWith("[Tema: Tema 1: Biología]"))
        assertTrue(result.chunks.last().startsWith("[Tema: Tema 10: Biología]"))
    }

    @Test
    fun buildPrompts_respectsDensityAndRegenerateExclusion() {
        val detailedSys = FlashcardGenerationEngine.buildSystemInstruction(
            FlashcardGenerationEngine.GenerationDensity.DETAILED
        )
        assertTrue(detailedSys.contains("2 a 4"))
        assertTrue(detailedSys.contains("100% autónomo"))

        val regenUser = FlashcardGenerationEngine.buildRegenerateUserPrompt(
            sourceParagraph = "La mitocondria genera ATP.",
            previousQuestion = "¿Qué genera la mitocondria?"
        )
        assertTrue(regenUser.contains("¿Qué genera la mitocondria?"))
        assertTrue(regenUser.contains("NUEVA"))
    }

    @Test
    fun deduplicateCards_removesDuplicatesAcrossChunksIgnoringPunctuationAndCase() {
        val cards = listOf(
            imanolpc.kardia.core.anki.DraftCard("1", "¿Qué es el ATP?", "Moneda energética", "src1"),
            imanolpc.kardia.core.anki.DraftCard("2", "que es el atp", "Energía celular", "src2"),
            imanolpc.kardia.core.anki.DraftCard("3", "¿Dónde ocurre la glucólisis?", "Citoplasma", "src2")
        )
        val unique = FlashcardGenerationEngine.deduplicateCards(cards)
        assertEquals(2, unique.size)
        assertEquals("1", unique[0].id)
        assertEquals("3", unique[1].id)
    }

    @Test
    fun recommendedMaxChunkChars_scalesWithModelRam() {
        val small = AIModelInfo("s", "S", "", "s.litertlm", "https://x/s.litertlm", 1, recommendedRamMb = 3072)
        val mid = AIModelInfo("m", "M", "", "m.litertlm", "https://x/m.litertlm", 1, recommendedRamMb = 4096)
        val large = AIModelInfo("l", "L", "", "l.litertlm", "https://x/l.litertlm", 1, recommendedRamMb = 6144)

        assertTrue(FlashcardGenerationEngine.recommendedMaxChunkChars(small) < FlashcardGenerationEngine.recommendedMaxChunkChars(mid))
        assertTrue(FlashcardGenerationEngine.recommendedMaxChunkChars(mid) < FlashcardGenerationEngine.recommendedMaxChunkChars(large))
    }

    @Test
    fun buildSystemInstruction_includesNoArticleOnlyRuleAndSupportsCardTypes() {
        val qaPrompt = FlashcardGenerationEngine.buildSystemInstruction(
            FlashcardGenerationEngine.GenerationDensity.CONCISE,
            imanolpc.kardia.core.anki.CardType.QA
        )
        assertTrue(qaPrompt.contains("nunca solo con un número de artículo"))
        assertTrue(qaPrompt.contains("datos pasivos"))

        val mcqPrompt = FlashcardGenerationEngine.buildSystemInstruction(
            FlashcardGenerationEngine.GenerationDensity.DETAILED,
            imanolpc.kardia.core.anki.CardType.MCQ
        )
        assertTrue(mcqPrompt.contains("CORRECTA:"))
    }

    @Test
    fun extractTopicFromChunk_andAutoMixRotation() {
        val chunk = "[Tema: Ley 39/2015]\nEl plazo ordinario de recurso de alzada es de un mes."
        assertEquals("Ley 39/2015", FlashcardGenerationEngine.extractTopicFromChunk(chunk))
        assertEquals("", FlashcardGenerationEngine.extractTopicFromChunk("Sin cabecera de tema."))

        val rotation = (0..4).map {
            FlashcardGenerationEngine.resolveChunkCardType(FlashcardGenerationEngine.GenerationCardMode.AUTO_MIX, it)
        }
        assertEquals(
            listOf(
                imanolpc.kardia.core.anki.CardType.QA,
                imanolpc.kardia.core.anki.CardType.MCQ,
                imanolpc.kardia.core.anki.CardType.TF,
                imanolpc.kardia.core.anki.CardType.CLOZE,
                imanolpc.kardia.core.anki.CardType.COMPARE
            ),
            rotation
        )
    }

    @Test
    fun parseFlashcardsForChunk_parsesMcqWithLetterAndTopic() {
        val source = "[Tema: Procedimiento]\nEl plazo para interponer recurso de alzada frente a un acto expreso es de un mes."
        val output = """
            Q: ¿Cuál es el plazo del recurso de alzada frente a un acto expreso?
            A) 10 días
            B) Un mes
            C) Tres meses
            D) Un año
            CORRECTA: B
            ---
        """.trimIndent()

        val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = output,
            sourceParagraph = source,
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.MCQ
        )

        assertEquals(1, cards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.MCQ, cards[0].cardType)
        assertEquals("Un mes", cards[0].back)
        assertEquals(4, cards[0].options.size)
        assertEquals("Procedimiento", cards[0].topic)
    }

    @Test
    fun parseFlashcardsForChunk_parsesTrueFalseClozeCompareAndBidirectional() {
        val source = "[Tema: Biología]\nLa mitocondria produce ATP."

        val tfCards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = "AFIRMACION: La mitocondria produce ATP.\nRESPUESTA: Verdadero: Es la central energética celular.\n---",
            sourceParagraph = source,
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.TF
        )
        assertEquals(1, tfCards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.TF, tfCards[0].cardType)
        assertTrue(tfCards[0].back.startsWith("Verdadero:"))

        val clozeCards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = "CLOZE: La mitocondria produce {{c1::ATP}} mediante respiración celular.\n---",
            sourceParagraph = source,
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.CLOZE
        )
        assertEquals(1, clozeCards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.CLOZE, clozeCards[0].cardType)
        assertTrue(clozeCards[0].front.contains("_______"))
        assertEquals("ATP", clozeCards[0].back)

        val compareCards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = "Q: Compara mitosis vs meiosis\nA: Mitosis: dos células hijas idénticas con misma dotación cromosómica | Meiosis: cuatro células haploides diferentes\n---",
            sourceParagraph = source,
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.COMPARE
        )
        assertEquals(1, compareCards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.COMPARE, compareCards[0].cardType)
        assertTrue(compareCards[0].back.contains("Meiosis:"))

        val bidirCards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = "TERMINO: Homeostasis\nDEFINICION: Mantenimiento del equilibrio interno del organismo\n---",
            sourceParagraph = source,
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.BIDIRECTIONAL
        )
        assertEquals(2, bidirCards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.BIDIRECTIONAL, bidirCards[0].cardType)
        assertEquals("Homeostasis", bidirCards[1].back)
    }

    @Test
    fun parseFlashcardsForChunk_fallsBackToQaIfMcqFormatMissing() {
        val source = "El plazo máximo es de 3 meses."
        val qaOutput = "Q: ¿Cuál es el plazo máximo?\nA: 3 meses"
        val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = qaOutput,
            sourceParagraph = source,
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.MCQ
        )
        assertEquals(1, cards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.QA, cards[0].cardType)
        assertEquals("3 meses", cards[0].back)
    }

    @Test
    fun isSectionHeading_rejectsWrappedProseAndLowercaseArticleFragments() {
        assertFalse(
            FlashcardGenerationEngine.isSectionHeading(
                "articulo 53.2, los derechos de los articulos 14 a 29 y la objecion de conciencia del"
            )
        )
        assertFalse(FlashcardGenerationEngine.isSectionHeading("Artículo 53.2, los derechos fundamentales"))
        assertFalse(FlashcardGenerationEngine.isSectionHeading("Tema 1: introducción a"))
        assertFalse(FlashcardGenerationEngine.isSectionHeading("Sección 2,"))
        assertFalse(FlashcardGenerationEngine.isSectionHeading("articulo 14"))

        assertTrue(FlashcardGenerationEngine.isSectionHeading("TEMA 1: CONSTITUCION ESPANOLA"))
        assertTrue(FlashcardGenerationEngine.isSectionHeading("# Tema 2"))
        assertTrue(FlashcardGenerationEngine.isSectionHeading("Artículo 14: Igualdad"))
    }

    @Test
    fun parseTfCards_rejectsQuestionStatementsAndAcceptsDeclaratives() {
        val output = """
            AFIRMACION: ¿Cuál es el plazo máximo de notificación?
            RESPUESTA: Falso: Es de tres meses.
            ---
            AFIRMACION: El plazo máximo por defecto en la Ley 39/2015 es de tres meses.
            RESPUESTA: Verdadero: Así lo establece el artículo 21.
            ---
        """.trimIndent()

        val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = output,
            sourceParagraph = "Ley 39/2015",
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.TF
        )

        assertEquals(1, cards.size)
        assertEquals(imanolpc.kardia.core.anki.CardType.TF, cards[0].cardType)
        assertFalse(cards[0].front.contains("?"))
        assertTrue(cards[0].back.startsWith("Verdadero:"))
    }

    @Test
    fun parseClozeCards_supportsBracesBracketsAndSingleBoldFallback() {
        val output = """
            CLOZE: El plazo es de {{C1::un mes}} para acto expreso.
            ---
            CLOZE: La detención preventiva dura máximo [[72 horas]].
            ---
            CLOZE: El recurso potestativo se llama **reposición**.
            ---
            CLOZE: Frase sin marcador ni negrita.
            ---
            CLOZE: Frase con **dos** términos en **negrita**.
        """.trimIndent()

        val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(
            rawOutput = output,
            sourceParagraph = "Administrativo",
            allowClozeComplement = false,
            cardType = imanolpc.kardia.core.anki.CardType.CLOZE
        )

        assertEquals(3, cards.size)
        assertEquals("un mes", cards[0].back)
        assertEquals("72 horas", cards[1].back)
        assertEquals("reposición", cards[2].back)
        assertTrue(cards.all { it.front.contains("_______") && it.cardType == imanolpc.kardia.core.anki.CardType.CLOZE })
    }
}
