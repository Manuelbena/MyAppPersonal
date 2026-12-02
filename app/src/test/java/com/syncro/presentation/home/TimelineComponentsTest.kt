package com.syncro.presentation.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onParent
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.Subtask
import com.syncro.domain.model.DayWindow
import com.syncro.presentation.home.components.DayTimeline
import com.syncro.presentation.home.components.EventCard
import com.syncro.presentation.home.components.NowIndicator
import com.syncro.presentation.home.components.QuickTaskContent
import com.syncro.presentation.home.components.DayTasks
import com.syncro.presentation.home.components.FreeGapRow
import com.syncro.domain.model.FreeGap
import com.syncro.presentation.home.components.TaskRow
import com.syncro.testutil.DAY
import com.syncro.testutil.aTask
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import org.junit.Assert.assertEquals
import com.syncro.domain.model.SyncroItem
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalTime

/** Cómo se ven las horas en el timeline y el formulario de tarea rápida. */
@RunWith(RobolectricTestRunner::class)
class TimelineComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `una tarea de todo el dia muestra Todo el dia en lugar de 00-00`() {
        compose.setContent { TaskRow(task = aTask(title = "Tomar creatina", time = at("00:00")), onToggle = {}, onClick = {}) }

        compose.onNodeWithText("Todo el").assertIsDisplayed()
        compose.onNodeWithText("00:00").assertDoesNotExist()
    }

    @Test
    fun `una tarea con hora muestra su hora`() {
        compose.setContent { TaskRow(task = aTask(title = "Gimnasio", time = at("18:30")), onToggle = {}, onClick = {}) }

        compose.onNodeWithText("18:30").assertIsDisplayed()
    }

    @Test
    fun `un evento que termina al dia siguiente lo indica debajo de la hora`() {
        compose.setContent {
            EventCard(
                event = anEvent(title = "Cena", date = DAY, endDate = DAY.plusDays(1), startTime = at("21:30"), endTime = at("01:00")),
                onSubtaskToggle = {}
            )
        }

        compose.onNodeWithText("01:00").assertIsDisplayed()
        compose.onNodeWithText("+1 día").assertIsDisplayed()
    }

    @Test
    fun `la tarjeta de evento resume las subtareas y se pueden marcar sin abrir el detalle`() {
        var opened = false
        val toggled = mutableListOf<String>()
        compose.setContent {
            EventCard(
                event = anEvent(
                    title = "Mudanza",
                    subtasks = listOf(Subtask("Cajas", isCompleted = true), Subtask("Furgoneta", isCompleted = false))
                ),
                onSubtaskToggle = { toggled += it },
                onClick = { opened = true }
            )
        }

        compose.onNodeWithText("1/2").assertIsDisplayed()
        compose.onNodeWithText("Furgoneta").assertDoesNotExist()

        compose.onNodeWithText("1/2").performClick()
        compose.onNodeWithText("Furgoneta").performClick()
        assertEquals(listOf("Furgoneta"), toggled)
        assertEquals(false, opened)
    }

    // Material pide al menos 48 dp para todo lo que se pulsa; el círculo se ve de 26 dp
    @Test
    fun `completar y las subtareas tienen el area tactil minima de Material`() {
        compose.setContent {
            Column {
                EventCard(event = anEvent(subtasks = listOf(Subtask("Cajas", isCompleted = false))), onSubtaskToggle = {})
                TaskRow(task = aTask(), onToggle = {}, onClick = {})
            }
        }

        compose.onNodeWithContentDescription("Completar evento").assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        compose.onNodeWithContentDescription("Completar").assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        compose.onNodeWithContentDescription("Ver subtareas").performClick()
        compose.onNodeWithText("Cajas").onParent().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `un evento en curso dice cuanto le queda`() {
        compose.setContent {
            EventCard(
                event = anEvent(title = "Comida", startTime = at("12:00"), endTime = at("13:30")),
                onSubtaskToggle = {},
                now = DAY.atTime(13, 5)
            )
        }

        compose.onNodeWithText("En curso · quedan 25 min").assertIsDisplayed()
    }

    @Test
    fun `la linea Ahora muestra la hora actual`() {
        compose.setContent { NowIndicator(now = DAY.atTime(12, 25)) }

        compose.onNodeWithContentDescription("Ahora, 12:25").assertIsDisplayed()
    }

    @Test
    fun `tocar la tarjeta de evento abre el detalle`() {
        var opened = false
        compose.setContent {
            EventCard(event = anEvent(title = "Mudanza", description = null), onSubtaskToggle = {}, onClick = { opened = true })
        }

        compose.onNodeWithText("Mudanza").performClick()
        assertEquals(true, opened)
    }

    @Test
    fun `la tarea nueva solo pide el dia, y Manana lo cambia`() {
        var saved: Pair<String, LocalDate>? = null
        compose.setContent {
            QuickTaskContent(initialDate = DAY, today = DAY, onSave = { title, _, date -> saved = title to date })
        }

        compose.onNodeWithText("¿Qué tienes que hacer?").performTextInput("Tomar creatina")
        compose.onNodeWithText("Mañana").performClick()
        compose.onNodeWithText("Guardar").performClick()

        assertEquals("Tomar creatina" to DAY.plusDays(1), saved)
    }

    @Test
    fun `la tarea nueva no se puede guardar sin titulo`() {
        compose.setContent { QuickTaskContent(initialDate = DAY, today = DAY, onSave = { _, _, _ -> }) }

        compose.onNodeWithText("Guardar").assertIsNotEnabled()
    }

    @Test
    fun `las tareas ponen las pendientes primero y recogen las hechas, que se pueden desmarcar`() {
        var toggled: SyncroItem.Task? = null
        var opened: SyncroItem.Task? = null
        compose.setContent {
            DayTasks(
                tasks = listOf(aTask(id = "1", title = "Hecha", isCompleted = true), aTask(id = "2", title = "Pendiente")),
                onToggle = { toggled = it },
                onClick = { opened = it }
            )
        }

        compose.onNodeWithText("Tareas").assertIsDisplayed()
        compose.onNodeWithText("1 de 2").assertIsDisplayed()
        // Las hechas no estorban: recogidas hasta que se despliegan, y debajo de las pendientes
        compose.onNodeWithText("Hecha").assertDoesNotExist()
        compose.onNodeWithText("Hechas (1)").performClick()
        val pendingTop = compose.onNodeWithText("Pendiente").fetchSemanticsNode().boundsInRoot.top
        val doneTop = compose.onNodeWithText("Hecha").fetchSemanticsNode().boundsInRoot.top
        assertTrue(pendingTop < doneTop)

        compose.onNodeWithContentDescription("Marcar como pendiente").performClick()
        assertEquals("1", toggled?.id)
        compose.onNodeWithText("Pendiente").performClick()
        assertEquals("2", opened?.id)
    }

    @Test
    fun `con todo hecho lo celebra y enseña la racha`() {
        compose.setContent {
            DayTasks(tasks = listOf(aTask(title = "Hecha", isCompleted = true)), onToggle = {}, onClick = {}, streak = 3)
        }

        compose.onNodeWithText("¡Todo hecho! 🎉").assertIsDisplayed()
        compose.onNodeWithText("🔥 3 días").assertIsDisplayed()
    }

    @Test
    fun `los habitos de cuidado van aparte en Cuidarme, despues de las demas`() {
        compose.setContent {
            DayTasks(
                tasks = listOf(
                    aTask(id = "1", title = "Beber 2 L de agua"),
                    aTask(id = "2", title = "Llamar al banco"),
                    aTask(id = "3", title = "Estirar 10 min", isCompleted = true)
                ),
                onToggle = {},
                onClick = {}
            )
        }

        compose.onNodeWithText("🌿 Cuidarme").assertIsDisplayed()
        compose.onNodeWithText("1 de 2").assertIsDisplayed()
        val bank = compose.onNodeWithText("Llamar al banco").fetchSemanticsNode().boundsInRoot.top
        val selfCare = compose.onNodeWithText("🌿 Cuidarme").fetchSemanticsNode().boundsInRoot.top
        val water = compose.onNodeWithText("Beber 2 L de agua").fetchSemanticsNode().boundsInRoot.top
        assertTrue(bank < selfCare && selfCare < water)
    }

    @Test
    fun `un hueco libre propone entrenar solo si se le pasa y si da tiempo`() {
        var trained = 0
        compose.setContent {
            Column {
                FreeGapRow(FreeGap(at("17:00"), at("18:30")), onWorkout = { trained++ }) {}
            }
        }

        compose.onNodeWithText("🏋️ Entrenar").performClick()
        assertEquals(1, trained)
    }

    @Test
    fun `añadir tarea desde la lista guarda con intro y deja el campo para otra`() {
        val added = mutableListOf<String>()
        compose.setContent {
            DayTasks(tasks = emptyList(), onToggle = {}, onClick = {}, onAddTask = { added += it })
        }

        compose.onNodeWithText("Ninguna por ahora").assertIsDisplayed()
        compose.onNodeWithText("Añadir tarea").performClick()
        compose.onNodeWithText("¿Qué tienes que hacer?").performTextInput("  Comprar pilas ")
        compose.onNodeWithText("  Comprar pilas ").performImeAction()
        // Listo para la siguiente sin volver a tocar
        compose.onNodeWithText("¿Qué tienes que hacer?").assertIsDisplayed()

        assertEquals(listOf("Comprar pilas"), added)
    }

    @Test
    fun `el timeline va del inicio al fin del dia con la linea Ahora dentro del evento en curso`() {
        compose.setContent {
            DayTimeline(
                events = listOf(anEvent(title = "Reunión", startTime = at("10:00"), endTime = at("12:00"))),
                day = DAY,
                now = DAY.atTime(11, 0),
                window = DayWindow(at("09:00"), at("21:00")),
                gaps = emptyMap(),
                onAddInGap = {},
                onSubtaskToggle = { _, _ -> },
                onToggleEvent = {},
                onEventClick = {}
            )
        }

        val start = compose.onNodeWithText("Empieza tu día").fetchSemanticsNode().boundsInRoot
        val end = compose.onNodeWithText("Termina tu día").fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithText("Reunión").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("21:00").assertIsDisplayed()
        assertTrue(start.bottom <= card.top && card.bottom <= end.top)
        // La línea "Ahora" va por encima de la tarjeta, no en una fila aparte
        val nowLine = compose.onNodeWithContentDescription("Ahora, 11:00").fetchSemanticsNode().boundsInRoot
        assertTrue(nowLine.center.y > start.bottom && nowLine.center.y < end.top)
    }

    @Test
    fun `mirando otro dia no hay linea Ahora`() {
        compose.setContent {
            DayTimeline(
                events = listOf(anEvent(startTime = at("10:00"), endTime = at("12:00"))),
                day = DAY.plusDays(1),
                now = DAY.atTime(11, 0),
                window = DayWindow(at("09:00"), at("21:00")),
                gaps = emptyMap(),
                onAddInGap = {},
                onSubtaskToggle = { _, _ -> },
                onToggleEvent = {},
                onEventClick = {}
            )
        }

        compose.onNodeWithContentDescription("Ahora, 11:00").assertDoesNotExist()
    }

    // region Atajos: deslizar y arrastrar

    private fun showTasks(onToggle: (SyncroItem.Task) -> Unit = {}, onDelete: (SyncroItem.Task) -> Unit = {}) {
        compose.setContent {
            DayTasks(
                tasks = listOf(aTask(id = "t1", title = "Llamar al banco", date = DAY)),
                onToggle = onToggle,
                onClick = {},
                onDelete = onDelete
            )
        }
    }

    @Test
    fun `deslizar una tarea a la derecha la borra`() {
        var deleted: SyncroItem.Task? = null
        showTasks(onDelete = { deleted = it })

        compose.onNodeWithText("Llamar al banco").performTouchInput { swipeRight() }
        compose.mainClock.advanceTimeBy(500)

        assertEquals("t1", deleted?.id)
    }

    @Test
    fun `deslizar una tarea a la izquierda la marca y deslizar poco no hace nada`() {
        var toggled = 0
        var deleted = false
        showTasks(onToggle = { toggled++ }, onDelete = { deleted = true })

        compose.onNodeWithText("Llamar al banco").performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Llamar al banco").performTouchInput { swipeRight(startX = centerX, endX = centerX + 40f) }
        compose.mainClock.advanceTimeBy(500)

        assertEquals(1, toggled)
        assertTrue(!deleted)
    }

    @Test
    fun `mantener pulsado un evento y arrastrarlo hacia abajo lo pasa mas tarde`() {
        var moved: Pair<String, LocalTime>? = null
        compose.setContent {
            DayTimeline(
                events = listOf(
                    anEvent(id = "a", title = "Reunión", startTime = at("10:00"), endTime = at("11:00")),
                    anEvent(id = "b", title = "Comida", startTime = at("14:00"), endTime = at("15:00"))
                ),
                day = DAY,
                now = DAY.atTime(8, 0),
                window = DayWindow(at("09:00"), at("21:00")),
                gaps = emptyMap(),
                onAddInGap = {},
                onSubtaskToggle = { _, _ -> },
                onToggleEvent = {},
                onEventClick = {},
                onMoveEvent = { event, start -> moved = event.id to start }
            )
        }
        val meal = compose.onNodeWithText("Comida").fetchSemanticsNode().boundsInRoot
        val meeting = compose.onNodeWithText("Reunión").fetchSemanticsNode().boundsInRoot

        compose.onNodeWithText("Reunión").performTouchInput {
            down(center)
            advanceEventTime(1_000)
            // Hasta la altura de la comida (y un poco más): pasa a esa hora o después
            moveBy(androidx.compose.ui.geometry.Offset(0f, meal.top - meeting.top + 10f))
            up()
        }

        assertEquals("a", moved?.first)
        assertTrue("Movida a ${moved?.second}", !moved!!.second.isBefore(at("14:00")))
    }

    // endregion

    // Al deslizar un evento solo se mueve la tarjeta: la hora y la línea del tiempo se quedan quietas
    @Test
    fun `deslizar un evento mueve la tarjeta pero no la hora de la linea del tiempo`() {
        compose.setContent {
            DayTimeline(
                events = listOf(anEvent(title = "Reunión", startTime = at("10:00"), endTime = at("11:00"))),
                day = DAY,
                now = DAY.atTime(8, 0),
                window = DayWindow(at("09:00"), at("21:00")),
                gaps = emptyMap(),
                onAddInGap = {},
                onSubtaskToggle = { _, _ -> },
                onToggleEvent = {},
                onEventClick = {},
                onDeleteEvent = {}
            )
        }
        val timeBefore = compose.onNodeWithText("10:00").fetchSemanticsNode().boundsInRoot
        val cardBefore = compose.onNodeWithText("Reunión").fetchSemanticsNode().boundsInRoot

        compose.onNodeWithText("Reunión").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(60f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(60f, 0f))
        }

        assertEquals(timeBefore, compose.onNodeWithText("10:00").fetchSemanticsNode().boundsInRoot)
        assertTrue(compose.onNodeWithText("Reunión").fetchSemanticsNode().boundsInRoot.left > cardBefore.left)
        compose.onNodeWithText("Reunión").performTouchInput { up() }
    }
}
