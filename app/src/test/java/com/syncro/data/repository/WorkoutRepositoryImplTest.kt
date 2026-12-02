package com.syncro.data.repository

import com.syncro.data.local.SyncroDatabase
import com.syncro.data.local.decodeSets
import com.syncro.data.local.encodeSets
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.testutil.createInMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime

/**
 * Plan de pruebas de [WorkoutRepositoryImpl]
 *
 * Responsabilidades: guardar rutinas y entrenos con sus ejercicios en orden y sus series (kg,
 * repeticiones, hecha), sustituir los ejercicios al guardar de nuevo, separar el entreno en curso
 * del historial y borrar en cascada.
 *
 * Riesgos: un REPLACE de la rutina borrando en cascada los ejercicios recién guardados, el orden de
 * @Relation (no garantizado), ejercicios huérfanos tras borrar, perder decimales o el "hecha".
 */
@RunWith(RobolectricTestRunner::class)
class WorkoutRepositoryImplTest {

    private lateinit var db: SyncroDatabase
    private lateinit var repository: WorkoutRepositoryImpl
    private val start = LocalDateTime.of(2026, 12, 1, 18, 0, 15)

    @Before
    fun setUp() {
        db = createInMemoryDatabase()
        repository = WorkoutRepositoryImpl(db.workoutDao)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun exercise(id: String, name: String, vararg sets: WorkoutSet) = WorkoutExercise(id, name, sets.toList(), restSeconds = 120, note = null)

    @Test
    fun `las series se guardan como texto sin perder nada`() {
        val sets = listOf(WorkoutSet(62_500, 8, done = true), WorkoutSet(null, 10), WorkoutSet(60_000, null))
        assertEquals(sets, decodeSets(encodeSets(sets)))
        assertEquals(emptyList<WorkoutSet>(), decodeSets(""))
        // Algo ilegible no tira el ejercicio: queda una serie vacía
        assertEquals(listOf(WorkoutSet()), decodeSets("x/y"))
    }

    @Test
    fun `una rutina vuelve con sus ejercicios en orden y al cambiarla se sustituyen`() = runTest {
        val routine = WorkoutRoutine(
            "r", "Empuje",
            listOf(
                exercise("e1", "Press banca", WorkoutSet(60_000, 8), WorkoutSet(60_000, 8)),
                exercise("e2", "Fondos", WorkoutSet(reps = 10)),
                exercise("e3", "Curl", WorkoutSet(reps = 12))
            )
        )
        repository.saveRoutine(routine)
        assertEquals(routine, repository.getRoutine("r"))

        // Regresión: guardar de nuevo la rutina no debe borrar en cascada los ejercicios recién insertados
        val changed = routine.copy(name = "Empuje A", exercises = listOf(routine.exercises[2], routine.exercises[0]))
        repository.saveRoutine(changed)

        assertEquals(changed, repository.getRoutine("r"))
        assertEquals(listOf(changed), repository.observeRoutines().first())
    }

    @Test
    fun `una rutina nueva va al final y al cambiarla conserva su sitio`() = runTest {
        repository.saveRoutine(WorkoutRoutine("a", "Empuje", emptyList()))
        repository.saveRoutine(WorkoutRoutine("b", "Tirón", emptyList()))
        repository.saveRoutine(WorkoutRoutine("a", "Empuje A", emptyList()))

        assertEquals(listOf("Empuje A", "Tirón"), repository.observeRoutines().first().map { it.name })
    }

    @Test
    fun `borrar una rutina borra sus ejercicios`() = runTest {
        repository.saveRoutine(WorkoutRoutine("r", "Empuje", listOf(exercise("e1", "Press banca", WorkoutSet(reps = 8)))))

        repository.deleteRoutine("r")

        assertNull(repository.getRoutine("r"))
        assertEquals(0, db.workoutDao.countRoutines())
        // El ejercicio también: si quedara, saveRoutine con el mismo id de ejercicio en otra rutina chocaría
        repository.saveRoutine(WorkoutRoutine("r2", "Otra", listOf(exercise("e1", "Press banca", WorkoutSet(reps = 8)))))
        assertEquals("r2", repository.observeRoutines().first().single().id)
    }

    @Test
    fun `el entreno en curso y el historial van por separado`() = runTest {
        val running = WorkoutSession("s1", "Empuje", "r", "ev", start, null, listOf(exercise("x1", "Press banca", WorkoutSet(60_000, 8, done = true))))
        val old = WorkoutSession("s0", "Pierna", null, null, start.minusDays(2), start.minusDays(2).plusHours(1), listOf(exercise("x0", "Sentadilla", WorkoutSet(100_000, 5, done = true))))
        val older = old.copy(id = "s-1", startedAt = start.minusDays(5), finishedAt = start.minusDays(5).plusHours(1), exercises = emptyList())
        repository.saveSession(running)
        repository.saveSession(older)
        repository.saveSession(old)

        assertEquals(running, repository.observeActiveSession().first())
        assertEquals(listOf("s0", "s-1"), repository.observeHistory().first().map { it.id })
        assertEquals(old, repository.getSession("s0"))
        assertEquals(2, repository.countSaved())

        // Terminarlo lo pasa al historial
        repository.saveSession(running.copy(finishedAt = start.plusHours(1)))
        assertNull(repository.observeActiveSession().first())
        assertEquals("s1", repository.observeHistory().first().first().id)
    }

    @Test
    fun `borrar un entreno borra sus ejercicios`() = runTest {
        repository.saveSession(WorkoutSession("s", "Empuje", null, null, start, null, listOf(exercise("x", "Press banca", WorkoutSet()))))

        repository.deleteSession("s")

        assertNull(repository.getSession("s"))
        repository.saveSession(WorkoutSession("t", "Otro", null, null, start, null, listOf(exercise("x", "Press banca", WorkoutSet()))))
        assertTrue(repository.getSession("t")!!.exercises.isNotEmpty())
    }
}
