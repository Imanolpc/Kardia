package imanolpc.kardia.core.anki

import org.json.JSONArray

enum class CardType(
    val label: String,
    val shortBadge: String,
    val ankiTag: String
) {
    QA("Pregunta / Respuesta", "Q/A", ""),
    MCQ("Test A/B/C/D", "Test", "kardia_mcq"),
    TF("Verdadero / Falso", "V/F", "kardia_tf"),
    CLOZE("Huecos (Cloze)", "Cloze", "kardia_cloze"),
    COMPARE("Comparativa", "Comp.", "kardia_compare"),
    BIDIRECTIONAL("Bidireccional", "↔", "kardia_bidir");

    companion object {
        fun fromName(name: String?): CardType {
            return values().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: QA
        }

        fun encodeOptionsJson(options: List<String>): String {
            if (options.isEmpty()) return ""
            val array = JSONArray()
            options.forEach { array.put(it) }
            return array.toString()
        }

        fun decodeOptionsJson(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
