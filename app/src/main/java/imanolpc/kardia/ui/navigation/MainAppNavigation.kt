package imanolpc.kardia.ui.navigation

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import imanolpc.kardia.core.database.FlashcardEntity
import imanolpc.kardia.ui.auth.AuthScreen
import imanolpc.kardia.ui.auth.AuthViewModel
import imanolpc.kardia.ui.auth.UserProfileDialog
import imanolpc.kardia.ui.generator.GeneratorScreen
import imanolpc.kardia.ui.generator.GeneratorViewModel
import imanolpc.kardia.ui.library.LibraryScreen
import imanolpc.kardia.ui.library.LibraryViewModel
import imanolpc.kardia.ui.study.DeckDetailScreen
import imanolpc.kardia.ui.study.StudyMode
import imanolpc.kardia.ui.study.StudySessionScreen
import kotlinx.coroutines.launch

enum class MainTab(val title: String, val selectedIcon: ImageVector, val unselectedIcon: ImageVector) {
    GENERATOR("Generador", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    LIBRARY("Mis Mazos", Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark)
}

sealed interface NavDestination {
    object Main : NavDestination
    data class DeckDetail(val deckId: Long) : NavDestination
    data class Study(
        val deckId: Long,
        val deckName: String,
        val cards: List<FlashcardEntity>,
        val studyMode: StudyMode = StudyMode.NORMAL
    ) : NavDestination
}

@Composable
fun MainAppNavigation(
    authViewModel: AuthViewModel = viewModel(),
    generatorViewModel: GeneratorViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
    sharedText: String? = null,
    sharedUri: Uri? = null,
    onSharedContentConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentUser by authViewModel.currentUser.collectAsState()
    var showProfileDialog by remember { mutableStateOf(false) }
    var showAuthScreen by remember { mutableStateOf(false) }
    var accountActionError by remember { mutableStateOf<String?>(null) }

    // Si el usuario inicia sesión exitosamente mientras la pantalla de login está abierta, cerrarla
    LaunchedEffect(currentUser) {
        if (currentUser != null && showAuthScreen) {
            showAuthScreen = false
        }
    }

    // Si se solicita la autenticación opcional
    if (showAuthScreen) {
        AuthScreen(
            viewModel = authViewModel,
            onBack = { showAuthScreen = false },
            modifier = modifier
        )
        return
    }

    val onOpenAccount: () -> Unit = {
        if (currentUser != null) {
            showProfileDialog = true
        } else {
            showAuthScreen = true
        }
    }

    // Navegación principal de la aplicación (disponible tanto en modo invitado como con cuenta)
    var currentTab by remember { mutableStateOf(MainTab.GENERATOR) }
    var currentDestination by remember { mutableStateOf<NavDestination>(NavDestination.Main) }
    val scope = rememberCoroutineScope()

    val selectedDeckWithCards by libraryViewModel.selectedDeck.collectAsState()

    val availableModels by generatorViewModel.availableModels.collectAsState()
    val selectedModel by generatorViewModel.selectedModel.collectAsState()
    val downloadingModelId by generatorViewModel.downloadingModelId.collectAsState()
    val downloadProgress by generatorViewModel.downloadProgress.collectAsState()
    val downloadMessage by generatorViewModel.downloadMessage.collectAsState()
    val cacheSizeBytes by generatorViewModel.cacheSizeBytes.collectAsState()
    val isSettingsOpen by generatorViewModel.isSettingsOpen.collectAsState()

    LaunchedEffect(sharedText, sharedUri) {
        if (sharedText != null || sharedUri != null) {
            currentTab = MainTab.GENERATOR
            currentDestination = NavDestination.Main
            if (sharedText != null) {
                generatorViewModel.handleSharedText(sharedText)
            } else if (sharedUri != null) {
                generatorViewModel.extractTextFromDocument(sharedUri) {}
            }
            onSharedContentConsumed()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (val dest = currentDestination) {
            is NavDestination.Main -> {
                Scaffold(
                    bottomBar = {
                        NavigationBar(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 8.dp
                        ) {
                            MainTab.values().forEach { tab ->
                                val isSelected = currentTab == tab
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.title
                                        )
                                    },
                                    label = { Text(tab.title) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            MainTab.GENERATOR -> {
                                GeneratorScreen(
                                    viewModel = generatorViewModel,
                                    userSession = currentUser,
                                    onOpenProfile = onOpenAccount
                                )
                            }
                            MainTab.LIBRARY -> {
                                LibraryScreen(
                                    viewModel = libraryViewModel,
                                    userSession = currentUser,
                                    onOpenProfile = onOpenAccount,
                                    onOpenSettings = { generatorViewModel.openSettings() },
                                    onOpenDeckDetails = { deckId ->
                                        libraryViewModel.selectDeck(deckId)
                                        currentDestination = NavDestination.DeckDetail(deckId)
                                    },
                                    onStartStudy = { deckId ->
                                        scope.launch {
                                            val deckWithCards = generatorViewModel.deckRepository.getDeckWithCards(deckId)
                                            if (deckWithCards != null && deckWithCards.cards.isNotEmpty()) {
                                                val dueCards = generatorViewModel.deckRepository.getDueCards(deckId)
                                                currentDestination = NavDestination.Study(
                                                    deckId = deckId,
                                                    deckName = deckWithCards.deck.name,
                                                    cards = dueCards
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            is NavDestination.DeckDetail -> {
                DeckDetailScreen(
                    deckWithCards = selectedDeckWithCards,
                    onBack = { currentDestination = NavDestination.Main },
                    onStartStudy = { filteredCards ->
                        selectedDeckWithCards?.let { deckWithCards ->
                            if (filteredCards.isNotEmpty()) {
                                currentDestination = NavDestination.Study(
                                    deckId = deckWithCards.deck.id,
                                    deckName = deckWithCards.deck.name,
                                    cards = filteredCards,
                                    studyMode = StudyMode.NORMAL
                                )
                            }
                        }
                    },
                    onStartExam = { examCards ->
                        selectedDeckWithCards?.let { deckWithCards ->
                            if (examCards.isNotEmpty()) {
                                currentDestination = NavDestination.Study(
                                    deckId = deckWithCards.deck.id,
                                    deckName = deckWithCards.deck.name,
                                    cards = examCards,
                                    studyMode = StudyMode.EXAM
                                )
                            }
                        }
                    },
                    onAddCard = { front, back ->
                        libraryViewModel.addCard(dest.deckId, front, back)
                    },
                    onDeleteCard = { cardId ->
                        libraryViewModel.deleteCard(cardId, dest.deckId)
                    }
                )
            }

            is NavDestination.Study -> {
                StudySessionScreen(
                    deckName = dest.deckName,
                    cards = dest.cards,
                    studyMode = dest.studyMode,
                    onRateCard = { card, rating ->
                        generatorViewModel.deckRepository.processCardReview(card, rating)
                        libraryViewModel.recordStudyReview()
                    },
                    onUpdateCard = { updated ->
                        generatorViewModel.deckRepository.updateCard(updated)
                        libraryViewModel.selectDeck(dest.deckId)
                    },
                    onRestartWithCards = { subset ->
                        currentDestination = NavDestination.Study(
                            deckId = dest.deckId,
                            deckName = dest.deckName,
                            cards = subset,
                            studyMode = StudyMode.NORMAL
                        )
                    },
                    onFinishStudy = {
                        currentDestination = NavDestination.Main
                    }
                )
            }
        }

        // Diálogo global de perfil de usuario
        if (showProfileDialog && currentUser != null) {
            UserProfileDialog(
                user = currentUser!!,
                onSignOut = {
                    showProfileDialog = false
                    authViewModel.signOut()
                },
                onDeleteAccount = {
                    showProfileDialog = false
                    authViewModel.deleteAccount(
                        onError = { msg -> accountActionError = msg }
                    )
                },
                onDismissRequest = { showProfileDialog = false }
            )
        }

        // Diálogo de error en operaciones de cuenta (ej. borrado que requiere re-login reciente)
        accountActionError?.let { errorText ->
            AlertDialog(
                onDismissRequest = { accountActionError = null },
                title = { Text("No se pudo completar la acción") },
                text = { Text(errorText) },
                confirmButton = {
                    TextButton(onClick = { accountActionError = null }) {
                        Text("Entendido")
                    }
                }
            )
        }

        // Diálogo global de configuración de modelos
        if (isSettingsOpen) {
            imanolpc.kardia.ui.settings.ModelSettingsDialog(
                models = availableModels,
                selectedModel = selectedModel,
                downloadingModelId = downloadingModelId,
                downloadProgress = downloadProgress,
                downloadMessage = downloadMessage,
                deviceTotalRamMb = generatorViewModel.deviceTotalRamMb,
                cacheSizeBytes = cacheSizeBytes,
                onClearCache = { generatorViewModel.clearGpuCache() },
                isModelDownloaded = { model -> generatorViewModel.llmManager.isModelDownloaded(model) },
                onSelectModel = { model -> generatorViewModel.selectModel(model) },
                onDownloadModel = { model -> generatorViewModel.downloadModel(model) },
                onDeleteModel = { model -> generatorViewModel.deleteModel(model) },
                onImportLocalFile = { uri, name -> generatorViewModel.importLocalModel(uri, name) },
                onRefreshCatalog = { generatorViewModel.loadCatalogAndCheckModel() },
                onDismissRequest = { generatorViewModel.closeSettings() }
            )
        }
    }
}
