package imanolpc.kardia.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.suspendCancellableCoroutine
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.ZipInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

object DocumentParser {

    private const val MIN_EMBEDDED_PDF_CHARS = 30
    private const val MAX_OCR_PDF_PAGES = 12
    private const val MAX_OCR_BITMAP_WIDTH = 1600
    private const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    /**
     * Extrae texto de una URI seleccionada (admite PDF con OCR fallback, imágenes OCR, DOCX, MD y TXT).
     * Devuelve Result para no mezclar mensajes de error con los apuntes del usuario.
     */
    suspend fun extractTextFromUri(context: Context, uri: Uri): Result<String> {
        val contentResolver = context.contentResolver
        val type = contentResolver.getType(uri)?.lowercase() ?: ""
        val fileName = queryDisplayName(context, uri).lowercase()

        return when {
            type.startsWith("image/") || isImageExtension(fileName) -> {
                extractTextFromImage(context, uri)
            }
            type.contains("pdf") || fileName.endsWith(".pdf") -> {
                extractTextFromPdf(context, uri)
            }
            type == DOCX_MIME || fileName.endsWith(".docx") -> {
                extractTextFromDocx(context, uri)
            }
            type.contains("markdown") || type.contains("text") || type.contains("plain") ||
                fileName.endsWith(".md") || fileName.endsWith(".txt") -> {
                extractTextFromTxt(context, uri)
            }
            else -> {
                extractTextFromTxt(context, uri)
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex) ?: ""
                } else ""
            } ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun isImageExtension(fileName: String): Boolean {
        return fileName.endsWith(".jpg") ||
            fileName.endsWith(".jpeg") ||
            fileName.endsWith(".png") ||
            fileName.endsWith(".webp")
    }

    private suspend fun extractTextFromPdf(context: Context, uri: Uri): Result<String> {
        val embeddedTextResult = extractEmbeddedTextFromPdf(context, uri)
        val embeddedText = embeddedTextResult.getOrNull().orEmpty().trim()
        if (embeddedText.length >= MIN_EMBEDDED_PDF_CHARS) {
            return Result.success(embeddedText)
        }

        // Fallback automático a OCR offline para PDFs escaneados o basados en imagen
        val ocrResult = extractScannedPdfWithOcr(context, uri)
        return ocrResult.fold(
            onSuccess = { ocrText ->
                if (ocrText.isNotBlank()) {
                    Result.success(ocrText)
                } else if (embeddedText.isNotEmpty()) {
                    Result.success(embeddedText)
                } else {
                    Result.failure(Exception("El PDF no contiene texto legible (ni embebido ni detectable por OCR)."))
                }
            },
            onFailure = { ocrError ->
                if (embeddedText.isNotEmpty()) {
                    Result.success(embeddedText)
                } else {
                    val reason = embeddedTextResult.exceptionOrNull()?.message ?: ocrError.message ?: "formato inválido"
                    Result.failure(Exception("Error al leer el PDF: $reason", ocrError))
                }
            }
        )
    }

