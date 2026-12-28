package imanolpc.kardia.ui.study

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import imanolpc.kardia.core.anki.CardType
import imanolpc.kardia.core.database.FlashcardEntity
import imanolpc.kardia.core.database.ReviewRating
import imanolpc.kardia.core.study.AnswerEvaluator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class StudyMode {
    NORMAL,
    EXAM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudySessionScreen(
    deckName: String,
    cards: List<FlashcardEntity>,
    studyMode: StudyMode = StudyMode.NORMAL,
    onRateCard: suspend (FlashcardEntity, ReviewRating) -> Unit,
    onUpdateCard: (suspend (FlashcardEntity) -> Unit)? = null,
    onRestartWithCards: ((List<FlashcardEntity>) -> Unit)? = null,
    onFinishStudy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sessionQueue = remember(cards, studyMode) {
        mutableStateListOf<FlashcardEntity>().apply { addAll(cards) }
    }
    var currentIndex by remember(cards, studyMode) { mutableStateOf(0) }
    var isFlipped by remember(cards, studyMode) { mutableStateOf(false) }
    var reviewedCount by remember(cards, studyMode) { mutableStateOf(0) }
    var correctCount by remember(cards, studyMode) { mutableStateOf(0) }
    var useTypedMode by remember(cards, studyMode) { mutableStateOf(false) }
    var typedInput by remember(currentIndex) { mutableStateOf("") }
    var evalResult by remember(currentIndex) { mutableStateOf<AnswerEvaluator.EvaluationResult?>(null) }
    var selectedOption by remember(currentIndex) { mutableStateOf<String?>(null) }
    var showSourceContext by remember(currentIndex) { mutableStateOf(false) }
    var dragOffsetX by remember(currentIndex) { mutableStateOf(0f) }
    var showEditDialog by remember { mutableStateOf(false) }
    val failedCards = remember(cards, studyMode) { mutableStateListOf<FlashcardEntity>() }
    val scope = rememberCoroutineScope()

    var elapsedSeconds by remember(cards, studyMode) { mutableStateOf(0) }
    val isFinished = currentIndex >= sessionQueue.size

    LaunchedEffect(studyMode, isFinished) {
        if (studyMode == StudyMode.EXAM && !isFinished) {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    fun formatElapsed(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return String.format("%02d:%02d", m, s)
    }

    fun submitRating(card: FlashcardEntity, rating: ReviewRating) {
        scope.launch {
            onRateCard(card, rating)
            reviewedCount++
            if (rating == ReviewRating.AGAIN) {
                if (failedCards.none { it.id == card.id }) {
                    failedCards.add(card)
                }
                if (studyMode == StudyMode.NORMAL) {
                    val insertAt = minOf(currentIndex + 3, sessionQueue.size)
                    sessionQueue.add(insertAt, card)
                }
            } else {
                correctCount++
            }
            isFlipped = false
            dragOffsetX = 0f
            currentIndex++
        }
    }

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "CardFlipAnimation"
    )

    val currentCard = sessionQueue.getOrNull(currentIndex)

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (studyMode == StudyMode.EXAM) "Simulacro: $deckName" else "Estudiando: $deckName",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isFinished && sessionQueue.isNotEmpty()) {
                            Text(
                                text = "Tarjeta ${currentIndex + 1} de ${sessionQueue.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onFinishStudy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Salir del estudio")
                    }
                },
                actions = {
                    if (studyMode == StudyMode.EXAM && !isFinished) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = formatElapsed(elapsedSeconds),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                    if (!isFinished && currentCard != null && onUpdateCard != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Editar tarjeta")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        if (isFinished || currentCard == null) {
            val totalForScore = if (studyMode == StudyMode.EXAM) cards.size.coerceAtLeast(1) else reviewedCount.coerceAtLeast(1)
            val pct = ((correctCount.toFloat() / totalForScore) * 100).roundToInt().coerceIn(0, 100)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = if (studyMode == StudyMode.EXAM) "¡Simulacro Finalizado!" else "¡Sesión Completada!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (studyMode == StudyMode.EXAM) {
                    Text(
                        text = "$correctCount / ${cards.size} aciertos ($pct%)",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tiempo empleado: ${formatElapsed(elapsedSeconds)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Has repasado $reviewedCount tarjetas con éxito. Los intervalos de repetición se han actualizado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (failedCards.isNotEmpty() && onRestartWithCards != null) {
                    FilledTonalButton(
                        onClick = { onRestartWithCards(failedCards.toList()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Repasar solo falladas (${failedCards.size})", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Button(
                    onClick = onFinishStudy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Volver a Mis Mazos")
                }
            }
        } else {
            val cardType = currentCard.parsedCardType()
            val cardOptions = remember(currentCard.id, currentCard.optionsJson) {
                currentCard.parsedOptions()
            }
            val supportsTypedMode = cardType == CardType.QA || cardType == CardType.CLOZE ||
                cardType == CardType.COMPARE || cardType == CardType.BIDIRECTIONAL

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                LinearProgressIndicator(
                    progress = { (currentIndex.toFloat() / sessionQueue.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Metadatos: tipo, tema y selector Voltear/Escribir
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = cardType.shortBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (currentCard.topic.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = currentCard.topic,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (supportsTypedMode) {
                        FilterChip(
                            selected = useTypedMode,
                            onClick = {
                                useTypedMode = !useTypedMode
                                evalResult = null
                                isFlipped = false
                            },
                            label = {
                                Text(
                                    text = if (useTypedMode) "Escribir" else "Voltear",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                when {
                    // 1. TEST (OPCIÓN MÚLTIPLE)
                    cardType == CardType.MCQ && cardOptions.isNotEmpty() -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                            ) {
                                Text(
                                    text = currentCard.front,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp)
                                )
                            }

                            cardOptions.forEachIndexed { idx, opt ->
                                val isSelected = selectedOption == opt
                                val isCorrectOpt = AnswerEvaluator.normalizeText(opt) == AnswerEvaluator.normalizeText(currentCard.back)
                                val bgColor = when {
                                    evalResult == null -> MaterialTheme.colorScheme.surface
                                    isCorrectOpt -> Color(0xFF10B981).copy(alpha = 0.2f)
                                    isSelected -> Color(0xFFEF4444).copy(alpha = 0.2f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                }
                                val borderColor = when {
                                    evalResult == null -> MaterialTheme.colorScheme.outlineVariant
                                    isCorrectOpt -> Color(0xFF10B981)
                                    isSelected -> Color(0xFFEF4444)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = evalResult == null) {
                                            selectedOption = opt
                                            evalResult = AnswerEvaluator.evaluateMcq(opt, currentCard.back)
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = bgColor,
                                    border = BorderStroke(1.5.dp, borderColor)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "${'A' + idx})",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = opt,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (evalResult != null && isCorrectOpt) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981))
                                        } else if (evalResult != null && isSelected) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFEF4444))
                                        }
                                    }
                                }
                            }

                            evalResult?.let { result ->
                                EvaluationFeedbackCard(result = result, expectedAnswer = null)
                                CollapsibleSourceContext(
                                    sourceText = currentCard.sourceContext,
                                    expanded = showSourceContext,
                                    onToggle = { showSourceContext = !showSourceContext }
                                )
                            }
                        }

                        if (evalResult != null) {
                            Button(
                                onClick = { submitRating(currentCard, evalResult!!.suggestedRating) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Siguiente", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 2. VERDADERO / FALSO
                    cardType == CardType.TF -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "VERDADERO O FALSO",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = currentCard.front,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val expectedTrue = AnswerEvaluator.parseExpectedTrueFalse(currentCard.back)
                                Button(
                                    onClick = {
                                        selectedOption = "Verdadero"
                                        evalResult = AnswerEvaluator.evaluateTrueFalse(true, currentCard.back)
                                    },
                                    enabled = evalResult == null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (evalResult != null && expectedTrue == true) Color(0xFF10B981) else Color(0xFF0EA5E9)
                                    )
                                ) {
                                    Text("Verdadero", fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        selectedOption = "Falso"
                                        evalResult = AnswerEvaluator.evaluateTrueFalse(false, currentCard.back)
                                    },
                                    enabled = evalResult == null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (evalResult != null && expectedTrue == false) Color(0xFF10B981) else Color(0xFFEF4444)
                                    )
                                ) {
                                    Text("Falso", fontWeight = FontWeight.Bold)
                                }
                            }

                            evalResult?.let { result ->
                                EvaluationFeedbackCard(result = result, expectedAnswer = currentCard.back)
                                CollapsibleSourceContext(
                                    sourceText = currentCard.sourceContext,
                                    expanded = showSourceContext,
                                    onToggle = { showSourceContext = !showSourceContext }
                                )
                            }
                        }

                        if (evalResult != null) {
                            Button(
                                onClick = { submitRating(currentCard, evalResult!!.suggestedRating) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Siguiente", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 3. MODO RESPUESTA ESCRITA (AUTO-VALIDACIÓN DIFUSA)
                    useTypedMode -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (cardType == CardType.CLOZE) "COMPLETA EL HUECO" else "RESPONDE POR ESCRITO",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = currentCard.front,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = typedInput,
                                onValueChange = { typedInput = it },
                                label = { Text("Tu respuesta") },
                                enabled = evalResult == null,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                maxLines = 3
                            )

                            evalResult?.let { result ->
                                EvaluationFeedbackCard(result = result, expectedAnswer = currentCard.back)
                                CollapsibleSourceContext(
                                    sourceText = currentCard.sourceContext,
                                    expanded = showSourceContext,
                                    onToggle = { showSourceContext = !showSourceContext }
                                )
                            }
                        }

                        if (evalResult == null) {
                            Button(
                                onClick = {
                                    evalResult = AnswerEvaluator.evaluateTypedAnswer(typedInput, currentCard.back)
                                },
                                enabled = typedInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Comprobar", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!evalResult!!.isCorrect) {
                                    OutlinedButton(
                                        onClick = { submitRating(currentCard, ReviewRating.GOOD) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                                    ) {
                                        Text("Era correcta", maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = { submitRating(currentCard, evalResult!!.suggestedRating) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Continuar", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }

                    // 4. MODO TARJETA 3D + SWIPE HORIZONTAL (QA, CLOZE, COMPARE, BIDIRECTIONAL)
                    else -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
                                .pointerInput(currentCard.id, isFlipped) {
                                    if (isFlipped) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                when {
                                                    dragOffsetX > 180f -> submitRating(currentCard, ReviewRating.GOOD)
                                                    dragOffsetX < -180f -> submitRating(currentCard, ReviewRating.AGAIN)
                                                    else -> dragOffsetX = 0f
                                                }
                                            },
                                            onDragCancel = { dragOffsetX = 0f },
                                            onHorizontalDrag = { _, dragAmount ->
                                                dragOffsetX += dragAmount
                                            }
                                        )
                                    }
                                }
                                .graphicsLayer {
                                    rotationY = rotation
                                    cameraDistance = 12f * density
                                }
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { isFlipped = !isFlipped },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isFlipped) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (rotation <= 90f) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.verticalScroll(rememberScrollState())
                                    ) {
                                        Text(
                                            text = if (cardType == CardType.CLOZE) "COMPLETA EL HUECO" else "PREGUNTA",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = currentCard.front,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(24.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.TouchApp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Toca para ver la respuesta",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .graphicsLayer { rotationY = 180f }
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        Text(
                                            text = "RESPUESTA",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        if (cardType == CardType.CLOZE && currentCard.front.contains("_______")) {
                                            val parts = currentCard.front.split("_______", limit = 2)
                                            val highlightText = MaterialTheme.colorScheme.onSurface
                                            val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                            Text(
                                                text = buildAnnotatedString {
                                                    append(parts.getOrElse(0) { "" })
                                                    withStyle(
                                                        SpanStyle(
                                                            color = highlightText,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            background = highlightBg
                                                        )
                                                    ) {
                                                        append(currentCard.back)
                                                    }
                                                    append(parts.getOrElse(1) { "" })
                                                },
                                                style = MaterialTheme.typography.headlineSmall,
                                                textAlign = TextAlign.Center
                                            )
                                        } else {
                                            Text(
                                                text = currentCard.back,
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                ),
                                                textAlign = TextAlign.Center
                                            )
                                        }

                                        if (currentCard.sourceContext.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(16.dp))
                                            CollapsibleSourceContext(
                                                sourceText = currentCard.sourceContext,
                                                expanded = showSourceContext,
                                                onToggle = { showSourceContext = !showSourceContext }
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "Desliza ← Fallé · → Bueno",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (!isFlipped) {
                            Button(
                                onClick = { isFlipped = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Mostrar Respuesta", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val ratingButtonPadding = PaddingValues(horizontal = 2.dp, vertical = 12.dp)

                                Button(
                                    onClick = { submitRating(currentCard, ReviewRating.AGAIN) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ratingButtonPadding,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                                ) {
                                    Text("Fallé", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }

                                Button(
                                    onClick = { submitRating(currentCard, ReviewRating.HARD) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ratingButtonPadding,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                                ) {
                                    Text("Difícil", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }

                                Button(
                                    onClick = { submitRating(currentCard, ReviewRating.GOOD) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ratingButtonPadding,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                ) {
                                    Text("Bueno", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }

                                Button(
                                    onClick = { submitRating(currentCard, ReviewRating.EASY) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = ratingButtonPadding,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                                ) {
                                    Text("Fácil", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && currentCard != null && onUpdateCard != null) {
        var editFront by remember(currentCard.id) { mutableStateOf(currentCard.front) }
        var editBack by remember(currentCard.id) { mutableStateOf(currentCard.back) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edición rápida") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editFront,
                        onValueChange = { editFront = it },
                        label = { Text("Anverso") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4
                    )
                    OutlinedTextField(
                        value = editBack,
                        onValueChange = { editBack = it },
                        label = { Text("Reverso") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = currentCard.copy(front = editFront.trim(), back = editBack.trim())
                        sessionQueue[currentIndex] = updated
                        scope.launch { onUpdateCard(updated) }
                        showEditDialog = false
                    },
                    enabled = editFront.isNotBlank() && editBack.isNotBlank()
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun EvaluationFeedbackCard(
    result: AnswerEvaluator.EvaluationResult,
    expectedAnswer: String?
) {
    val bgColor = when (result.suggestedRating) {
        ReviewRating.GOOD, ReviewRating.EASY -> Color(0xFF10B981).copy(alpha = 0.14f)
        ReviewRating.HARD -> Color(0xFFF59E0B).copy(alpha = 0.16f)
        ReviewRating.AGAIN -> Color(0xFFEF4444).copy(alpha = 0.14f)
    }
    val accentColor = when (result.suggestedRating) {
        ReviewRating.GOOD, ReviewRating.EASY -> Color(0xFF059669)
        ReviewRating.HARD -> Color(0xFFD97706)
        ReviewRating.AGAIN -> Color(0xFFDC2626)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = result.feedback,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            )
            if (!expectedAnswer.isNullOrBlank()) {
                Text(
                    text = "Respuesta esperada: $expectedAnswer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun CollapsibleSourceContext(
    sourceText: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    if (sourceText.isBlank()) return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        TextButton(
            onClick = onToggle,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (expanded) "Ocultar origen" else "Ver origen del texto",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        if (expanded) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = sourceText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}
