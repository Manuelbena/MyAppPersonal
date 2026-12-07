package com.syncro.domain.usecase

import com.syncro.domain.model.ArgbColor
import com.syncro.domain.model.BlankTitleException
import com.syncro.domain.model.EventGuest
import com.syncro.domain.model.GuestResponse
import com.syncro.domain.model.InvalidGuestEmailException
import com.syncro.domain.model.InvalidEventTimeRangeException
import com.syncro.domain.model.Priority
import com.syncro.domain.model.Subtask
import com.syncro.testutil.CallLog
import com.syncro.testutil.DAY
import com.syncro.testutil.at
import com.syncro.testutil.FakeEventRepository
import com.syncro.testutil.FakeGoogleSyncRepository
import com.syncro.testutil.FakeRepeatSeriesRepository
import com.syncro.testutil.FakeTaskRepository
import java.time.Clock
import java.time.ZoneOffset
import com.syncro.testutil.anEvent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Plan de pruebas de [SaveEventUseCase]
 *
 * Reglas de negocio: título obligatorio, fin no anterior al inicio, id asignado por el dominio,
 * al editar se conserva lo que el formulario no gestiona (remoteId, completado, subtareas hechas).
 *
 * Riesgos: guardar datos inválidos que Google rechazará siempre, duplicar eventos en Google al
 * editar, perder el progreso del usuario al editar y que un fallo de red impida guardar.
 */
class SaveEventUseCaseTest {

