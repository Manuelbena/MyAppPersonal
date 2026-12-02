package com.syncro.domain.usecase

import com.syncro.domain.model.SPORT_CATEGORY
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.testutil.CallLog
import com.syncro.testutil.DAY
import com.syncro.testutil.FakeEventRepository
import com.syncro.testutil.FakeGoogleSyncRepository
import com.syncro.testutil.FakeWorkoutRepository
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Plan de pruebas de los casos de uso de Entrenos.
 *
 * Responsabilidades: empezar (desde rutina o libre, unido al evento de Deporte de hoy), un solo
 * entreno en curso, guardar rutinas validadas, terminar (solo series hechas, evento marcado hecho o
 * creado ya hecho y subido a Google, rutina actualizada si se pide) y descartar.
 *
 * Riesgos: dos entrenos en curso a la vez, terminar sin nada hecho, marcar el evento como "no
 * hecho" si ya lo estaba (toggle), perder el entreno si Google falla, crear eventos de 0 minutos.
 */
class WorkoutUseCasesTest {

    private val log = CallLog()
    private val workouts = FakeWorkoutRepository()
    private val events = FakeEventRepository(log)
    private val google = FakeGoogleSyncRepository(log)
    // 26 sep 2026 a las 18:30
    private val clock = Clock.fixed(DAY.atTime(18, 30).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private val start = StartWorkoutUseCase(workouts, events, clock)
    private val update = UpdateWorkoutUseCase(workouts)
    private val finish = FinishWorkoutUseCase(workouts, events, google, clock)

    private val push = WorkoutRoutine(
        "r", "Empuje",
        listOf(WorkoutExercise("e", "Press banca", listOf(WorkoutSet(60_000, 8), WorkoutSet(60_000, 8))))
    )

    private suspend fun markFirstSetDone(session: WorkoutSession) = update(
        session.copy(exercises = session.exercises.map { e ->
            e.copy(sets = e.sets.mapIndexed { i, s -> if (i == 0) s.copy(done = true) else s })
        })
    )

    @Test
    fun `empezar una rutina copia sus series y se une al entreno de hoy sin hacer`() = runTest {
        workouts.saveRoutine(push)
        val gym = anEvent(id = "gym", title = "Gimnasio", categoryText = SPORT_CATEGORY, startTime = at("18:00"), endTime = at("19:30"))
        events.insertEvent(gym)
        events.insertEvent(anEvent(id = "work", categoryText = "Trabajo", startTime = at("18:00"), endTime = at("19:00")))

        val session = start("r").getOrThrow()

        assertEquals("Empuje", session.name)
        assertEquals("gym", session.eventId)
        assertEquals(push.exercises.single().sets, session.exercises.single().sets)
        assertEquals(session, workouts.observeActiveSession().first())
    }

    @Test
    fun `solo puede haber un entreno en curso`() = runTest {
        start(null).getOrThrow()

        val second = start(null)

        assertTrue(second.isFailure)
        assertEquals(1, workouts.sessions.value.size)
    }

    @Test
    fun `terminar guarda solo las series hechas y marca hecho su evento en Google`() = runTest {
        workouts.saveRoutine(push)
        events.insertEvent(anEvent(id = "gym", categoryText = SPORT_CATEGORY, startTime = at("18:00"), endTime = at("19:30")))
        val session = start("r").getOrThrow()
        markFirstSetDone(session)

        val done = finish(session.id).getOrThrow()

        assertEquals(listOf(WorkoutSet(60_000, 8, done = true)), done.exercises.single().sets)
        assertTrue(done.isFinished)
        assertNull(workouts.observeActiveSession().first())
        assertTrue(events.getEventById("gym")!!.isCompleted)
        assertEquals(listOf("gym"), google.pushedEventIds)
    }

    // Regresión: el evento se marca con un toggle; si ya estaba hecho no debe desmarcarse
    @Test
    fun `terminar no desmarca un evento que ya estaba hecho`() = runTest {
        events.insertEvent(anEvent(id = "gym", categoryText = SPORT_CATEGORY, isCompleted = true))
        workouts.saveRoutine(push)
        val session = start("r", eventId = "gym").getOrThrow()
        markFirstSetDone(session)

        finish(session.id).getOrThrow()

        assertTrue(events.getEventById("gym")!!.isCompleted)
        assertTrue(google.pushedEventIds.isEmpty())
    }

    @Test
    fun `un entreno libre sin evento crea uno de Deporte ya hecho con su hora`() = runTest {
        workouts.saveRoutine(push)
        val session = start("r").getOrThrow()
        markFirstSetDone(session)

        val done = finish(session.id).getOrThrow()

        val event = events.getEventById(done.eventId!!)!!
        assertEquals(SPORT_CATEGORY, event.categoryText)
        assertEquals("Empuje", event.title)
        assertTrue(event.isCompleted)
        assertEquals(DAY, event.date)
        // Empieza y termina en el mismo minuto: el evento dura al menos uno
        assertEquals(LocalTime.of(18, 30), event.startTime)
        assertEquals(LocalTime.of(18, 31), event.endTime)
        assertEquals(listOf("insertEvent(${event.id})", "pushEvent(${event.id})"), log.calls)
    }

    @Test
    fun `sin conexion el entreno se termina igual y el evento queda pendiente`() = runTest {
        google.isOffline = true
        val session = start(null).getOrThrow()
        update(session.copy(exercises = listOf(WorkoutExercise("x", "Sentadilla", listOf(WorkoutSet(100_000, 5, done = true))))))

        assertTrue(finish(session.id).isSuccess)
        assertEquals(1, workouts.observeHistory().first().size)
    }

    @Test
    fun `no se puede terminar sin ninguna serie hecha`() = runTest {
        workouts.saveRoutine(push)
        val session = start("r").getOrThrow()

        val result = finish(session.id)

        assertTrue(result.isFailure)
        assertFalse(workouts.getSession(session.id)!!.isFinished)
        assertTrue(events.events.value.isEmpty())
    }

    @Test
    fun `terminar puede guardar los kg nuevos en la rutina`() = runTest {
        workouts.saveRoutine(push)
        val session = start("r").getOrThrow()
        update(session.copy(exercises = session.exercises.map { e -> e.copy(sets = listOf(WorkoutSet(65_000, 6, done = true))) }))

        finish(session.id, updateRoutine = true).getOrThrow()

        assertEquals(listOf(WorkoutSet(65_000, 6)), workouts.getRoutine("r")!!.exercises.single().sets)
    }

    @Test
    fun `una rutina sin nombre no se guarda y los ejercicios sin nombre se descartan`() = runTest {
        val save = SaveRoutineUseCase(workouts)

        assertTrue(save(push.copy(id = "", name = "  ")).isFailure)

        val saved = save(
            push.copy(id = "", name = "pierna", exercises = listOf(
                WorkoutExercise("a", "sentadilla", listOf(WorkoutSet(100_000, 5, done = true))),
                WorkoutExercise("b", " ", listOf(WorkoutSet()))
            ))
        ).getOrThrow()

        assertEquals("Pierna", saved.name)
        assertTrue(saved.id.isNotBlank())
        assertEquals(listOf("Sentadilla"), saved.exercises.map { it.name })
        // En una rutina nada está "hecho"
        assertFalse(saved.exercises.single().sets.single().done)
    }

    @Test
    fun `descartar borra el entreno en curso sin tocar el calendario`() = runTest {
        val session = start(null).getOrThrow()

        DiscardWorkoutUseCase(workouts)(session.id)

        assertNull(workouts.observeActiveSession().first())
        assertTrue(log.calls.isEmpty())
    }
}
