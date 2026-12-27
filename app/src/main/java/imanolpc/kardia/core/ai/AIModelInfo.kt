package imanolpc.kardia.core.ai

import java.util.Locale

/**
 * Representa la información de un modelo LLM disponible para inferencia local.
 */
data class AIModelInfo(
    val id: String,
    val name: String,
    val description: String,
    val filename: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val recommendedRamMb: Int = 4096,
    val isLocalImport: Boolean = false
) {
    /**
     * Formatea el tamaño en MB o GB de forma legible para el usuario.
     */
    val formattedSize: String
        get() {
            if (sizeBytes <= 0) return "Desconocido"
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) {
                String.format(Locale.US, "%.2f GB", mb / 1024.0)
            } else {
                String.format(Locale.US, "%.0f MB", mb)
            }
        }

    companion object {
        /**
         * Catálogo base precargado en caso de no haber conexión a internet
         * o para arranque instantáneo sin esperar al endpoint remoto.
         */
        val DEFAULT_CATALOG = listOf(
            AIModelInfo(
                id = "qwen-3.5-0.8b-litertlm",
                name = "Qwen 3.5 0.8B (Recomendado · Rápido)",
                description = "Verificado en local (464 MB). Carga instantánea, respuestas rápidas en español y gran equilibrio memoria/calidad.",
                filename = "Qwen3.5-0.8B_mixed48_h1024.litertlm",
                downloadUrl = "https://github.com/Imanolpc/Kardia-Models/releases/download/v1.0-models/Qwen3.5-0.8B_mixed48_h1024.litertlm",
                sizeBytes = 486_539_264L,
                recommendedRamMb = 3072
            ),
            AIModelInfo(
                id = "lfm-2.5-1.2b-it-litertlm",
                name = "LFM 2.5 1.2B IT (Respuestas Ultra Concisas)",
                description = "Verificado en local (702 MB). Arquitectura híbrida Liquid AI: respuestas muy breves (2-3 palabras), alta precisión en español y baja latencia.",
                filename = "LFM2.5-1.2B-Instruct_int4.litertlm",
                downloadUrl = "https://github.com/Imanolpc/Kardia-Models/releases/download/v1.0-models/LFM2.5-1.2B-Instruct_int4.litertlm",
                sizeBytes = 736_015_744L,
                recommendedRamMb = 3072
            ),
            AIModelInfo(
                id = "qwen-3-1.7b-litertlm",
                name = "Qwen 3 1.7B (Máxima Precisión)",
                description = "Verificado en local (932 MB). Cuantización dinámica 4-bit para apuntes densos de oposiciones, medicina o derecho (4GB+ RAM).",
                filename = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
                downloadUrl = "https://github.com/Imanolpc/Kardia-Models/releases/download/v1.0-models/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
                sizeBytes = 977_184_032L,
                recommendedRamMb = 4096
            ),
            AIModelInfo(
                id = "gemma-4-e2b-it-litertlm",
                name = "Gemma 4 E2B (Avanzado · Solo Texto)",
                description = "Verificado en local (2.31 GB). Modelo oficial de Google en modo solo texto: máxima calidad de flashcards en español y gran fidelidad (6GB+ RAM).",
                filename = "gemma-4-E2B-it.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
                sizeBytes = 2_481_831_936L,
                recommendedRamMb = 6144
            )
        )
    }
}