    private lateinit var log: CallLog
    private lateinit var events: FakeEventRepository
    private lateinit var google: FakeGoogleSyncRepository
    private lateinit var saveEvent: SaveEventUseCase
    private val series = FakeRepeatSeriesRepository()
    private val tasks = FakeTaskRepository()
    private val clock = Clock.fixed(DAY.atTime(9, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    @Before
    fun setUp() {
        log = CallLog()
        events = FakeEventRepository(log)
        google = FakeGoogleSyncRepository(log)
        saveEvent = SaveEventUseCase(events, google, series, GenerateRepeatsUseCase(series, tasks, events, google, clock))
    }

    // region Crear

    @Test
    fun `crear un evento lo guarda con un id nuevo y lo sube a Google`() = runTest {
        val result = save(title = "Reunión")

        assertTrue(result.isSuccess)
        val saved = events.events.value.values.single()
        assertEquals("Reunión", saved.title)
        // Primero en local (fuente de verdad) y después a Google, con el mismo id
        assertEquals(listOf("insertEvent(${saved.id})", "pushEvent(${saved.id})"), log.calls)
    }

    @Test
    fun `dos eventos identicos creados seguidos tienen ids distintos`() = runTest {
        save(title = "Café")
        save(title = "Café")

        val ids = events.events.value.keys.toList()
        assertEquals(2, ids.size)
        assertNotEquals(ids[0], ids[1])
    }

    @Test
    fun `se guardan la ubicacion y el resto de datos del formulario`() = runTest {
        save(title = "Médico", location = "Centro de salud", priority = Priority.HIGH, date = DAY.plusDays(3))

        val saved = events.events.value.values.single()
        assertEquals("Centro de salud", saved.location)
        assertEquals(Priority.HIGH, saved.priority)
        assertEquals(DAY.plusDays(3), saved.date)
    }

    @Test
    fun `los espacios alrededor del titulo se eliminan`() = runTest {
        save(title = "  Reunión  ")

        assertEquals("Reunión", events.events.value.values.single().title)
    }

    @Test
    fun `los textos del usuario se guardan empezando en mayuscula`() = runTest {
        saveEvent(
            id = null, title = "cena con Ana", description = "llevar postre", location = "casa de Ana",
            date = DAY, startTime = at("21:00"), endTime = at("23:00"),
            categoryText = "Ocio", categoryColor = ArgbColor(0xFFF59E0B), priority = null,
            subtasks = listOf("comprar tarta", "  ")
        )

        val saved = events.events.value.values.single()
        assertEquals("Cena con Ana", saved.title)
        assertEquals("Llevar postre", saved.description)
        assertEquals("Casa de Ana", saved.location)
        // Las subtareas vacías se descartan
        assertEquals(listOf(Subtask("Comprar tarta", false)), saved.subtasks)
    }

    @Test
    fun `al editar, una subtarea hecha en minusculas conserva su check al pasar a mayuscula`() = runTest {
        // Las subtareas que vienen de Google pueden estar en minúsculas
        events.insertEvent(anEvent(id = "e1", subtasks = listOf(Subtask("comprar pan", true))))

        save(id = "e1", subtasks = listOf("comprar pan"))

        assertEquals(listOf(Subtask("Comprar pan", true)), events.events.value.getValue("e1").subtasks)
    }

    // endregion

    // region Validación: si falla, no se guarda ni se sube nada

    @Test
    fun `titulo vacio se rechaza`() = runTest {
        assertRejected(save(title = ""), BlankTitleException::class.java)
    }

    @Test
    fun `titulo con solo espacios se rechaza`() = runTest {
        assertRejected(save(title = "   "), BlankTitleException::class.java)
    }

    @Test
    fun `fin anterior al inicio se rechaza`() = runTest {
        assertRejected(save(startTime = at("21:30"), endTime = at("01:00")), InvalidEventTimeRangeException::class.java)
    }

    @Test
    fun `evento de dia completo 00-00 a 00-00 se acepta`() = runTest {
        assertTrue(save(startTime = at("00:00"), endTime = at("00:00")).isSuccess)
    }

    @Test
    fun `un evento que termina al dia siguiente se acepta y guarda su fecha de fin`() = runTest {
        val result = save(title = "Cena", startTime = at("21:30"), endTime = at("01:00"), endDate = DAY.plusDays(1))

        assertTrue(result.isSuccess)
        assertEquals(DAY.plusDays(1), events.events.value.values.single().endDate)
    }

    @Test
    fun `terminar un dia antes de empezar se rechaza aunque la hora sea posterior`() = runTest {
        assertRejected(
            save(startTime = at("09:00"), endTime = at("18:00"), endDate = DAY.minusDays(1)),
            InvalidEventTimeRangeException::class.java
        )
    }

    // endregion

    // region Editar

    @Test
    fun `editar conserva id, remoteId y estado de completado`() = runTest {
        // Regresión: al editar se perdía el remoteId y el evento se duplicaba en Google
        events.insertEvent(anEvent(id = "e1", remoteId = "google-1", isCompleted = true))

        save(id = "e1", title = "Título nuevo")

        val saved = events.events.value.getValue("e1")
        assertEquals(1, events.events.value.size)
        assertEquals("google-1", saved.remoteId)
        assertTrue(saved.isCompleted)
        assertEquals("Título nuevo", saved.title)
    }

    @Test
    fun `editar conserva las subtareas hechas, anade las nuevas pendientes y quita las eliminadas`() = runTest {
        events.insertEvent(
            anEvent(id = "e1", subtasks = listOf(Subtask("Hecha", true), Subtask("Pendiente", false), Subtask("Quitar", true)))
        )

        save(id = "e1", subtasks = listOf("Hecha", "Pendiente", "Nueva"))

        assertEquals(
            listOf(Subtask("Hecha", true), Subtask("Pendiente", false), Subtask("Nueva", false)),
            events.events.value.getValue("e1").subtasks
        )
    }

    // endregion

    @Test
    fun `sin conexion el evento se guarda igualmente`() = runTest {
        // Offline-first: el fallo de red se resuelve después con la subida pendiente
        google.isOffline = true

        val result = save()

        assertTrue(result.isSuccess)
        assertEquals(1, events.events.value.size)
    }

    // region Invitados (eventos compartidos)

    @Test
    fun `los invitados se guardan normalizados, sin repetidos y pendientes de contestar`() = runTest {
        save(title = "Cena", guests = listOf(" Laura@Gmail.com ", "laura@gmail.com", "", "ana@mail.es"))

        val guests = events.events.value.values.single().guests
        assertEquals(listOf("laura@gmail.com", "ana@mail.es"), guests.map { it.email })
        assertTrue(guests.all { it.response == GuestResponse.PENDING })
    }

    @Test
    fun `un correo de invitado invalido no guarda nada`() = runTest {
        val result = save(title = "Cena", guests = listOf("laura@gmail.com", "laura"))

        assertRejected(result, InvalidGuestEmailException::class.java)
    }

    @Test
    fun `al editar sin decir nada de invitados se conservan los que habia`() = runTest {
        val shared = anEvent(id = "e1").copy(guests = listOf(EventGuest("laura@gmail.com", response = GuestResponse.ACCEPTED)))
        events.insertEvent(shared)

        save(id = "e1", title = "Cena movida", guests = null)

        assertEquals(shared.guests, events.events.value.getValue("e1").guests)
    }

    @Test
    fun `al editar los invitados quien ya estaba conserva su respuesta`() = runTest {
        events.insertEvent(
            anEvent(id = "e1").copy(guests = listOf(EventGuest("laura@gmail.com", "Laura", GuestResponse.ACCEPTED)))
        )

        save(id = "e1", guests = listOf("laura@gmail.com", "ana@mail.es"))

        val guests = events.events.value.getValue("e1").guests
        assertEquals(EventGuest("laura@gmail.com", "Laura", GuestResponse.ACCEPTED), guests[0])
        assertEquals(EventGuest("ana@mail.es"), guests[1])
    }

    @Test
    fun `en un evento al que nos invitaron no se cambian los invitados`() = runTest {
        val invited = anEvent(id = "e1").copy(
            guests = listOf(EventGuest("jefa@empresa.com", response = GuestResponse.ACCEPTED, isOrganizer = true))
        )
        events.insertEvent(invited)

        save(id = "e1", guests = emptyList())

        assertEquals(invited.guests, events.events.value.getValue("e1").guests)
    }

    // endregion

    private suspend fun save(
        id: String? = null,
        title: String = "Evento",
        location: String? = null,
        date: LocalDate = DAY,
        startTime: LocalTime = at("10:00"),
        endTime: LocalTime = at("11:00"),
        endDate: LocalDate = date,
        priority: Priority? = Priority.MEDIUM,
        subtasks: List<String> = emptyList(),
        guests: List<String>? = null
    ) = saveEvent(
        id = id,
        title = title,
        description = null,
        location = location,
        date = date,
        startTime = startTime,
        endTime = endTime,
        endDate = endDate,
        categoryText = "Trabajo",
        categoryColor = ArgbColor(0xFF6366F1),
        priority = priority,
        subtasks = subtasks,
        guests = guests
    )

    private fun assertRejected(result: Result<Unit>, expected: Class<out Throwable>) {
        assertEquals(expected, result.exceptionOrNull()?.javaClass)
        assertTrue("No debe guardarse nada", events.events.value.isEmpty())
        assertTrue("No debe subirse nada", google.pushedEventIds.isEmpty())
    }

    // region Rutina de Entrenos

    private suspend fun saveGym(id: String? = null, category: String = "Deporte", routineId: String? = null) = saveEvent(
        id = id, title = "Gimnasio", description = null, location = null,
        date = DAY, startTime = at("18:00"), endTime = at("19:00"),
        categoryText = category, categoryColor = ArgbColor(0xFFEC4899), priority = null,
        subtasks = emptyList(), routineId = routineId
    )

    @Test
    fun `un evento de Deporte guarda su rutina y al editarlo sin decir nada la conserva`() = runTest {
        saveGym(id = "gym", routineId = "legs")
        saveGym(id = "gym")

        assertEquals("legs", events.events.value.getValue("gym").routineId)
    }

    @Test
    fun `la rutina se quita con vacio o al dejar de ser Deporte`() = runTest {
        saveGym(id = "a", routineId = "legs")
        saveGym(id = "a", routineId = "")
        saveGym(id = "b", routineId = "legs")
        saveGym(id = "b", category = "Ocio")

        assertNull(events.events.value.getValue("a").routineId)
        assertNull(events.events.value.getValue("b").routineId)
    }

    // endregion
}
