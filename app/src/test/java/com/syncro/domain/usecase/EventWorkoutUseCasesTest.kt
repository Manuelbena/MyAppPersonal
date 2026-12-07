package com.syncro.domain.usecase

import com.syncro.domain.model.EventWorkoutStatus
import com.syncro.domain.model.SPORT_CATEGORY
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.toggleSet
import com.syncro.testutil.CallLog
import com.syncro.testutil.DAY
import com.syncro.testutil.FakeEventRepository
import com.syncro.testutil.FakeGoogleSyncRepository
import com.syncro.testutil.FakeWorkoutRepository
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.ZoneOffset

/**
 * Plan de pruebas del entreno dentro del evento (rutina enlazada a un evento de Deporte).
 *
 * Responsabilidades: la tarjeta enseña la rutina sin empezar, el entreno en curso o el hecho del
 * evento; la primera serie que se toca empieza el entreno con la rutina del evento; los cambios
 * siguientes van a ese mismo entreno; terminar marca el evento hecho.
 *
 * Riesgos: empezar un segundo entreno mientras hay otro, tocar uno ya terminado, perder un toque
 * rápido tras otro (lectura-escritura a la vez), índices que no coinciden antes y después de empezar.
 */
class EventWorkoutUseCasesTest {

    private val log = CallLog()
    private val workouts = FakeWorkoutRepository()
    private val events = FakeEventRepository(log)
    private val google = FakeGoogleSyncRepository(log)
    private val clock = Clock.fixed(DAY.atTime(18, 30).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    private val startWorkout = StartWorkoutUseCase(workouts, events, clock)
    private val startEvent = StartEventWorkoutUseCase(workouts, events, startWorkout)
    private val edit = EditEventWorkoutUseCase(workouts, startEvent, UpdateWorkoutUseCase(workouts))
    private val finish = FinishWorkoutUseCase(workouts, events, google, clock)
    private val links = ObserveWorkoutLinksUseCase(workouts)

    private val legs = WorkoutRoutine(
        "legs", "Pierna",
        listOf(
            WorkoutExercise("squat", "Sentadilla", listOf(WorkoutSet(80_000, 8), WorkoutSet(80_000, 8))),
            WorkoutExercise("press", "Prensa", listOf(WorkoutSet(null, 12)))
        )
    )
    private val gym = anEvent(id = "gym", title = "Gimnasio", categoryText = SPORT_CATEGORY, startTime = at("18:00"), endTime = at("19:30"))
        .copy(routineId = "legs")

    private suspend fun setUp() {
        workouts.saveRoutine(legs)
        events.insertEvent(gym)
    }

    @Test
    fun `sin empezar la tarjeta enseña los ejercicios de la rutina`() = runTest {
        setUp()

        val workout = links().first().workoutFor(gym)!!

        assertEquals(EventWorkoutStatus.PLANNED, workout.status)
        assertEquals(listOf("Sentadilla", "Prensa"), workout.exercises.map { it.name })
        assertEquals(0 to 3, workout.doneSets to workout.totalSets)
    }

    @Test
    fun `un evento sin rutina o con la rutina borrada no tiene entreno`() = runTest {
        setUp()

        assertNull(links().first().workoutFor(gym.copy(routineId = null)))
        assertNull(links().first().workoutFor(gym.copy(routineId = "borrada")))
    }

    @Test
    fun `marcar la primera serie empieza el entreno del evento con su rutina`() = runTest {
        setUp()
        val planned = links().first().workoutFor(gym)!!

        edit("gym") { it.toggleSet(0, 1, planned.previous) }.getOrThrow()

        val active = workouts.observeActiveSession().first()!!
        assertEquals("gym", active.eventId)
        assertEquals("legs", active.routineId)
        assertEquals(listOf(false, true), active.exercises[0].sets.map { it.done })
        assertEquals(EventWorkoutStatus.IN_PROGRESS, links().first().workoutFor(gym)!!.status)
    }

    @Test
    fun `los cambios siguientes van al mismo entreno`() = runTest {
        setUp()

        edit("gym") { it.toggleSet(0, 0, emptyMap()) }
        edit("gym") { it.toggleSet(1, 0, emptyMap()) }

        val active = workouts.observeActiveSession().first()!!
        assertEquals(2, active.doneSetCount)
        assertEquals(1, workouts.sessions.value.size)
    }

    // Regresión: dos toques seguidos leían el mismo entreno y el segundo pisaba el primero
    @Test
    fun `dos toques a la vez no se pisan`() = runTest {
        setUp()
        edit("gym") { it }

        listOf(
            async { edit("gym") { it.toggleSet(0, 0, emptyMap()) } },
            async { edit("gym") { it.toggleSet(0, 1, emptyMap()) } }
        ).awaitAll()

        assertEquals(2, workouts.observeActiveSession().first()!!.doneSetCount)
    }

    @Test
    fun `con otro entreno en curso no se empieza el del evento`() = runTest {
        setUp()
        events.insertEvent(anEvent(id = "run", title = "Correr", categoryText = SPORT_CATEGORY))
        startWorkout(null, eventId = "run")

        val result = edit("gym") { it.toggleSet(0, 0, emptyMap()) }

        assertTrue(result.isFailure)
        assertEquals(1, workouts.sessions.value.size)
    }

    @Test
    fun `terminado ya no se cambia y la tarjeta enseña lo hecho`() = runTest {
        setUp()
        val session = edit("gym") { it.toggleSet(0, 0, emptyMap()) }.getOrThrow()
        finish(session.id).getOrThrow()

        val result = edit("gym") { it.toggleSet(0, 1, emptyMap()) }

        assertTrue(result.isFailure)
        val event = events.getEventById("gym")!!
        assertTrue(event.isCompleted)
        val workout = links().first().workoutFor(event)!!
        assertEquals(EventWorkoutStatus.DONE, workout.status)
        assertEquals(1, workout.doneSets)
    }

    @Test
    fun `un evento sin rutina no empieza entreno al tocarlo`() = runTest {
        workouts.saveRoutine(legs)
        events.insertEvent(gym.copy(routineId = null))

        assertTrue(edit("gym") { it }.isFailure)
        assertNull(workouts.observeActiveSession().first())
    }
}
