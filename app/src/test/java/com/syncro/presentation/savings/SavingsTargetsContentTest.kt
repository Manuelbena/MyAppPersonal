package com.syncro.presentation.savings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.SavingsTargetProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Objetivos de ahorro en pantalla: la tarjeta con lo apartado y lo que falta, y la hoja para crearlos.
 * Riesgos: que no se entienda cuánto falta, y guardar un objetivo sin nombre o sin meta.
 */
@RunWith(RobolectricTestRunner::class)
class SavingsTargetsContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val pc = SavingsTarget("pc", "PC nuevo", 120_000, "💻")

    @Test
    fun `la tarjeta enseña lo apartado, lo que falta y al tocar abre el objetivo`() {
        var opened: SavingsTarget? = null
        compose.setContent {
            SavingsTargetsCard(listOf(SavingsTargetProgress(pc, 42_000)), onOpen = { opened = it }, onCreate = {})
        }

        compose.onNodeWithText("35 %").assertIsDisplayed()
        compose.onNodeWithText("${formatEuros(42_000)} de ${formatEuros(120_000)} · faltan ${formatEuros(78_000)}").assertIsDisplayed()
        compose.onNodeWithText("💻 PC nuevo").performClick()

        assertEquals(pc, opened)
    }

    @Test
    fun `conseguido lo celebra`() {
        compose.setContent { SavingsTargetsCard(listOf(SavingsTargetProgress(pc, 120_000)), onOpen = {}, onCreate = {}) }

        compose.onNodeWithText("¡Conseguido! 🎉").assertIsDisplayed()
    }

    @Test
    fun `un objetivo nuevo pide nombre y meta antes de guardar`() {
        var saved: Triple<String, Long, String>? = null
        compose.setContent { SavingsTargetContent(existing = null, onSave = { n, c, e -> saved = Triple(n, c, e) }, onDelete = {}) }

        compose.onNodeWithText("Guardar").assertIsNotEnabled()
        compose.onNodeWithText("¿Para qué ahorras? Ej: PC nuevo").performTextInput("Bici")
        compose.onNodeWithText("Guardar").assertIsNotEnabled()
        assertNull(saved)
        compose.onNodeWithText("Meta").performTextInput("450")
        compose.onNodeWithText("🚲").performClick()
        compose.onNodeWithText("Guardar").performClick()

        assertEquals(Triple("Bici", 45_000L, "🚲"), saved)
    }
}
