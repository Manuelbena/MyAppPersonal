package com.syncro.domain.usecase

import com.syncro.data.assistant.RuleBasedCommandInterpreter
import com.syncro.domain.model.AssistantCommand
import com.syncro.domain.model.CommandUndo
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.SavingsAccount
import com.syncro.domain.model.ArgbColor
import com.syncro.domain.model.AppModules
import com.syncro.domain.model.AppSettings
import com.syncro.testutil.CallLog
import com.syncro.testutil.DAY
import com.syncro.testutil.FakeEventRepository
import com.syncro.testutil.FakeSettingsRepository
import com.syncro.testutil.FakeGoogleSyncRepository
import com.syncro.testutil.FakeMovementRepository
import com.syncro.testutil.FakeNoteRepository
import com.syncro.testutil.FakeRepeatSeriesRepository
import com.syncro.testutil.FakeSavingsAccountRepository
import com.syncro.testutil.FakeTaskRepository
import com.syncro.testutil.aNote
import com.syncro.testutil.aTask
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Plan de pruebas del chat que entiende lo que se escribe.
 *
 * Responsabilidades: proponer sin hacer nada; al confirmar, hacerlo con los casos de uso de siempre
 * (subir a Google, aviso por categoría, la cuenta activa), deshacerlo todo y contestar preguntas sin
 * cambiar nada.
 *
 * Riesgos: guardar algo antes de "Hacerlo", que "Deshacer" deje restos (en Google o en Ahorros),
 * mover tareas hechas o todas las repeticiones de una serie, y que una pregunta escriba algo.
 */
class AssistantCommandUseCasesTest {

