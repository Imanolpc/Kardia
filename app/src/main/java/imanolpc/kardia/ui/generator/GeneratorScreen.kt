package imanolpc.kardia.ui.generator

import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import imanolpc.kardia.core.ai.AIModelInfo
import imanolpc.kardia.core.anki.DraftCard
import imanolpc.kardia.core.auth.UserSession
import imanolpc.kardia.core.util.ShareHelper
import imanolpc.kardia.ui.ads.BannerAdView
import imanolpc.kardia.ui.draft.FlashcardDraftEditorScreen

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun GeneratorScreen(
    viewModel: GeneratorViewModel,
    userSession: UserSession? = null,
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val isAnkiDroidAvailable = remember { viewModel.isAnkiDroidAvailable() }

    val selectedModel by viewModel.selectedModel.collectAsState()
    val notesInput by viewModel.notesInput.collectAsState()
    val deckNameInput by viewModel.deckName.collectAsState()

    var pendingAnkiImport by remember { mutableStateOf<Pair<String, List<DraftCard>>?>(null) }
    val ankiPermission = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
    val ankiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingAnkiImport
        pendingAnkiImport = null
        if (granted && pending != null) {
            viewModel.importToAnkiDroid(pending.first, pending.second)
        } else if (!granted) {
            Toast.makeText(
                context,
                "Se necesita el permiso de base de datos de AnkiDroid. También puedes usar 'Exportar .apkg'.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedContent(
            targetState = uiState,
            contentKey = { state -> state::class },
            transitionSpec = {
                fadeIn() togetherWith fadeOut()
            },
            label = "StateTransition"
        ) { state ->
            when (state) {
                is GeneratorState.ModelNotDownloaded -> {
                    ModelDownloadLayout(
                        state = state,
                        selectedModel = selectedModel,
                        userSession = userSession,
                        onOpenProfile = onOpenProfile,
                        onDownloadClick = { model -> viewModel.downloadModel(model) },
                        onOpenSettings = { viewModel.openSettings() }
                    )
                }
                is GeneratorState.Idle -> {
                    IdleGeneratorLayout(
                        state = state,
                        notesText = notesInput,
                        deckName = deckNameInput,
                        activeModel = selectedModel,
                        userSession = userSession,
                        onOpenProfile = onOpenProfile,
                        onOpenSettings = { viewModel.openSettings() },
                        onNotesChanged = { viewModel.onNotesChanged(it) },
                        onDeckNameChanged = { viewModel.onDeckNameChanged(it) },
                        onGenerateClick = { notes, deckName ->
                            viewModel.generateFlashcards(notes, deckName)
                        },
                        onDocumentSelected = { uri, onCompleted ->
                            viewModel.extractTextFromDocument(uri, onCompleted)
                        }
                    )
                }
                is GeneratorState.Generating -> {
                    GeneratingLayout(
                        state = state,
                        onCancelClick = { viewModel.cancelGeneration() }
                    )
                }
                is GeneratorState.Drafting -> {
                    FlashcardDraftEditorScreen(
                        deckName = state.deckName,
                        drafts = state.drafts,
                        warningMessage = state.warningMessage,
                        isAnkiDroidAvailable = isAnkiDroidAvailable,
                        onSaveToKardia = { finalDrafts ->
                            viewModel.saveToKardia(state.deckName, finalDrafts)
                        },
                        onSaveToCollection = { finalDrafts ->
                            viewModel.exportToApkg(state.deckName, finalDrafts)
                        },
                        onImportToAnkiDroid = { finalDrafts ->
                            val hasPerm = ContextCompat.checkSelfPermission(context, ankiPermission) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                viewModel.importToAnkiDroid(state.deckName, finalDrafts)
                            } else {
                                pendingAnkiImport = state.deckName to finalDrafts
                                ankiPermissionLauncher.launch(ankiPermission)
                            }
                        },
                        onBack = { viewModel.resetToIdle() }
                    )
                }
                is GeneratorState.Success -> {
                    SuccessLayout(
                        state = state,
                        onShareFile = { file ->
                            ShareHelper.shareApkgFile(context, file).onFailure {
                                Toast.makeText(context, "No se pudo compartir: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onNewDeckClick = { viewModel.resetToIdle() }
                    )
                }
                is GeneratorState.Error -> {
                    ErrorLayout(
                        state = state,
                        onRetryClick = { viewModel.resetToIdle() }
                    )
                }
            }
        }
    }
}

/**
 * 1. PANTALLA DE DESCARGA OTA (Modelo no disponible)
 */
@Composable
fun ModelDownloadLayout(
    state: GeneratorState.ModelNotDownloaded,
    selectedModel: AIModelInfo?,
    userSession: UserSession? = null,
    onOpenProfile: () -> Unit = {},
    onDownloadClick: (AIModelInfo) -> Unit,
    onOpenSettings: () -> Unit
) {
    val targetModel = state.selectedModel ?: selectedModel ?: AIModelInfo.DEFAULT_CATALOG.first()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (userSession != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { onOpenProfile() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = userSession.initials,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
            } else {
                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = "Iniciar sesión / Perfil",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Configuración de modelos",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Icon(
            imageVector = Icons.Default.CloudDownload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Configuración del Modelo IA",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = "Kardia procesa tus notas de forma 100% local y privada sin servidores externos. Elige o descarga el modelo que prefieras.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Tarjeta del modelo a descargar
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
            ),
            border = androidx.compose.foundation.BorderStroke(
                width = 1.5.dp,
                color = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = targetModel.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        )
                    ) {
                        Text(
                            text = targetModel.formattedSize,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = targetModel.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "RAM recomendada: ${targetModel.recommendedRamMb} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(onClick = onOpenSettings) {
            Icon(imageVector = Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Ver todos los modelos disponibles / Importar archivo")
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (state.isDownloading) {
            LinearProgressIndicator(
                progress = { state.downloadProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = state.downloadMessage,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        } else {
            val shortName = targetModel.name.split(" (").firstOrNull() ?: targetModel.name
            Button(
                onClick = { onDownloadClick(targetModel) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Descargar $shortName (${targetModel.formattedSize})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        state.errorMessage?.let { error ->
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 2. PANTALLA PRINCIPAL DE ENTRADA (Mazo e inputs de apuntes)
 */
@Composable
fun IdleGeneratorLayout(
    state: GeneratorState.Idle,
    notesText: String,
    deckName: String,
    activeModel: AIModelInfo?,
    userSession: UserSession? = null,
    onOpenProfile: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onNotesChanged: (String) -> Unit,
    onDeckNameChanged: (String) -> Unit,
    onGenerateClick: (String, String) -> Unit,
    onDocumentSelected: (Uri, () -> Unit) -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            // Header con Brand y Botón de Ajustes de Modelos
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Kardia AI",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            brush = Brush.horizontalGradient(
                                colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                            )
                        )
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (userSession != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onOpenProfile() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = userSession.initials,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    } else {
                        IconButton(
                            onClick = onOpenProfile,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Iniciar sesión / Perfil",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Configuración de modelos",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Chip indicador del modelo activo y optimización de memoria
            if (activeModel != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenSettings() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeModel.name,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Text(
                            text = "Cambiar ⚙️",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            OutlinedTextField(
                value = deckName,
                onValueChange = onDeckNameChanged,
                label = { Text("Nombre del Mazo") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("deck_name_field"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            var isParsing by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Apuntes / Material de estudio",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                val fileLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    uri?.let {
                        isParsing = true
                        onDocumentSelected(it) {
                            isParsing = false
                        }
                    }
                }

                TextButton(
                    onClick = { fileLauncher.launch(arrayOf("application/pdf", "text/plain")) },
                    enabled = !isParsing
                ) {
                    if (isParsing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Leyendo...", style = MaterialTheme.typography.labelSmall)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cargar PDF / TXT", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = notesText,
                onValueChange = onNotesChanged,
                placeholder = { Text("Pega tus apuntes aquí o carga un archivo PDF/TXT...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .testTag("notes_input_field"),
                shape = RoundedCornerShape(12.dp),
                maxLines = 15,
                trailingIcon = {
                    if (notesText.isNotEmpty()) {
                        IconButton(onClick = { onNotesChanged("") }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Limpiar texto",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )

            state.errorMessage?.let { error ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        ) {
            Button(
                onClick = { onGenerateClick(notesText, deckName) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generar Tarjetas de Estudio", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/**
 * 3. PANTALLA DE CARGA REACTIVA Y PREVENCIÓN LMK
 */
@Composable
fun GeneratingLayout(
    state: GeneratorState.Generating,
    onCancelClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Generando Tarjetas con IA",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = state.subtaskDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            state.warningMessage?.let { warning ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = warning,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            TextButton(onClick = onCancelClick) {
                Text("Cancelar generación", color = MaterialTheme.colorScheme.error)
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFFFFF9C4)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Row(modifier = Modifier.padding(16.dp)) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Alerta de Hardware",
                    tint = Color(0xFFF57C00),
                    modifier = Modifier
                        .size(36.dp)
                        .padding(end = 8.dp)
                )
                Column {
                    Text(
                        text = "¡IMPORTANTE! No salgas de Kardia",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFD84315)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "El modelo está procesando de forma 100% local en tu memoria. Una vez termine la generación, la memoria RAM se liberará automáticamente al 100%.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.DarkGray,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        // Publicidad AdMob exclusiva durante la ejecución del análisis de la IA
        BannerAdView(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )
    }
}

/**
 * 4. PANTALLA DE ÉXITO
 */
@Composable
fun SuccessLayout(
    state: GeneratorState.Success,
    onShareFile: (java.io.File) -> Unit = {},
    onNewDeckClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(80.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = state.message,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = state.detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        state.exportedFile?.let { file ->
            Button(
                onClick = { onShareFile(file) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compartir / Abrir en Anki")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        OutlinedButton(
            onClick = onNewDeckClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Generar otro mazo")
        }
    }
}

/**
 * 5. PANTALLA DE ERROR
 */
@Composable
fun ErrorLayout(
    state: GeneratorState.Error,
    onRetryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(80.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Ha ocurrido un error",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = state.message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onRetryClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Volver a intentar")
        }
    }
}
