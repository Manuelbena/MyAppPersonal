package com.syncro.presentation.maildigest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigestStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Pantalla del resumen del correo. Riesgo principal (política de Google Play): mandar al usuario a
 * los ajustes de acceso a notificaciones sin haberle enseñado antes, bien a la vista, qué se lee.
 */
@RunWith(RobolectricTestRunner::class)
class MailDigestContentTest {

    @get:Rule
    val compose = createComposeRule()

    private var accepted = 0
    private var disabled = 0

    private fun show(status: MailDigestStatus) = compose.setContent {
        MailDigestContent(
            status = status,
            apps = setOf(MailApp.GMAIL),
            onBack = {},
            onAcceptAndEnable = { accepted++ },
            onOpenAccessSettings = {},
            onAppToggle = { _, _ -> },
            onClear = {},
            onDisable = { disabled++ }
        )
    }

    @Test
    fun `apagada muestra el aviso de privacidad junto al boton de activar`() {
        show(MailDigestStatus.DISABLED)

        compose.onNodeWithText("🔒 Antes de activarlo, lo que debes saber").assertIsDisplayed()
        DISCLOSURE_POINTS.forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        assertEquals(0, accepted)

        compose.onNodeWithText("Aceptar y activar").performScrollTo().performClick()
        assertEquals(1, accepted)
    }

    @Test
    fun `el aviso dice que nada sale del movil`() {
        assertTrue(DISCLOSURE_POINTS.any { it.contains("nunca se envía a ningún servidor") })
        assertTrue(DISCLOSURE_POINTS.any { it.contains("48 horas") })
    }

    @Test
    fun `sin acceso lo dice y ofrece activarlo`() {
        show(MailDigestStatus.NEEDS_ACCESS)

        compose.onNodeWithText("⚠️ Falta el acceso a las notificaciones").assertIsDisplayed()
        compose.onNodeWithText("Dar acceso en los ajustes").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `desactivar pide confirmacion antes de borrar`() {
        show(MailDigestStatus.READY)

        compose.onNodeWithText("Desactivar y borrar todo").performScrollTo().performClick()
        assertFalse(disabled > 0)
        compose.onNodeWithText("Desactivar").performClick()
        assertEquals(1, disabled)
    }
}
