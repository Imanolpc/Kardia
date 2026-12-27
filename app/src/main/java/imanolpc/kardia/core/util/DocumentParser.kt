package imanolpc.kardia.core.util

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.BufferedReader
import java.io.InputStreamReader

object DocumentParser {

    /**
     * Extrae texto de una URI seleccionada (admite PDF y TXT).
     * Devuelve Result para no mezclar mensajes de error con los apuntes del usuario.
     */
    fun extractTextFromUri(context: Context, uri: Uri): Result<String> {
        val contentResolver = context.contentResolver
        val type = contentResolver.getType(uri) ?: ""

        var fileName = ""
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (nameIndex != -1 && cursor.moveToFirst()) {
                fileName = cursor.getString(nameIndex)?.lowercase() ?: ""
            }
        }

        return when {
            type.contains("pdf") || fileName.endsWith(".pdf") -> {
                extractTextFromPdf(context, uri)
            }
            type.contains("text") || type.contains("plain") || fileName.endsWith(".txt") -> {
                extractTextFromTxt(context, uri)
            }
            else -> {
                extractTextFromTxt(context, uri)
            }
        }
    }

    private fun extractTextFromPdf(context: Context, uri: Uri): Result<String> {
        return try {
            context.contentResolver.openInputStream(uri).use { inputStream ->
                if (inputStream == null) {
                    return Result.failure(Exception("No se pudo abrir el archivo PDF."))
                }
                val document = PDDocument.load(inputStream)
                try {
                    val stripper = PDFTextStripper()
                    val text = stripper.getText(document).trim()
                    if (text.isEmpty()) {
                        Result.failure(Exception("El PDF no contiene texto extraíble (puede ser un documento escaneado)."))
                    } else {
                        Result.success(text)
                    }
                } finally {
                    document.close()
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Error al leer el PDF: ${e.message ?: "formato inválido"}", e))
        }
    }

    private fun extractTextFromTxt(context: Context, uri: Uri): Result<String> {
        return try {
            context.contentResolver.openInputStream(uri).use { inputStream ->
                if (inputStream == null) {
                    return Result.failure(Exception("No se pudo abrir el archivo TXT."))
                }
                val text = BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    reader.readText().trim()
                }
                if (text.isEmpty()) {
                    Result.failure(Exception("El archivo está vacío."))
                } else {
                    Result.success(text)
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Error al leer el archivo: ${e.message ?: "error de lectura"}", e))
        }
    }
}
