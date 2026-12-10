package com.syncro.domain.usecase

import com.syncro.domain.model.AppModules
import com.syncro.domain.model.AppSettings
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.testutil.FakeRestTimerRepository
import com.syncro.testutil.FakeSettingsRepository
import com.syncro.testutil.FakeWorkoutRepository
import com.syncro.testutil.MutableClock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/**
 * Plan de pruebas de los casos de uso del coach del entreno.
 *
 * Responsabilidades: guardar el descanso fuera de la pantalla (arrancar, −15/+15, saltar), "Hecha"
 * desde cualquier sitio (marca la serie que toca con lo de la última vez y arranca su descanso; tras
 * la última, sin descanso), descanso tras marcar desde la tarjeta del evento, y el coach solo con un
 * entreno en curso y el módulo encendido.
 *
 * Riesgos: dos toques rápidos marcando la misma serie, un descanso de un entreno anterior que siga
 * contando en el nuevo, un descanso negativo, arrancar descanso al desmarcar.
 */
class WorkoutCoachUseCasesTest {

    private val workouts = FakeWorkoutRepository()
    private val rests = FakeRestTimerRepository()
    private val settings = FakeSettingsRepository()
    private val start = Instant.parse("2026-12-10T18:00:00Z")
    private val clock = MutableClock(start)

    private val startRest = StartRestUseCase(rests, clock)
    private val adjustRest = AdjustRestUseCase(rests, clock)
    private val completeNextSet = CompleteNextSetUseCase(workouts, UpdateWorkoutUseCase(workouts), startRest)
    private val observeCoach = ObserveWorkoutCoachUseCase(workouts, rests, settings)

    private val active = WorkoutSession(
        id = "s",
        name = "Empuje",
        routineId = null,
        eventId = null,
        startedAt = LocalDateTime.of(2026, 12, 10, 17, 30),
        exercises = listOf(
            WorkoutExercise("e1", "Press banca", listOf(WorkoutSet(), WorkoutSet(60_000, 8)), restSeconds = 90),
            WorkoutExercise("e2", "Fondos", listOf(WorkoutSet(null, 12)), restSeconds = 60)
        )
    )

    private val lastTime = WorkoutSession(
        id = "old",
        name = "Empuje",
        routineId = null,
        eventId = null,
        startedAt = LocalDateTime.of(2026, 12, 3, 17, 30),
        finishedAt = LocalDateTime.of(2026, 12, 3, 18, 30),
        exercises = listOf(WorkoutExercise("x", "Press banca", listOf(WorkoutSet(57_500, 10, done = true))))
    )

    private suspend fun saveActive(session: WorkoutSession = active) = workouts.saveSession(session)

    // region Descanso

    @Test
    fun `arrancar el descanso lo guarda con su final y su duracion`() = runTest {
        startRest("s", 90)

        assertEquals(RestTimer("s", start.plusSeconds(90), Duration.ofSeconds(90)), rests.timer.value)
    }

    @Test
    fun `un descanso de 0 segundos lo quita`() = runTest {
        startRest("s", 90)
        startRest("s", 0)

        assertNull(rests.timer.value)
    }

    @Test
    fun `mas 15 alarga el final y el total, menos 15 hasta pasarse lo acaba`() = runTest {
        startRest("s", 30)

        adjustRest(15)
        assertEquals(start.plusSeconds(45), rests.timer.value?.endsAt)
        assertEquals(Duration.ofSeconds(45), rests.timer.value?.total)

        clock.instant = start.plusSeconds(40)
        adjustRest(-15)
        assertNull(rests.timer.value)
    }

    @Test
    fun `ajustar un descanso ya acabado no lo resucita`() = runTest {
        startRest("s", 30)
        clock.instant = start.plusSeconds(60)

        adjustRest(15)

        assertEquals(start.plusSeconds(30), rests.timer.value?.endsAt)
    }

    @Test
    fun `saltar quita el descanso`() = runTest {
        startRest("s", 90)

        SkipRestUseCase(rests)()

        assertNull(rests.timer.value)
    }

    // endregion

    // region Hecha

    @Test
    fun `hecha marca la serie que toca con lo de la ultima vez y arranca su descanso`() = runTest {
        workouts.saveSession(lastTime)
        saveActive()

        val updated = completeNextSet().getOrThrow()

        assertEquals(WorkoutSet(57_500, 10, done = true), updated.exercises[0].sets[0])
        assertEquals(updated, workouts.getSession("s"))
        assertEquals(RestTimer("s", start.plusSeconds(90), Duration.ofSeconds(90)), rests.timer.value)
    }

    @Test
    fun `tras la ultima serie no hay descanso`() = runTest {
        // Press banca hecho entero: solo queda la serie de fondos
        val bench = active.exercises[0].let { e -> e.copy(sets = e.sets.map { it.copy(weightGrams = 60_000, reps = 8, done = true) }) }
        saveActive(active.copy(exercises = listOf(bench, active.exercises[1])))
        startRest("s", 90)

        completeNextSet().getOrThrow()

        assertNull(rests.timer.value)
    }

    @Test
    fun `dos toques rapidos marcan dos series distintas`() = runTest {
        saveActive()

        listOf(async { completeNextSet() }, async { completeNextSet() }).awaitAll()

        val sets = workouts.getSession("s")!!.exercises[0].sets
        assertTrue(sets.all { it.done })
    }

    @Test
    fun `sin entreno en curso o sin series por hacer falla sin cambiar nada`() = runTest {
        assertTrue(completeNextSet().isFailure)

        saveActive(active.copy(exercises = emptyList()))
        assertTrue(completeNextSet().isFailure)
        assertNull(rests.timer.value)
    }

    @Test
    fun `marcar desde la tarjeta arranca el descanso, desmarcar no`() = runTest {
        val restAfterSet = RestAfterSetUseCase(startRest)
        val done = active.copy(exercises = active.exercises.mapIndexed { i, e ->
            if (i == 0) e.copy(sets = e.sets.mapIndexed { j, s -> if (j == 0) s.copy(done = true) else s }) else e
        })

        restAfterSet(done, active, 0, 0)
        assertNull(rests.timer.value)

        restAfterSet(active, done, 0, 0)
        assertEquals(Duration.ofSeconds(90), rests.timer.value?.total)
    }

    // endregion

    // region Coach

    @Test
    fun `el coach solo existe con un entreno en curso y el modulo encendido`() = runTest {
        assertNull(observeCoach().first())

        saveActive()
        assertEquals("s", observeCoach().first()?.session?.id)

        settings.current.value = AppSettings(modules = AppModules(workouts = false))
        assertNull(observeCoach().first())
    }

    @Test
    fun `el descanso de un entreno anterior no llega al coach`() = runTest {
        saveActive()
        startRest("otro", 90)

        assertNull(observeCoach().first()?.rest)

        startRest("s", 90)
        assertEquals("s", observeCoach().first()?.rest?.sessionId)
    }

    @Test
    fun `el coach trae lo de la ultima vez de cada ejercicio`() = runTest {
        workouts.saveSession(lastTime)
        saveActive()

        val coach = observeCoach().first()!!

        assertEquals(listOf(WorkoutSet(57_500, 10, done = true)), coach.previous["press banca"])
    }

    // endregion
}
