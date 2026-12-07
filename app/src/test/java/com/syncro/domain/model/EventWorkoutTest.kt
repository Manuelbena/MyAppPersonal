package com.syncro.domain.model

import com.syncro.testutil.anEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class EventWorkoutTest {

    private val legs = WorkoutRoutine(
        "legs", "Pierna",
        listOf(WorkoutExercise("squat", "Sentadilla", listOf(WorkoutSet(null, null), WorkoutSet(90_000, 5))))
    )
    private val lastTime = WorkoutSession(
        id = "old", name = "Pierna", routineId = "legs", eventId = "old-event",
        startedAt = LocalDateTime.of(2026, 9, 1, 18, 0), finishedAt = LocalDateTime.of(2026, 9, 1, 19, 0),
        exercises = listOf(WorkoutExercise("x", "sentadilla", listOf(WorkoutSet(85_000, 6, done = true))))
    )
    private val gym = anEvent(id = "gym", categoryText = SPORT_CATEGORY).copy(routineId = "legs")

    @Test
    fun `sin empezar propone los kg de la ultima vez y usa los ids de la rutina`() {
        val workout = WorkoutLinks(listOf(legs), active = null, history = listOf(lastTime)).workoutFor(gym)!!

        assertEquals(EventWorkoutStatus.PLANNED, workout.status)
        assertEquals("squat", workout.exercises.single().id)
        assertEquals(WorkoutSet(85_000, 6), workout.exercises.single().sets[0])
    }

    @Test
    fun `un evento completado a mano sin entreno guardado no enseña la rutina`() {
        assertNull(WorkoutLinks(listOf(legs), null, emptyList()).workoutFor(gym.copy(isCompleted = true)))
    }

    @Test
    fun `marcar una serie vacia toma lo de la ultima vez y desmarcar la deja como estaba marcada`() {
        val exercise = WorkoutExercise("e", "Sentadilla", listOf(WorkoutSet()))
        val previous = listOf(WorkoutSet(85_000, 6, done = true))

        val done = exercise.toggleSet(0, previous)
        assertEquals(WorkoutSet(85_000, 6, done = true), done.sets.single())
        assertEquals(WorkoutSet(85_000, 6, done = false), done.toggleSet(0, previous).sets.single())
    }

    @Test
    fun `la rutina se reconoce en el titulo sin mirar mayusculas ni acentos`() {
        val routines = listOf(legs, WorkoutRoutine("push", "Empuje", emptyList()), WorkoutRoutine("tiron", "Tirón", emptyList()))

        assertEquals("legs", routineForTitle("Gym: PIERNA", routines)?.id)
        assertEquals("tiron", routineForTitle("tiron con Ana", routines)?.id)
        assertNull(routineForTitle("Piernas largas", routines))
        assertNull(routineForTitle("", routines))
    }
}
