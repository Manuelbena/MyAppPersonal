package com.syncro.presentation.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.syncro.domain.model.Budget
import com.syncro.domain.model.BudgetStatus
import com.syncro.domain.model.HomeSavings
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.NextUp
import com.syncro.domain.model.SavingsPeriod
import com.syncro.domain.model.SyncroItem
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigest
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.presentation.home.components.FocusGlance
import com.syncro.presentation.home.components.MailGlance
import com.syncro.presentation.home.components.NextUpGlance
import com.syncro.presentation.home.components.OverdueGlance
import com.syncro.presentation.home.components.WorkoutGlance
import com.syncro.domain.model.WorkoutSummary
import com.syncro.presentation.home.components.overdueDayLabel
import com.syncro.presentation.home.components.QuoteLine
import com.syncro.presentation.home.components.SavingsGlance
import com.syncro.presentation.home.components.balanceText
import com.syncro.presentation.home.components.budgetLine
import com.syncro.presentation.home.components.startsInText
import com.syncro.presentation.savings.formatEuros
import com.syncro.testutil.DAY
import com.syncro.testutil.aTask
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.YearMonth

/**
 * Plan de pruebas de "de un vistazo" en Inicio: las filas finas que sustituyen a las tarjetas
 * (lo próximo, prioridades, correo, ahorros y la frase del día).
 *
 * Riesgos: cuentas atrás que redondean hacia abajo (llegar tarde), un balance negativo mostrado
 * como positivo, "te has pasado −12 €", filas que no llevan a ningún sitio al tocarlas, y que lo
 * que estaba en las tarjetas (las tareas de prioridad, los correos) ya no se pueda ver.
 */
@RunWith(RobolectricTestRunner::class)
class TodayGlanceTest {

    @get:Rule
    val compose = createComposeRule()

    private val now = DAY.atTime(10, 30)
    private val october = SavingsPeriod.of(YearMonth.of(2026, 10))

    // region Textos

    @Test
    fun `la cuenta atras redondea hacia arriba y dice empieza ya al llegar la hora`() {
        assertEquals("en 25 min", startsInText(anEvent(startTime = at("10:55")), now))
        assertEquals("en 1 h 30 min", startsInText(anEvent(startTime = at("12:00")), now))
        assertEquals("en 1 min", startsInText(anEvent(startTime = at("10:31")), now.plusSeconds(20)))
        assertEquals("empieza ya", startsInText(anEvent(startTime = at("10:30")), now))
    }

    @Test
    fun `el balance lleva signo segun el mes vaya bien o mal`() {
        assertEquals("+${formatEuros(123_000)}", balanceText(123_000))
        assertEquals("−${formatEuros(4_590)}", balanceText(-4_590))
    }

    @Test
    fun `un presupuesto justo dice el porcentaje y lo que queda, uno pasado cuanto sobra`() {
        val groceries = Budget(MovementCategory.GROCERIES, 30_000)

        val warning = budgetLine(BudgetStatus(groceries, spentCents = 25_500))
        val exceeded = budgetLine(BudgetStatus(groceries, spentCents = 31_200))

        assertTrue(warning, warning.endsWith("85 % · quedan ${formatEuros(4_500)}"))
        assertTrue(exceeded, exceeded.endsWith("te has pasado ${formatEuros(1_200)}"))
    }

    // endregion

    // region Filas

    @Test
    fun `lo proximo muestra el evento en curso y al tocarlo abre su detalle`() {
        val meeting = anEvent(title = "Reunión", startTime = at("10:00"), endTime = at("11:00"))
        val dentist = anEvent(title = "Dentista", startTime = at("12:00"), endTime = at("13:00"))
        var opened: SyncroItem.Event? = null
        compose.setContent { NextUpGlance(NextUp(meeting, dentist, 0, 0), now = now, onEventClick = { opened = it }) }

        compose.onNodeWithText("Ahora · quedan 30 min").assertIsDisplayed()
        compose.onNodeWithText("Reunión").performClick()

        assertEquals(meeting, opened)
    }

    @Test
    fun `sin evento en curso muestra el siguiente con su cuenta atras y lugar`() {
        val dentist = anEvent(title = "Dentista", startTime = at("12:00"), endTime = at("13:00"), location = "Calle Mayor")
        compose.setContent { NextUpGlance(NextUp(null, dentist, 0, 0), now = now, onEventClick = {}) }

        compose.onNodeWithText("12:00 · en 1 h 30 min · Calle Mayor").assertIsDisplayed()
    }

    @Test
    fun `las prioridades dicen cuantas van y al desplegar se pueden marcar`() {
        val tasks = listOf(aTask(id = "1", title = "Llamar al banco", isCompleted = true), aTask(id = "2", title = "Enviar informe"))
        var toggled: SyncroItem.Task? = null
        compose.setContent { FocusGlance(tasks, isToday = true, onToggle = { toggled = it }, onClick = {}) }

        compose.onNodeWithText("1 de 2 hechas · Enviar informe").assertIsDisplayed()
        compose.onNodeWithText("Prioridades de hoy").performClick()
        compose.onNodeWithText("Llamar al banco").assertIsDisplayed()
        compose.onAllNodesWithText("Enviar informe", substring = false)[0].assertIsDisplayed()
        compose.onNodeWithContentDescription("Marcar como hecha").performClick()

        assertEquals("2", toggled?.id)
    }

