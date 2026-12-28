package imanolpc.kardia

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import imanolpc.kardia.core.database.DeckRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class KardiaUiNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    companion object {
        private const val TEST_DECK_NAME = "__UI_E2E_Mazo__"
    }

    @Test
    fun test01_openModelSettingsSingleDialogAndAuthScreenNavigation() {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithContentDescription("Configuración de modelos")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Abrir Configuración de modelos y confirmar que NO hay diálogo duplicado
        composeRule.onNodeWithContentDescription("Configuración de modelos").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Modelos de IA").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Modelos de IA").assertCountEquals(1)
        composeRule.onAllNodesWithText("Qwen 3.5 0.8B", substring = true).onFirst().assertExists()

        // Cerrar con Aceptar
        composeRule.onNodeWithText("Aceptar").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Modelos de IA").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithText("Modelos de IA").assertCountEquals(0)

        // 2. Navegar a AuthScreen mediante el botón de perfil/login
        composeRule.onNodeWithContentDescription("Iniciar sesión / Perfil").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Continuar sin cuenta (Modo Invitado)")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("100% en local", substring = true).assertExists()

        // Volver omitiendo el login
        composeRule.onNodeWithText("Omitir").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Generador").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun test02_fullCardGenerationUiFlowSaveLibraryAndStudySession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = DeckRepository(context)

        try {
            // Esperar a que termine la carga inicial del catálogo
            composeRule.waitUntil(timeoutMillis = 15_000) {
                composeRule.onAllNodesWithText("Generar Tarjetas de Estudio")
                    .fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText("Configuración del Modelo IA")
                        .fetchSemanticsNodes().isNotEmpty()
            }

            // Si aún no está descargado el modelo por defecto, pulsar Descargar desde la UI
            if (composeRule.onAllNodesWithText("Configuración del Modelo IA").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onAllNodesWithText("Descargar", substring = true)
                    .onFirst()
                    .performScrollTo()
                    .performClick()

                composeRule.waitUntil(timeoutMillis = 180_000) {
                    composeRule.onAllNodesWithText("Generar Tarjetas de Estudio")
                        .fetchSemanticsNodes().isNotEmpty()
                }
            }

            // 1. Escribir nombre del mazo y apuntes reales
            val sampleNotes = "La mitocondria es un orgánulo de doble membrana que produce ATP mediante fosforilación oxidativa en células eucariotas."
            composeRule.onNodeWithTag("deck_name_field").performTextReplacement(TEST_DECK_NAME)
            composeRule.onNodeWithTag("notes_input_field").performTextInput(sampleNotes)

            // 2. Probar persistencia al cambiar entre pestañas (Generador -> Mis Mazos -> Generador)
            composeRule.onNodeWithText("Mis Mazos").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("Biblioteca").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Generador").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTag("notes_input_field").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("notes_input_field").assertTextContains("mitocondria", substring = true)

            // 3. Pulsar "Generar Tarjetas de Estudio" y esperar generación real con LiteRT-LM hasta Borrador
            composeRule.onNodeWithText("Generar Tarjetas de Estudio").performScrollTo().performClick()

            composeRule.waitUntil(timeoutMillis = 180_000) {
                composeRule.onAllNodesWithText("Filtro de Control de Calidad", substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Tarjeta #1").assertExists()

            // 4. Guardar en Biblioteca Kardia
            composeRule.onNodeWithText("Guardar en Biblioteca Kardia").performClick()
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodesWithText("¡Mazo guardado en Kardia!")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Generar otro mazo").performClick()

            // 5. Navegar a Mis Mazos, abrir detalle y entrar a Estudiar
            composeRule.onNodeWithText("Mis Mazos").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(TEST_DECK_NAME).fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onAllNodesWithText(TEST_DECK_NAME).onFirst().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("Simulacro").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Estudiar").performClick()

            // 6. Completar toda la sesión de estudio pulsando Mostrar Respuesta -> Bueno
            var steps = 0
            while (steps < 10) {
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    composeRule.onAllNodesWithText("Mostrar Respuesta").fetchSemanticsNodes().isNotEmpty() ||
                        composeRule.onAllNodesWithText("¡Sesión Completada!").fetchSemanticsNodes().isNotEmpty()
                }
                if (composeRule.onAllNodesWithText("¡Sesión Completada!").fetchSemanticsNodes().isNotEmpty()) {
                    break
                }
                composeRule.onNodeWithText("Mostrar Respuesta").performClick()
                composeRule.waitUntil(timeoutMillis = 5_000) {
                    composeRule.onAllNodesWithText("RESPUESTA").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithText("Bueno").performClick()
                steps++
            }

            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("¡Sesión Completada!").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Volver a Mis Mazos").performClick()

            // 7. Eliminar el mazo de prueba desde el menú UI
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(TEST_DECK_NAME).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithContentDescription("Opciones del mazo").onFirst().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("Eliminar").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Eliminar").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("¿Eliminar mazo?").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithText("Eliminar").onFirst().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(TEST_DECK_NAME).fetchSemanticsNodes().isEmpty()
            }
        } finally {
            runBlocking {
                val decks = repo.getAllDecksWithStats().first()
                decks.filter { it.deck.name == TEST_DECK_NAME }.forEach {
                    repo.deleteDeck(it.deck.id)
                }
            }
        }
    }
}