    private val log = CallLog()
    private val tasks = FakeTaskRepository(log)
    private val events = FakeEventRepository(log)
    private val google = FakeGoogleSyncRepository(log)
    private val series = FakeRepeatSeriesRepository()
    private val movements = FakeMovementRepository()
    private val accounts = FakeSavingsAccountRepository(movements)
    private val notes = FakeNoteRepository()
    private val settings = FakeSettingsRepository()
    private val clock = Clock.fixed(DAY.atTime(10, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private val generate = GenerateRepeatsUseCase(series, tasks, events, google, clock)
    private val getTasks = GetTasksInRangeUseCase(tasks)
    private val getEvents = GetEventsInRangeUseCase(events)
    private val find = FindMoveTargetsUseCase(getTasks, getEvents)
    private val moveTasks = MoveTasksUseCase(tasks, google)
    private val reschedule = RescheduleEventUseCase(events, google)
    private val interpret = InterpretCommandUseCase(RuleBasedCommandInterpreter())
    private val answer = AnswerQuestionUseCase(getTasks, getEvents, movements, notes, clock)
    private val resolveAccount = ResolveMovementAccountUseCase(accounts)
    private val reply = ReplyToCommandUseCase(find, answer, resolveAccount, settings, clock)
    private val execute = ExecuteCommandUseCase(
        SaveTaskUseCase(tasks, google, series, generate), SaveEventUseCase(events, google, series, generate),
        SaveMovementUseCase(movements), resolveAccount, find, moveTasks, reschedule, clock
    )
    private val undo = UndoCommandUseCase(
        DeleteTaskUseCase(tasks, google, series), DeleteEventUseCase(events, google, series), DeleteMovementUseCase(movements),
        moveTasks, reschedule
    )

    private suspend fun action(text: String) = interpret(text, DAY.atTime(10, 0)).command as AssistantCommand.Action

    @Test
    fun `proponer no guarda nada`() = runTest {
        val proposal = reply(action("mañana dentista a las 5"))

        assertTrue(proposal.needsConfirmation)
        assertEquals("¿Creo el evento «Dentista» mañana de 17:00 a 18:00 (Salud)? Con aviso, como los de Salud.", proposal.text)
        assertTrue(events.events.value.isEmpty())
        assertTrue(log.calls.isEmpty())
    }

    @Test
    fun `al hacerlo se crea el evento con el aviso de su categoria y se sube, y deshacer lo borra`() = runTest {
        val outcome = execute(action("mañana dentista a las 5")).getOrThrow()

        val event = events.events.value.values.single()
        assertEquals("Dentista", event.title)
        assertEquals(DAY.plusDays(1), event.date)
        assertEquals("Salud", event.categoryText)
        assertTrue(event.reminderMinutes != null)
        assertTrue(log.calls.contains("pushEvent(${event.id})"))
        assertEquals(CommandUndo.DeleteEvent(event.id), outcome.undo)

        undo(outcome.undo!!)

        assertNull(events.getEventById(event.id))
    }

    @Test
    fun `un gasto va a la cuenta activa y deshacer lo quita de Ahorros`() = runTest {
        val outcome = execute(action("gasté 12,50 en el súper")).getOrThrow()

        val movement = movements.movements.value.values.single()
        assertEquals(1250L, movement.amountCents)
        assertEquals(MovementCategory.GROCERIES, movement.category)
        assertEquals("✅ Apuntado en Ahorros: 12,50 € en Supermercado.", outcome.text.replace(' ', ' '))

        undo(outcome.undo!!)

        assertTrue(movements.movements.value.isEmpty())
    }

    @Test
    fun `con Ahorros apagado no se propone apuntar un gasto ni se habla de dinero`() = runTest {
        settings.current.value = AppSettings(modules = AppModules(savings = false))

        val expense = reply(action("gasté 12,50 en el súper"))
        val question = reply(interpret("¿cuánto gasté en ocio en octubre?", DAY.atTime(10, 0)).command)

        assertFalse(expense.needsConfirmation)
        assertTrue(expense.text.contains("Ahorros apagado"))
        assertTrue(question.text.contains("Ahorros apagado"))
        // Lo demás sigue funcionando
        assertTrue(reply(action("mañana dentista a las 5")).needsConfirmation)
    }

    @Test
    fun `una tarea se apunta para su dia y deshacer la borra`() = runTest {
        val outcome = execute(action("Comprar pilas el viernes")).getOrThrow()

        val task = tasks.tasks.value.values.single()
        assertEquals(LocalDate.of(2026, 10, 2), task.date)
        undo(outcome.undo!!)
        assertNull(tasks.getTaskById(task.id))
    }

    @Test
    fun `mover pasa lo pendiente que encaja, solo la proxima repeticion, y deshacer lo devuelve`() = runTest {
        tasks.insertTask(aTask(id = "banco", title = "Ir al banco", date = DAY))
        tasks.insertTask(aTask(id = "hecha", title = "Banco: papeles", date = DAY, isCompleted = true))
        events.insertEvent(anEvent(id = "e1", title = "Cita banco", date = DAY.plusDays(1), startTime = at("09:00"), endTime = at("09:30")).copy(seriesId = "s"))
        events.insertEvent(anEvent(id = "e2", title = "Cita banco", date = DAY.plusDays(8), startTime = at("09:00"), endTime = at("09:30")).copy(seriesId = "s"))
        val command = action("pasa lo del banco al jueves")
        val thursday = LocalDate.of(2026, 10, 1)

        assertTrue(reply(command).text.startsWith("¿Paso a el jueves 1 de octubre?") || reply(command).text.contains("Ir al banco"))
        val outcome = execute(command).getOrThrow()

        assertEquals(thursday, tasks.tasks.value.getValue("banco").date)
        assertEquals(DAY, tasks.tasks.value.getValue("hecha").date)
        assertEquals(thursday, events.getEventById("e1")!!.date)
        assertEquals(DAY.plusDays(8), events.getEventById("e2")!!.date)

        undo(outcome.undo!!)

        assertEquals(DAY, tasks.tasks.value.getValue("banco").date)
        assertEquals(DAY.plusDays(1), events.getEventById("e1")!!.date)
        assertEquals(at("09:00"), events.getEventById("e1")!!.startTime)
    }

    @Test
    fun `mover algo que no existe no propone nada`() = runTest {
        val proposal = reply(action("pasa lo del notario al jueves"))

        assertFalse(proposal.needsConfirmation)
        assertTrue(proposal.text.startsWith("No encuentro nada pendiente que se llame «notario»"))
    }

    @Test
    fun `las preguntas se contestan sin cambiar nada`() = runTest {
        notes.insertNote(aNote(id = "n", title = "Piso", content = "Llamar a la agencia del piso de Ruzafa el lunes"))
        log.calls.clear()

        val notesReply = reply(interpret("¿Qué apunté sobre el piso?", DAY.atTime(10, 0)).command)
        val unknown = reply(interpret("¿Qué tiempo hace?", DAY.atTime(10, 0)).command)

        assertTrue(notesReply.text.startsWith("Tienes 1 nota sobre «piso»:"))
        assertFalse(notesReply.needsConfirmation)
        assertTrue(unknown.text.startsWith("No lo he entendido"))
        assertTrue(log.calls.isEmpty())
    }

    @Test
    fun `un gasto que nombra una cuenta va a esa cuenta y la nota queda sin ella`() = runTest {
        accounts.saveAccount(SavingsAccount("conjunta", "Conjunta", ArgbColor(0xFF6366F1)))
        val command = action("gasté 50 € en el súper en la conjunta")

        val proposal = reply(command).text.replace(' ', ' ')
        execute(command).getOrThrow()

        assertEquals("¿Apunto un gasto de 50,00 € en Supermercado · Súper · cuenta «Conjunta», hoy?", proposal)
        val movement = movements.movements.value.values.single()
        assertEquals("conjunta", movement.accountId)
        assertEquals("Súper", movement.note)
        assertEquals(MovementCategory.GROCERIES, movement.category)
    }

    @Test
    fun `sin nombrar cuenta va a la activa y con varias cuentas la propuesta dice cual`() = runTest {
        accounts.saveAccount(SavingsAccount("viajes", "Viajes", ArgbColor(0xFF6366F1)))

        val proposal = reply(action("gasté 20 en gasolina")).text

        assertTrue(proposal.endsWith("cuenta «Principal», hoy?"))
    }
}
