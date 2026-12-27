package imanolpc.kardia.ui.generator

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import imanolpc.kardia.core.ai.AIModelInfo
import imanolpc.kardia.core.ai.FlashcardGenerationEngine
import imanolpc.kardia.core.ai.LocalLLMManager
import imanolpc.kardia.core.ai.ModelCatalogRepository
import imanolpc.kardia.core.anki.AnkiApkgCompiler
import imanolpc.kardia.core.anki.AnkiDroidConnector
import imanolpc.kardia.core.anki.DraftCard
import imanolpc.kardia.core.database.DeckRepository
import imanolpc.kardia.core.util.DocumentParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class GeneratorViewModel(application: Application) : AndroidViewModel(application) {

    val llmManager = LocalLLMManager(application)
    val catalogRepository = ModelCatalogRepository(application)
    val deckRepository = DeckRepository(application)
    private val compiler = AnkiApkgCompiler(application)
    private val connector = AnkiDroidConnector(application)

    private val _uiState = MutableStateFlow<GeneratorState>(GeneratorState.ModelNotDownloaded())
    val uiState: StateFlow<GeneratorState> = _uiState.asStateFlow()

    // Persistencia del formulario entre pestañas
    private val _notesInput = MutableStateFlow("")
    val notesInput: StateFlow<String> = _notesInput.asStateFlow()

    private val _deckName = MutableStateFlow("Kardia AI Deck")
    val deckName: StateFlow<String> = _deckName.asStateFlow()

    // Model settings state
    private val _availableModels = MutableStateFlow<List<AIModelInfo>>(AIModelInfo.DEFAULT_CATALOG)
    val availableModels: StateFlow<List<AIModelInfo>> = _availableModels.asStateFlow()

    private val _selectedModel = MutableStateFlow<AIModelInfo?>(AIModelInfo.DEFAULT_CATALOG.first())
    val selectedModel: StateFlow<AIModelInfo?> = _selectedModel.asStateFlow()

    private val _downloadingModelId = MutableStateFlow<String?>(null)
    val downloadingModelId: StateFlow<String?> = _downloadingModelId.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _downloadMessage = MutableStateFlow<String?>("")
    val downloadMessage: StateFlow<String?> = _downloadMessage.asStateFlow()

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    private var generationJob: Job? = null

    init {
        loadCatalogAndCheckModel()
    }

    fun onNotesChanged(notes: String) {
        _notesInput.value = notes
        val state = _uiState.value
        if (state is GeneratorState.Idle && state.errorMessage != null) {
            _uiState.value = state.copy(notesInput = notes, errorMessage = null)
        }
    }

    fun onDeckNameChanged(name: String) {
        _deckName.value = name
    }

    fun showErrorMessage(message: String) {
        val state = _uiState.value
        if (state is GeneratorState.Idle) {
            _uiState.value = state.copy(errorMessage = message)
        } else {
            _uiState.value = GeneratorState.Error(message)
        }
    }

    /**
     * Carga el catálogo de modelos remotos/locales y establece el estado inicial.
     * Cero impacto en RAM porque no se carga el modelo hasta que se solicita generar.
     */
    fun loadCatalogAndCheckModel() {
        viewModelScope.launch {
            val models = catalogRepository.getAvailableModels(llmManager.modelDirectory)
            _availableModels.value = models

            val selectedId = catalogRepository.getSelectedModelId()
            val currentSelected = models.find { it.id == selectedId }
                ?: models.find { llmManager.isModelDownloaded(it) }
                ?: models.firstOrNull()

            _selectedModel.value = currentSelected

            val currentState = _uiState.value
            if (currentState is GeneratorState.Generating || currentState is GeneratorState.Drafting) {
                return@launch
            }

            if (currentSelected != null && llmManager.isModelDownloaded(currentSelected)) {
                _uiState.value = GeneratorState.Idle(
                    notesInput = _notesInput.value,
                    deckName = _deckName.value,
                    activeModel = currentSelected
                )
            } else {
                _uiState.value = GeneratorState.ModelNotDownloaded(
                    downloadMessage = "Descarga o importa un modelo para comenzar.",
                    selectedModel = currentSelected
                )
            }
        }
    }

    fun openSettings() {
        _isSettingsOpen.value = true
        loadCatalogAndCheckModel()
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
    }

    /**
     * Selecciona un modelo activo para las generaciones.
     */
    fun selectModel(model: AIModelInfo) {
        _selectedModel.value = model
        catalogRepository.setSelectedModelId(model.id)

        if (llmManager.isModelDownloaded(model)) {
            _uiState.value = GeneratorState.Idle(
                notesInput = _notesInput.value,
                deckName = _deckName.value,
                activeModel = model
            )
        } else {
            _uiState.value = GeneratorState.ModelNotDownloaded(
                downloadMessage = "El modelo ${model.name} no está descargado.",
                selectedModel = model
            )
        }
    }

    /**
     * Descarga un modelo OTA emitiendo progreso visual.
     */
    fun downloadModel(model: AIModelInfo) {
        if (_downloadingModelId.value != null) return

        _downloadingModelId.value = model.id
        _downloadProgress.value = 0f
        _downloadMessage.value = "Iniciando descarga de ${model.name}..."

        val currentState = _uiState.value
        if (currentState is GeneratorState.ModelNotDownloaded) {
            _uiState.value = currentState.copy(
                isDownloading = true,
                downloadMessage = _downloadMessage.value ?: "",
                selectedModel = model
            )
        }

        viewModelScope.launch {
            llmManager.downloadModel(model).collect { status ->
                when (status) {
                    is LocalLLMManager.DownloadStatus.Progress -> {
                        _downloadProgress.value = status.progress
                        _downloadMessage.value = status.message
                        val state = _uiState.value
                        if (state is GeneratorState.ModelNotDownloaded) {
                            _uiState.value = state.copy(
                                downloadProgress = status.progress,
                                downloadMessage = status.message,
                                isDownloading = true
                            )
                        }
                    }
                    is LocalLLMManager.DownloadStatus.Success -> {
                        _downloadingModelId.value = null
                        _downloadProgress.value = 1f
                        _downloadMessage.value = "Descarga completada"
                        selectModel(model)
                    }
                    is LocalLLMManager.DownloadStatus.Error -> {
                        _downloadingModelId.value = null
                        _downloadMessage.value = "Error: ${status.exception.message}"
                        _uiState.value = GeneratorState.ModelNotDownloaded(
                            errorMessage = "Fallo en la descarga: ${status.exception.message}",
                            isDownloading = false,
                            selectedModel = model
                        )
                    }
                }
            }
        }
    }

    /**
     * Importa un archivo de modelo local desde el almacenamiento mediante SAF.
     */
    fun importLocalModel(uri: Uri, targetFilename: String) {
        viewModelScope.launch {
            _downloadingModelId.value = "importing"
            _downloadProgress.value = 0f
            _downloadMessage.value = "Importando modelo..."

            llmManager.importModelFromUri(uri, targetFilename).collect { status ->
                when (status) {
                    is LocalLLMManager.DownloadStatus.Progress -> {
                        _downloadProgress.value = status.progress
                        _downloadMessage.value = status.message
                    }
                    is LocalLLMManager.DownloadStatus.Success -> {
                        _downloadingModelId.value = null
                        _downloadProgress.value = 1f
                        loadCatalogAndCheckModel()
                    }
                    is LocalLLMManager.DownloadStatus.Error -> {
                        _downloadingModelId.value = null
                        _downloadMessage.value = "Error al importar: ${status.exception.message}"
                    }
                }
            }
        }
    }

    /**
     * Elimina un modelo del almacenamiento local.
     */
    fun deleteModel(model: AIModelInfo) {
        viewModelScope.launch {
            llmManager.deleteModel(model)
            loadCatalogAndCheckModel()
        }
    }

    /**
     * Extrae de forma asíncrona en IO el texto de un PDF o TXT.
     */
    fun extractTextFromDocument(uri: Uri, onCompleted: () -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                DocumentParser.extractTextFromUri(getApplication(), uri)
            }
            result.onSuccess { extractedText ->
                _notesInput.value = extractedText
                val current = _uiState.value
                if (current is GeneratorState.Idle) {
                    _uiState.value = current.copy(notesInput = extractedText, errorMessage = null)
                }
            }.onFailure { error ->
                val current = _uiState.value
                if (current is GeneratorState.Idle) {
                    _uiState.value = current.copy(errorMessage = error.message ?: "No se pudo leer el documento.")
                }
            }
            onCompleted()
        }
    }

    /**
     * Genera tarjetas en base a los apuntes.
     * Carga el modelo bajo demanda (Lazy) y lo destruye de la RAM inmediatamente tras finalizar.
     */
    fun generateFlashcards(notes: String, deckName: String) {
        _notesInput.value = notes
        val effectiveDeckName = deckName.trim().ifEmpty { "Kardia AI Deck" }
        _deckName.value = effectiveDeckName

        if (notes.isBlank()) {
            _uiState.value = GeneratorState.Idle(
                notesInput = notes,
                deckName = effectiveDeckName,
                errorMessage = "Los apuntes no pueden estar vacíos",
                activeModel = _selectedModel.value
            )
            return
        }

        val model = _selectedModel.value
        if (model == null || !llmManager.isModelDownloaded(model)) {
            _uiState.value = GeneratorState.ModelNotDownloaded(
                downloadMessage = "Por favor, descarga o selecciona un modelo válido.",
                selectedModel = model
            )
            return
        }

        _uiState.value = GeneratorState.Generating(0.05f, "Inicializando motor '${model.name}' en memoria...")
        generateFlashcardsScoped(notes, effectiveDeckName, model)
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        llmManager.close()
        resetToIdle()
    }

    /**
     * Ejecución Scoped: Inicializa en RAM -> Infiere tokens -> Destruye modelo de RAM (close + GC).
     */
    private fun generateFlashcardsScoped(notes: String, deckName: String, model: AIModelInfo) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch(Dispatchers.Default) {
            val allDrafts = mutableListOf<DraftCard>()
            val chunkErrors = mutableListOf<String>()

            try {
                // 1. Cargar modelo en memoria RAM
                val initResult = llmManager.initializeModel(model)
                if (initResult.isFailure) {
                    _uiState.value = GeneratorState.Error(
                        "Error al cargar el modelo '${model.name}' en memoria: ${initResult.exceptionOrNull()?.message}"
                    )
                    return@launch
                }

                // 2. Segmentar apuntes sin desbordar el contexto
                val chunkResult = FlashcardGenerationEngine.splitIntoChunks(notes)
                val chunks = chunkResult.chunks
                val totalChunks = chunks.size

                if (totalChunks == 0) {
                    _uiState.value = GeneratorState.Error("No se encontró texto suficiente para generar tarjetas.")
                    return@launch
                }

                val truncationNotice = if (chunkResult.wasTruncated) {
                    "Nota: el texto superaba el límite por sesión y se procesaron los primeros $totalChunks de ${chunkResult.totalOriginalChunks} fragmentos."
                } else null

                val systemInstruction = FlashcardGenerationEngine.buildSystemInstruction()

                for ((chunkIndex, chunk) in chunks.withIndex()) {
                    val progressVal = 0.15f + (chunkIndex.toFloat() / totalChunks) * 0.75f
                    _uiState.value = GeneratorState.Generating(
                        progress = progressVal,
                        subtaskDescription = "Procesando sección ${chunkIndex + 1} de $totalChunks...",
                        warningMessage = truncationNotice
                    )

                    val userPrompt = FlashcardGenerationEngine.buildUserPrompt(chunk)
                    val responseBuilder = StringBuilder()

                    llmManager.generateFlashcardsStream(systemInstruction, userPrompt).collect { status ->
                        when (status) {
                            is LocalLLMManager.InferenceStatus.Token -> {
                                responseBuilder.append(status.text)
                            }
                            is LocalLLMManager.InferenceStatus.Completed -> {
                                Log.d("KardiaAI", "Sección ${chunkIndex + 1}/$totalChunks completada:\n$responseBuilder")
                            }
                            is LocalLLMManager.InferenceStatus.Error -> {
                                val msg = status.exception.message ?: "Error de inferencia desconocido"
                                chunkErrors.add(msg)
                                Log.e("KardiaAI", "Error en sección ${chunkIndex + 1}: $msg", status.exception)
                            }
                            else -> {}
                        }
                    }

                    val cards = FlashcardGenerationEngine.parseFlashcardsForChunk(
                        rawOutput = responseBuilder.toString(),
                        sourceParagraph = chunk,
                        allowClozeComplement = true
                    )
                    allDrafts.addAll(cards)
                }

                if (allDrafts.isEmpty()) {
                    val errorDetail = if (chunkErrors.isNotEmpty()) {
                        "No se pudieron generar tarjetas (${chunkErrors.first()})."
                    } else {
                        "El modelo no pudo extraer tarjetas Q/A válidas para este texto. Prueba con apuntes más estructurados o selecciona otro modelo."
                    }
                    _uiState.value = GeneratorState.Error(errorDetail)
                } else {
                    val warning = when {
                        truncationNotice != null && chunkErrors.isNotEmpty() ->
                            "$truncationNotice Además, ${chunkErrors.size} fragmento(s) fallaron durante la inferencia."
                        truncationNotice != null -> truncationNotice
                        chunkErrors.isNotEmpty() ->
                            "Aviso: ${chunkErrors.size} fragmento(s) tuvieron errores de inferencia y se omitieron."
                        else -> null
                    }
                    _uiState.value = GeneratorState.Drafting(
                        deckName = deckName,
                        drafts = allDrafts,
                        warningMessage = warning
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = GeneratorState.Error("Error durante la generación: ${e.message}")
            } finally {
                // 3. LIBERACIÓN INMEDIATA DE MEMORIA RAM
                llmManager.close()
            }
        }
    }

    /**
     * Guarda el mazo y las tarjetas directamente en la base de datos local de Kardia (Room).
     */
    fun saveToKardia(deckName: String, drafts: List<DraftCard>) {
        if (drafts.isEmpty()) {
            _uiState.value = GeneratorState.Error("No hay tarjetas para guardar.")
            return
        }

        _uiState.value = GeneratorState.Generating(0.90f, "Guardando en la biblioteca de Kardia...")

        viewModelScope.launch {
            try {
                deckRepository.saveDeckWithDraftCards(deckName, drafts)
                _uiState.value = GeneratorState.Success(
                    message = "¡Mazo guardado en Kardia!",
                    detail = "Se han guardado ${drafts.size} tarjetas en tu biblioteca local. Puedes repasarlas en cualquier momento desde 'Mis Mazos'."
                )
            } catch (e: Exception) {
                _uiState.value = GeneratorState.Error("Error al guardar en la base de datos: ${e.message}")
            }
        }
    }

    /**
     * Compila y exporta las tarjetas a un archivo .apkg local listo para compartir.
     */
    fun exportToApkg(deckName: String, drafts: List<DraftCard>) {
        if (drafts.isEmpty()) {
            _uiState.value = GeneratorState.Error("No hay tarjetas para exportar.")
            return
        }

        _uiState.value = GeneratorState.Generating(0.90f, "Compilando base de datos SQLite (.apkg)...")

        viewModelScope.launch {
            val exportDir = File(getApplication<Application>().filesDir, "exports")
            if (!exportDir.exists()) exportDir.mkdirs()

            val sanitizedDeckName = deckName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Kardia_Deck" }
            val targetFile = File(exportDir, "$sanitizedDeckName.apkg")

            val result = compiler.compile(drafts, deckName, targetFile)
            if (result.isSuccess) {
                _uiState.value = GeneratorState.Success(
                    message = "¡Mazo compilado exitosamente!",
                    detail = "Archivo '${targetFile.name}' listo para compartir o abrir directamente en Anki.",
                    exportedFile = targetFile
                )
            } else {
                _uiState.value = GeneratorState.Error(
                    "Error al compilar el SQLite: ${result.exceptionOrNull()?.message}"
                )
            }
        }
    }

    fun isAnkiDroidAvailable(): Boolean {
        return connector.isAnkiDroidAvailable()
    }

    fun importToAnkiDroid(deckName: String, drafts: List<DraftCard>) {
        if (drafts.isEmpty()) {
            _uiState.value = GeneratorState.Error("No hay tarjetas para importar.")
            return
        }

        _uiState.value = GeneratorState.Generating(0.90f, "Conectando con la base de datos de AnkiDroid...")

        viewModelScope.launch {
            val result = connector.addNotesToAnkiDroid(deckName, drafts)
            if (result.isSuccess) {
                val insertedCount = result.getOrNull() ?: 0
                _uiState.value = GeneratorState.Success(
                    message = "¡Mazo inyectado en AnkiDroid!",
                    detail = "Se agregaron exitosamente $insertedCount de ${drafts.size} tarjetas directamente a la base de datos de AnkiDroid."
                )
            } else {
                _uiState.value = GeneratorState.Error(
                    "Error de conexión con AnkiDroid: ${result.exceptionOrNull()?.message}"
                )
            }
        }
    }

    fun resetToIdle() {
        val model = _selectedModel.value
        if (model != null && llmManager.isModelDownloaded(model)) {
            _uiState.value = GeneratorState.Idle(
                notesInput = _notesInput.value,
                deckName = _deckName.value,
                activeModel = model
            )
        } else {
            _uiState.value = GeneratorState.ModelNotDownloaded(selectedModel = model)
        }
    }

    override fun onCleared() {
        super.onCleared()
        generationJob?.cancel()
        llmManager.close()
    }
}
