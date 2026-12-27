package imanolpc.kardia.core.ai

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelCatalogTest {

    @Test
    fun defaultCatalog_containsOnlyValidLitertlmModels() {
        assertTrue(AIModelInfo.DEFAULT_CATALOG.isNotEmpty())
        for (model in AIModelInfo.DEFAULT_CATALOG) {
            assertTrue("Modelo ${model.id} debe usar .litertlm", model.filename.endsWith(".litertlm"))
            assertTrue("URL debe ser HTTPS en ${model.id}", model.downloadUrl.startsWith("https://"))
            assertTrue("sizeBytes debe ser > 0 en ${model.id}", model.sizeBytes > 0L)
            assertTrue("formattedSize inválido en ${model.id}", model.formattedSize.endsWith("MB") || model.formattedSize.endsWith("GB"))
        }
    }

    @Test
    fun rootModelsJson_matchesExpectedSchemaAndLitertlmFormat() {
        val candidates = listOf(
            File("models.json"),
            File("../models.json")
        )
        val modelsFile = candidates.firstOrNull { it.exists() }
        requireNotNull(modelsFile) { "No se encontró models.json para validar" }

        val rawJson = modelsFile.readText()
        val array = JSONArray(rawJson)
        assertEquals(AIModelInfo.DEFAULT_CATALOG.size, array.length())

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val filename = obj.getString("filename")
            val url = obj.getString("downloadUrl")
            assertTrue(filename.endsWith(".litertlm"))
            assertTrue(
                "URL no permitida: $url",
                url.startsWith("https://github.com/Imanolpc/Kardia-Models/releases/download/") ||
                    url.startsWith("https://huggingface.co/litert-community/")
            )
            assertTrue(obj.getLong("sizeBytes") > 0L)
        }
    }

    @Test
    fun formattedSize_usesDotDecimalSeparatorConsistently() {
        val model = AIModelInfo(
            id = "test",
            name = "Test",
            description = "",
            filename = "test.litertlm",
            downloadUrl = "https://example.com/test.litertlm",
            sizeBytes = 2L * 1024L * 1024L * 1024L
        )
        assertEquals("2.00 GB", model.formattedSize)
    }

    @Test
    fun parseModelsJson_filtersOutLegacyBinAndTaskModels() {
        val mixedJson = """
            [
              {
                "id": "legacy-bin",
                "name": "Legacy",
                "description": "",
                "filename": "gemma-3-1b-it-cpu-int4.bin",
                "downloadUrl": "https://example.com/old.bin",
                "sizeBytes": 100
              },
              {
                "id": "legacy-task",
                "name": "Legacy Task",
                "description": "",
                "filename": "qwen2.5.task",
                "downloadUrl": "https://example.com/old.task",
                "sizeBytes": 100
              },
              {
                "id": "modern-litertlm",
                "name": "Modern",
                "description": "",
                "filename": "Qwen3.5-0.8B_mixed48_h1024.litertlm",
                "downloadUrl": "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/main/Qwen3.5-0.8B_mixed48_h1024.litertlm",
                "sizeBytes": 486539264
              }
            ]
        """.trimIndent()

        val parsed = ModelCatalogRepository.parseModelsJson(mixedJson)
        assertEquals(1, parsed.size)
        assertEquals("modern-litertlm", parsed[0].id)
    }
}