    private fun extractEmbeddedTextFromPdf(context: Context, uri: Uri): Result<String> {
        return try {
            context.contentResolver.openInputStream(uri).use { inputStream ->
                if (inputStream == null) {
                    return Result.failure(Exception("No se pudo abrir el archivo PDF."))
                }
                val document = PDDocument.load(inputStream)
                try {
                    val stripper = PDFTextStripper()
                    Result.success(stripper.getText(document).trim())
                } finally {
                    document.close()
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun extractScannedPdfWithOcr(context: Context, uri: Uri): Result<String> {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        return try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return Result.failure(Exception("No se pudo abrir el PDF para OCR."))
            renderer = PdfRenderer(pfd)

            val pageCount = renderer.pageCount.coerceAtMost(MAX_OCR_PDF_PAGES)
            if (pageCount == 0) {
                return Result.failure(Exception("El PDF no tiene páginas."))
            }

            val combined = StringBuilder()
            for (pageIndex in 0 until pageCount) {
                val page = renderer.openPage(pageIndex)
                var bitmap: Bitmap? = null
                try {
                    val scale = if (page.width > 0) {
                        (MAX_OCR_BITMAP_WIDTH.toFloat() / page.width.toFloat()).coerceIn(1f, 2.5f)
                    } else 1f
                    val targetWidth = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val targetHeight = (page.height * scale).roundToInt().coerceAtLeast(1)

                    bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val pageText = recognizeText(recognizer, InputImage.fromBitmap(bitmap, 0)).trim()
                    if (pageText.isNotEmpty()) {
                        if (combined.isNotEmpty()) combined.append("\n\n")
                        combined.append(pageText)
                    }
                } finally {
                    bitmap?.recycle()
                    page.close()
                }
            }

            Result.success(combined.toString().trim())
        } catch (e: Exception) {
            Result.failure(Exception("Error al aplicar OCR al PDF: ${e.message ?: "error desconocido"}", e))
        } finally {
            try {
                recognizer.close()
            } catch (_: Exception) {
            }
            try {
                renderer?.close()
            } catch (_: Exception) {
            }
            try {
                pfd?.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun extractTextFromImage(context: Context, uri: Uri): Result<String> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val image = InputImage.fromFilePath(context, uri)
            val text = recognizeText(recognizer, image).trim()
            if (text.isEmpty()) {
                Result.failure(Exception("No se detectó texto en la imagen."))
            } else {
                Result.success(text)
            }
        } catch (e: Exception) {
            Result.failure(Exception("Error al reconocer texto en la imagen: ${e.message ?: "error de OCR"}", e))
        } finally {
            try {
                recognizer.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun recognizeText(recognizer: TextRecognizer, image: InputImage): String =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result.text.orEmpty())
                    }
                }
                .addOnFailureListener { exc ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exc)
                    }
                }
        }

    private fun extractTextFromDocx(context: Context, uri: Uri): Result<String> {
        return try {
            context.contentResolver.openInputStream(uri).use { inputStream ->
                if (inputStream == null) {
                    return Result.failure(Exception("No se pudo abrir el archivo DOCX."))
                }
                val text = extractTextFromDocxStream(inputStream).trim()
                if (text.isEmpty()) {
                    Result.failure(Exception("El documento DOCX no contiene texto extraíble."))
                } else {
                    Result.success(text)
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Error al leer el archivo DOCX: ${e.message ?: "formato inválido"}", e))
        }
    }

    internal fun extractTextFromDocxStream(inputStream: InputStream): String {
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val normalizedName = entry.name.replace('\\', '/')
                if (!entry.isDirectory && normalizedName.equals("word/document.xml", ignoreCase = true)) {
                    val parser = Xml.newPullParser()
                    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    parser.setInput(zip, Charsets.UTF_8.name())
                    val sb = StringBuilder()
                    var insideTextNode = false
                    var eventType = parser.eventType
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                val localName = parser.name.substringAfter(':')
                                if (localName == "t") {
                                    insideTextNode = true
                                } else if (localName == "tab") {
                                    sb.append(' ')
                                } else if (localName == "br") {
                                    sb.append('\n')
                                }
                            }
                            XmlPullParser.TEXT -> {
                                if (insideTextNode) {
                                    sb.append(parser.text)
                                }
                            }
                            XmlPullParser.END_TAG -> {
                                val localName = parser.name.substringAfter(':')
                                if (localName == "t") {
                                    insideTextNode = false
                                } else if (localName == "p") {
                                    if (sb.isNotEmpty() && sb.last() != '\n') {
                                        sb.append('\n')
                                    }
                                    sb.append('\n')
                                }
                            }
                        }
                        eventType = parser.next()
                    }
                    return sb.toString()
                        .replace(Regex("\\n{3,}"), "\n\n")
                        .trim()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return ""
    }

    private fun extractTextFromTxt(context: Context, uri: Uri): Result<String> {
        return try {
            context.contentResolver.openInputStream(uri).use { inputStream ->
                if (inputStream == null) {
                    return Result.failure(Exception("No se pudo abrir el archivo TXT/MD."))
                }
                val text = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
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