    @Test
    fun `el correo resume en una linea y al desplegar cada correo abre la app`() {
        val ana = MailItem("1", "Ana García", "Cena", null, Instant.parse("2026-12-01T07:00:00Z"), MailApp.GMAIL)
        val digest = MailDigest(important = listOf(ana), toKnow = emptyList(), ignoredCount = 3, summary = "1 importante (Ana García) · 3 promos")
        var opened: MailItem? = null
        compose.setContent { MailGlance(MailDigestStatus.READY, digest, onOpenMail = { opened = it }, onFixAccess = {}) }

        compose.onNodeWithText("1 importante (Ana García) · 3 promos").assertIsDisplayed()
        compose.onNodeWithText("Correo").performClick()
        compose.onNodeWithText("3 promociones ignoradas").assertIsDisplayed()
        compose.onNodeWithText("Ana García").performClick()

        assertEquals(ana, opened)
    }

    @Test
    fun `sin acceso a notificaciones el correo lo dice y lleva a activarlo`() {
        var fixed = 0
        compose.setContent { MailGlance(MailDigestStatus.NEEDS_ACCESS, null, onOpenMail = {}, onFixAccess = { fixed++ }) }

        compose.onNodeWithText("Falta el acceso a las notificaciones · Activar").performClick()

        assertEquals(1, fixed)
    }

    @Test
    fun `apagado el correo no se ve`() {
        compose.setContent { MailGlance(MailDigestStatus.DISABLED, null, onOpenMail = {}, onFixAccess = {}) }

        assertEquals(0, compose.onAllNodesWithText("Correo").fetchSemanticsNodes().size)
    }

    @Test
    fun `ahorros muestra el mes, el balance y el presupuesto mas justo, y lleva a Ahorros`() {
        val tight = BudgetStatus(Budget(MovementCategory.GROCERIES, 30_000), spentCents = 25_500)
        var opened = 0
        compose.setContent {
            SavingsGlance(
                HomeSavings(october, incomeCents = 150_000, expenseCents = 27_000, hasMovements = true, tightBudgets = listOf(tight)),
                onOpenSavings = { opened++ }
            )
        }

        compose.onNodeWithText("Ahorros de octubre").assertIsDisplayed()
        compose.onNodeWithText("${balanceText(123_000)} · ${budgetLine(tight)}").performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `ahorros sin movimientos lo dice`() {
        compose.setContent { SavingsGlance(HomeSavings(october, 0, 0, hasMovements = false, tightBudgets = emptyList()), onOpenSavings = {}) }

        compose.onNodeWithText("Aún no has apuntado nada este mes").assertIsDisplayed()
    }

    @Test
    fun `la frase del dia va en una linea y la cruz la oculta`() {
        var closed = 0
        compose.setContent { QuoteLine(quote = "Paso a paso", author = "Anónimo", onClose = { closed++ }) }

        compose.onNodeWithText("«Paso a paso» — Anónimo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ocultar la frase de hoy").performClick()

        assertEquals(1, closed)
    }

    @Test
    fun `las atrasadas dicen cuantas son y pasar a hoy no exige desplegar`() {
        val tasks = listOf(aTask(id = "1", title = "Llamar al banco", date = DAY.minusDays(1)), aTask(id = "2", title = "Enviar informe", date = DAY.minusDays(9)))
        var moved = 0
        compose.setContent { OverdueGlance(tasks, today = DAY, onMoveToToday = { moved++ }, onToggle = {}, onClick = {}) }

        compose.onNodeWithText("2 tareas atrasadas").assertIsDisplayed()
        compose.onNodeWithText("Llamar al banco, Enviar informe").assertIsDisplayed()
        compose.onNodeWithText("Pasar a hoy").performClick()
        assertEquals(1, moved)

        // Al desplegar, cada una con su día
        compose.onNodeWithText("2 tareas atrasadas").performClick()
        compose.onNodeWithText("Ayer").assertIsDisplayed()
    }

    @Test
    fun `el dia de una atrasada es ayer, el dia de la semana o la fecha`() {
        assertEquals("Ayer", overdueDayLabel(DAY.minusDays(1), DAY))
        assertTrue(overdueDayLabel(DAY.minusDays(3), DAY).first().isUpperCase())
        assertEquals(DAY.minusDays(10).dayOfMonth.toString(), overdueDayLabel(DAY.minusDays(10), DAY).substringBefore(' '))
    }

    @Test
    fun `los entrenos dicen la racha, los de la semana y el proximo, y abren ese`() {
        val next = anEvent(title = "Gimnasio", date = DAY.plusDays(1), startTime = at("19:00"), endTime = at("20:00"), categoryText = "Deporte")
        var opened: SyncroItem.Event? = null
        compose.setContent {
            WorkoutGlance(WorkoutSummary(doneThisWeek = 2, plannedThisWeek = 3, streakWeeks = 6, next = next), today = DAY, onOpenEvent = { opened = it })
        }

        compose.onNodeWithText("Entrenos · 🔥 6 semanas seguidas").assertIsDisplayed()
        compose.onNodeWithText("2 de 3 esta semana · Próximo: Gimnasio, mañana 19:00").performClick()

        assertEquals(next, opened)
    }

    @Test
    fun `una racha de una semana aun no se presume`() {
        compose.setContent { WorkoutGlance(WorkoutSummary(1, 1, streakWeeks = 1, next = null), today = DAY, onOpenEvent = {}) }

        compose.onNodeWithText("Entrenos").assertIsDisplayed()
        compose.onNodeWithText("1 de 1 esta semana ✅").assertIsDisplayed()
    }

    // endregion
}
