package imanolpc.kardia.core.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class LocalLLMManager(private val context: Context) {

    companion object {
        private const val TAG = "KardiaAI"

        /**
         * Ajusta el presupuesto total de KV cache (entrada + salida) según el tamaño/RAM del modelo
         * para contener el pico de memoria y evitar muertes por LMK.
         */
        fun resolveMaxNumTokens(model: AIModelInfo): Int {
            return when {
                model.recommendedRamMb >= 6144 -> 2048
                model.recommendedRamMb >= 4096 -> 1536
                else -> 1280
            }
        }
    }

    @Volatile
    private var activeEngine: Engine? = null

    @Volatile
    private var activeConversation: Conversation? = null

    val modelDirectory = File(context.filesDir, "llm")
    private val cacheDirectory = File(context.cacheDir, "litertlm_cache")

    init {
        if (!modelDirectory.exists()) {
            modelDirectory.mkdirs()
        }
        if (!cacheDirectory.exists()) {
            cacheDirectory.mkdirs()
        }
    }

    /**
     * Retorna el archivo File correspondiente a un modelo.
     */
    fun getModelFile(filename: String): File {
        return File(modelDirectory, filename)
    }

    /**
     * Verifica si un modelo específico está descargado y tiene tamaño válido.
     */
    fun isModelDownloaded(model: AIModelInfo): Boolean {
        val file = getModelFile(model.filename)
        return file.exists() && file.length() > 0
    }

    /**
     * Verifica si existe al menos un modelo compatible (.litertlm) disponible en el dispositivo.
     */
    fun hasAnyModelDownloaded(): Boolean {
        val files = modelDirectory.listFiles { file ->
            file.isFile && file.name.endsWith(".litertlm", ignoreCase = true) && file.length() > 0
        }
        return !files.isNullOrEmpty()
    }

    /**
     * Elimina un archivo de modelo y su caché compilada asociada para liberar almacenamiento.
     */
    fun deleteModel(model: AIModelInfo): Boolean {
        close()
        clearModelCache(model.filename)
        val file = getModelFile(model.filename)
        return if (file.exists()) {
            file.delete()
        } else false
    }

    /**
     * Devuelve el tamaño total ocupado por la caché de compilación GPU/CPU (ML Drift / XNNPACK).
     */
    fun getCacheSizeBytes(): Long {
        if (!cacheDirectory.exists() || !cacheDirectory.isDirectory) return 0L
        return cacheDirectory.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() }
            ?: 0L
    }

    /**
     * Borra los archivos de caché asociados a un modelo concreto.
     */
    fun clearModelCache(filename: String): Long {
        if (!cacheDirectory.exists() || !cacheDirectory.isDirectory) return 0L
        var freedBytes = 0L
        cacheDirectory.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(filename)) {
                val len = file.length()
                if (file.delete()) {
                    freedBytes += len
                }
            }
        }
        return freedBytes
    }

    /**
     * Limpia toda la caché compilada en litertlm_cache (se regenerará bajo demanda).
     */
    fun clearAllCache(): Long {
        close()
        if (!cacheDirectory.exists() || !cacheDirectory.isDirectory) return 0L
        var freedBytes = 0L
        cacheDirectory.listFiles()?.forEach { file ->
            if (file.isFile) {
                val len = file.length()
                if (file.delete()) {
                    freedBytes += len
                }
            }
        }
        return freedBytes
    }

    /**
     * Devuelve la RAM total física del dispositivo en MB.
     */
    fun getDeviceTotalRamMb(): Int {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            (memInfo.totalMem / (1024L * 1024L)).toInt()
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Descarga un modelo Over-The-Air (OTA) emitiendo el progreso en tiempo real.
     * Incluye verificación previa de almacenamiento, reanudación con HTTP Range y cancelación limpia.
     */
    fun downloadModel(model: AIModelInfo): Flow<DownloadStatus> = callbackFlow {
        var activeCall: Call? = null

        val job = launch(Dispatchers.IO) {
            try {
                val stat = StatFs(context.filesDir.path)
                val availableBytes = stat.availableBlocksLong * stat.blockSizeLong
                val requiredBytes = if (model.sizeBytes > 0) model.sizeBytes + 150_000_000L else 1_000_000_000L
                if (availableBytes < requiredBytes) {
                    val neededMb = requiredBytes / (1024 * 1024)
                    val freeMb = availableBytes / (1024 * 1024)
                    trySend(
                        DownloadStatus.Error(
                            Exception("Espacio insuficiente en el dispositivo. Necesitas al menos $neededMb MB libres (disponibles: $freeMb MB).")
                        )
                    )
                    close()
                    return@launch
                }

                val finalFile = getModelFile(model.filename)
                val tempFile = File(modelDirectory, "${model.filename}.tmp")
                var existingBytes = if (tempFile.exists()) tempFile.length() else 0L

                if (model.sizeBytes > 0 && existingBytes >= model.sizeBytes) {
                    tempFile.delete()
                    existingBytes = 0L
                }

                val client = OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()

                val requestBuilder = Request.Builder().url(model.downloadUrl)
                if (existingBytes > 0L) {
                    requestBuilder.addHeader("Range", "bytes=$existingBytes-")
                }
                val request = requestBuilder.build()

                val call = client.newCall(request)
                activeCall = call

                val initialMsg = if (existingBytes > 0L) "Reanudando descarga..." else "Conectando con el servidor..."
                val initialProgress = if (model.sizeBytes > 0 && existingBytes > 0L) {
                    (existingBytes.toFloat() / model.sizeBytes).coerceIn(0f, 1f)
                } else 0f
                trySend(DownloadStatus.Progress(initialProgress, initialMsg))

                call.execute().use { response ->
                    val isPartial = response.code == 206
                    val isSuccess = response.code == 200 || isPartial

                    if (!isSuccess) {
                        val friendlyError = mapHttpError(response.code, model)
                        trySend(DownloadStatus.Error(Exception(friendlyError)))
                        close()
                        return@use
                    }

                    val append = isPartial
                    if (!append && existingBytes > 0L) {
                        existingBytes = 0L
                        if (tempFile.exists()) tempFile.delete()
                    }

                    val body = response.body
                    if (body == null) {
                        trySend(DownloadStatus.Error(Exception("Respuesta vacía del servidor.")))
                        close()
                        return@use
                    }

                    val totalBytes = if (isPartial) {
                        existingBytes + body.contentLength()
                    } else {
                        if (body.contentLength() > 0) body.contentLength() else model.sizeBytes
                    }

                    var bytesCopied = existingBytes
                    val buffer = ByteArray(32 * 1024)

                    body.byteStream().use { inputStream ->
                        FileOutputStream(tempFile, append).use { outputStream ->
                            var bytesRead = inputStream.read(buffer)
                            var lastProgressReportTime = System.currentTimeMillis()

                            while (bytesRead != -1) {
                                outputStream.write(buffer, 0, bytesRead)
                                bytesCopied += bytesRead

                                val currentTime = System.currentTimeMillis()
                                if (currentTime - lastProgressReportTime > 150) {
                                    val progress = if (totalBytes > 0) bytesCopied.toFloat() / totalBytes else 0.0f
                                    val mbCopied = bytesCopied / (1024 * 1024)
                                    val mbTotal = totalBytes / (1024 * 1024)
                                    trySend(
                                        DownloadStatus.Progress(
                                            progress = progress.coerceIn(0f, 1f),
                                            message = "Descargando ${model.name}: $mbCopied MB / $mbTotal MB (${(progress * 100).toInt()}%)"
                                        )
                                    )
                                    lastProgressReportTime = currentTime
                                }
                                bytesRead = inputStream.read(buffer)
                            }
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (tempFile.renameTo(finalFile)) {
                        trySend(DownloadStatus.Success(finalFile.absolutePath))
                    } else {
                        trySend(DownloadStatus.Error(Exception("No se pudo guardar el archivo final en el almacenamiento.")))
                    }
                    close()
                }
            } catch (e: Exception) {
                if (e is IOException && (e.message?.contains("Socket closed", ignoreCase = true) == true || e.message?.contains("Canceled", ignoreCase = true) == true)) {
                    // Cancelación intencional por awaitClose
                } else {
                    val friendlyError = mapThrowable(e)
                    trySend(DownloadStatus.Error(Exception(friendlyError)))
                }
                close()
            }
        }

        awaitClose {
            activeCall?.cancel()
            job.cancel()
        }
    }

    /**
     * Importa un modelo local (.litertlm) seleccionado por el usuario desde el almacenamiento
     * copiándolo a la carpeta privada de la app.
     */
    fun importModelFromUri(uri: Uri, targetFilename: String): Flow<DownloadStatus> = callbackFlow {
        val job = launch(Dispatchers.IO) {
            try {
                val totalBytes = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
                val stat = StatFs(context.filesDir.path)
                val availableBytes = stat.availableBlocksLong * stat.blockSizeLong

                if (totalBytes > 0 && availableBytes < totalBytes + 100_000_000L) {
                    val neededMb = (totalBytes + 100_000_000L) / (1024 * 1024)
                    val freeMb = availableBytes / (1024 * 1024)
                    trySend(DownloadStatus.Error(Exception("Espacio insuficiente en el dispositivo (necesitas $neededMb MB libres, disponibles: $freeMb MB).")))
                    close()
                    return@launch
                }

                val finalFile = getModelFile(targetFilename)
                val tempFile = File(modelDirectory, "$targetFilename.tmp")
                if (tempFile.exists()) tempFile.delete()

                val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    trySend(DownloadStatus.Error(Exception("No se pudo abrir el archivo seleccionado")))
                    close()
                    return@launch
                }

                var bytesCopied = 0L
                val buffer = ByteArray(64 * 1024)

                trySend(DownloadStatus.Progress(0.0f, "Importando modelo local..."))

                inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        var bytesRead = input.read(buffer)
                        var lastProgressReportTime = System.currentTimeMillis()

                        while (bytesRead != -1) {
                            output.write(buffer, 0, bytesRead)
                            bytesCopied += bytesRead

                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastProgressReportTime > 150) {
                                val progress = if (totalBytes > 0) bytesCopied.toFloat() / totalBytes else 0.5f
                                val mbCopied = bytesCopied / (1024 * 1024)
                                trySend(
                                    DownloadStatus.Progress(
                                        progress = progress.coerceIn(0f, 1f),
                                        message = "Copiando archivo local: $mbCopied MB..."
                                    )
                                )
                                lastProgressReportTime = currentTime
                            }
                            bytesRead = input.read(buffer)
                        }
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (tempFile.renameTo(finalFile)) {
                    trySend(DownloadStatus.Success(finalFile.absolutePath))
                } else {
                    trySend(DownloadStatus.Error(Exception("Error al guardar el archivo importado.")))
                }
                close()
            } catch (e: Exception) {
                trySend(DownloadStatus.Error(Exception(mapThrowable(e))))
                close()
            }
        }

        awaitClose {
            job.cancel()
        }
    }

    private fun mapHttpError(code: Int, model: AIModelInfo): String {
        return when (code) {
            401, 403 -> "El modelo '${model.name}' requiere autorización o el enlace ha caducado (HTTP $code)."
            404 -> "El archivo de '${model.name}' no se encuentra en el servidor (HTTP 404). Comprueba que esté disponible en el catálogo."
            in 500..599 -> "El servidor de descarga no se encuentra disponible temporalmente (HTTP $code). Inténtalo más tarde."
            else -> "Error en el servidor durante la descarga: HTTP $code"
        }
    }

    private fun mapThrowable(e: Throwable): String {
        return when (e) {
            is UnknownHostException -> "Sin conexión a internet o el servidor no responde."
            is SocketTimeoutException -> "La conexión tardó demasiado tiempo en responder (Tiempo de espera agotado)."
            is IOException -> {
                val msg = e.message ?: ""
                when {
                    msg.contains("ENOSPC", ignoreCase = true) -> "Almacenamiento interno insuficiente durante la descarga."
                    msg.contains("Canceled", ignoreCase = true) || msg.contains("Socket closed", ignoreCase = true) -> "Descarga cancelada."
                    else -> "Error de red/almacenamiento: ${e.message}"
                }
            }
            else -> e.message ?: "Error desconocido durante la descarga."
        }
    }

    /**
     * Inicializa el Engine de LiteRT-LM bajo demanda (GPU con fallback automático a CPU).
     */
    suspend fun initializeModel(model: AIModelInfo): Result<Unit> = withContext(Dispatchers.IO) {
        return@withContext try {
            val file = getModelFile(model.filename)
            if (!file.exists() || file.length() == 0L) {
                return@withContext Result.failure(Exception("El modelo '${model.name}' no está descargado."))
            }

            if (!file.name.endsWith(".litertlm", ignoreCase = true)) {
                return@withContext Result.failure(
                    Exception("El archivo '${file.name}' usa un formato heredado. Descarga un modelo .litertlm actualizado desde Ajustes.")
                )
            }

            close()
            Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
            if (!cacheDirectory.exists()) cacheDirectory.mkdirs()

            val maxNumTokens = resolveMaxNumTokens(model)
            Log.i(TAG, "Inicializando ${model.id} con maxNumTokens=$maxNumTokens (KV cache acotada)")

            val engine = try {
                val gpuConfig = EngineConfig(
                    modelPath = file.absolutePath,
                    backend = Backend.GPU(),
                    maxNumTokens = maxNumTokens,
                    cacheDir = cacheDirectory.absolutePath
                )
                Engine(gpuConfig).apply { initialize() }
            } catch (gpuError: Throwable) {
                Log.w(TAG, "GPU backend no disponible, usando CPU fallback: ${gpuError.message}")
                val cpuConfig = EngineConfig(
                    modelPath = file.absolutePath,
                    backend = Backend.CPU(),
                    maxNumTokens = maxNumTokens,
                    cacheDir = cacheDirectory.absolutePath
                )
                Engine(cpuConfig).apply { initialize() }
            }

            activeEngine = engine
            Result.success(Unit)
        } catch (e: Throwable) {
            close()
            Result.failure(Exception(e.message ?: "Error al inicializar LiteRT-LM", e))
        }
    }

    /**
     * Genera respuestas en streaming asíncrono usando una Conversation aislada por fragmento.
     */
    fun generateFlashcardsStream(
        systemInstruction: String,
        userPrompt: String,
        maxOutputTokens: Int = 240
    ): Flow<InferenceStatus> = flow {
        val engine = activeEngine
        if (engine == null || !engine.isInitialized()) {
            emit(InferenceStatus.Error(Exception("Motor LiteRT-LM no inicializado en memoria")))
            return@flow
        }

        emit(InferenceStatus.Starting)

        val conversationConfig = ConversationConfig(
            systemInstruction = Contents.of(systemInstruction),
            samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.2),
            extraContext = mapOf("enable_thinking" to false),
            thinkingConfig = ThinkingConfig(enableThinking = false),
            maxOutputToken = maxOutputTokens
        )

        val conversation = engine.createConversation(conversationConfig)
        activeConversation = conversation

        try {
            conversation.sendMessageAsync(
                userPrompt,
                extraContext = mapOf("enable_thinking" to false)
            ).collect { message ->
                val chunkText = message.contents.contents
                    .filterIsInstance<Content.Text>()
                    .joinToString("") { it.text }
                if (chunkText.isNotEmpty()) {
                    emit(InferenceStatus.Token(chunkText))
                }
            }
            emit(InferenceStatus.Completed)
        } finally {
            try {
                if (conversation.isAlive) {
                    conversation.cancelProcess()
                }
            } catch (_: Throwable) {
            }
            try {
                conversation.close()
            } catch (_: Throwable) {
            }
            if (activeConversation === conversation) {
                activeConversation = null
            }
        }
    }.catch { throwable ->
        emit(InferenceStatus.Error(throwable))
    }.onCompletion {
        activeConversation = null
    }.flowOn(Dispatchers.IO)

    /**
     * Cierra y destruye la instancia del motor en memoria nativa
     * y fuerza la recolección de basura para devolver la RAM a Android.
     */
    fun close() {
        try {
            activeConversation?.let { conv ->
                if (conv.isAlive) {
                    conv.cancelProcess()
                }
                conv.close()
            }
        } catch (_: Throwable) {
        } finally {
            activeConversation = null
        }

        try {
            activeEngine?.close()
        } catch (_: Throwable) {
        } finally {
            activeEngine = null
            System.gc()
        }
    }

    sealed interface DownloadStatus {
        data class Progress(val progress: Float, val message: String) : DownloadStatus
        data class Success(val path: String) : DownloadStatus
        data class Error(val exception: Throwable) : DownloadStatus
    }

    sealed interface InferenceStatus {
        object Starting : InferenceStatus
        data class Token(val text: String) : InferenceStatus
        object Completed : InferenceStatus
        data class Error(val exception: Throwable) : InferenceStatus
    }
}
