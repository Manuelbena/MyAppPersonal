package com.syncro.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/**
 * Plan de pruebas del coach del entreno.
 *
 * Responsabilidades: decir qué serie toca (en orden, ejercicio a ejercicio), con los kg y
 * repeticiones apuntados o los de la última vez; durante el descanso, cuánto queda y qué viene;
 * avisar del cambio de ejercicio, de la última serie y de cuando todo está hecho.
 *
 * Riesgos: un descanso de otro entreno (o ya acabado) tapando lo que toca, saltarse una serie sin
 * hacer de en medio, contar ejercicios sin nombre, una barra de progreso fuera de 0–1.
 */
class WorkoutCoachTest {

    private val now = Instant.parse("2026-12-10T18:00:00Z")

    private fun session(vararg exercises: WorkoutExercise, id: String = "s") = WorkoutSession(
        id = id,
        name = "Empuje",
        routineId = null,
        eventId = null,
        startedAt = LocalDateTime.of(2026, 12, 10, 17, 30),
        exercises = exercises.toList()
    )

    private fun bench(vararg sets: WorkoutSet) = WorkoutExercise("e1", "Press banca", sets.toList(), restSeconds = 90)
    private fun squat(vararg sets: WorkoutSet) = WorkoutExercise("e2", "Sentadilla", sets.toList(), restSeconds = 120)

    private fun rest(seconds: Long, sessionId: String = "s", total: Long = 90) =
        RestTimer(sessionId, now.plusSeconds(seconds), Duration.ofSeconds(total))

    @Test
    fun `toca la primera serie sin hacer, aunque haya una hecha despues`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8), WorkoutSet(60_000, 8, done = true)))

        val step = coachStep(s, emptyMap(), null, now) as CoachStep.Work

        assertEquals(SetRef(0, 1), step.current.ref)
        assertEquals(2, step.current.setNumber)
        assertEquals(3, step.current.setCount)
        assertEquals("60 kg × 8", step.current.target)
        assertTrue(step.current.lastOfExercise)
        assertNull(step.after)
    }

    @Test
    fun `sin kg apuntados propone los de la ultima vez`() {
        val s = session(bench(WorkoutSet(), WorkoutSet()))
        val previous = mapOf(exerciseKey("Press banca") to listOf(WorkoutSet(62_500, 8, done = true)))

        val step = coachStep(s, previous, null, now) as CoachStep.Work

        assertEquals("62,5 kg × 8", step.current.target)
        assertEquals(WorkoutSet(62_500, 8, done = true), step.current.lastTime)
    }

    @Test
    fun `la siguiente de un ejercicio terminado es la primera del siguiente, y es cambio de ejercicio`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true)), squat(WorkoutSet(100_000, 5), WorkoutSet(100_000, 5)))

        val step = coachStep(s, emptyMap(), null, now) as CoachStep.Work

        assertEquals("Sentadilla", step.current.exerciseName)
        assertTrue(step.current.startsExercise)
        assertEquals(SetRef(1, 1), step.after?.ref)
        assertTrue(coachTip(step, s, now).startsWith("Cambio de ejercicio: Sentadilla"))
    }

    @Test
    fun `durante el descanso dice cuanto queda y que viene despues`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8)))

        val step = coachStep(s, emptyMap(), rest(45), now) as CoachStep.Rest

        assertEquals(Duration.ofSeconds(45), step.timer.remaining(now))
        assertEquals(SetRef(0, 1), step.next?.ref)
        assertEquals(0.5f, step.timer.progress(now), 0.001f)
    }

    @Test
    fun `en los ultimos segundos del descanso avisa de que se prepare`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8)))

        val step = coachStep(s, emptyMap(), rest(REST_GET_READY.seconds), now)

        assertEquals("Prepárate, que vamos. 🔔", coachTip(step, s, now))
    }

    @Test
    fun `un descanso ya acabado o de otro entreno no cuenta`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8)))

        assertTrue(coachStep(s, emptyMap(), rest(-1), now) is CoachStep.Work)
        assertTrue(coachStep(s, emptyMap(), rest(30, sessionId = "otro"), now) is CoachStep.Work)
    }

    @Test
    fun `con todo hecho toca terminar, y descansando tras la ultima no hay siguiente`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true)))

        assertEquals(CoachStep.AllDone, coachStep(s, emptyMap(), null, now))
        val resting = coachStep(s, emptyMap(), rest(30), now) as CoachStep.Rest
        assertNull(resting.next)
        assertTrue(coachTip(resting, s, now).contains("termina el entreno"))
    }

    @Test
    fun `sin ejercicios con nombre pide añadir el primero`() {
        val s = session(WorkoutExercise("x", "  ", listOf(WorkoutSet())))

        assertEquals(CoachStep.NoExercises, coachStep(s, emptyMap(), null, now))
        assertTrue(s.pendingSets().isEmpty())
    }

    @Test
    fun `la primera serie del entreno anima a empezar y la ultima a darlo todo`() {
        val first = session(bench(WorkoutSet(60_000, 8), WorkoutSet(60_000, 8)))
        val last = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8)))

        assertTrue(coachTip(coachStep(first, emptyMap(), null, now), first, now).startsWith("¡Vamos!"))
        assertEquals("Última serie del entreno. ¡Dalo todo! 💪", coachTip(coachStep(last, emptyMap(), null, now), last, now))
    }

    @Test
    fun `si repite lo de la ultima vez le reta a una repeticion mas`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(), WorkoutSet()))
        val previous = mapOf(exerciseKey("Press banca") to listOf(WorkoutSet(60_000, 8), WorkoutSet(60_000, 8), WorkoutSet(60_000, 8)))

        val tip = coachTip(coachStep(s, previous, null, now), s, now)

        assertEquals("La última vez: 60 kg × 8. ¿Una repetición más?", tip)
    }

    @Test
    fun `el progreso del descanso nunca se sale de 0 a 1`() {
        assertEquals(0f, rest(-5).progress(now), 0f)
        assertEquals(1f, rest(200, total = 90).progress(now), 0f)
        assertEquals(0f, RestTimer("s", now.plusSeconds(5), Duration.ZERO).progress(now), 0f)
    }

    @Test
    fun `el texto de la serie se adapta a lo apuntado`() {
        assertEquals("60 kg × 8", setTargetText(60_000, 8))
        assertEquals("× 12", setTargetText(null, 12))
        assertEquals("× 12", setTargetText(0, 12))
        assertEquals("20 kg", setTargetText(20_000, null))
        assertEquals("", setTargetText(null, null))
    }

    @Test
    fun `el aviso de fin de descanso dice la serie que toca y la frase del coach`() {
        val s = session(bench(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8)), squat(WorkoutSet(100_000, 5)))

        val message = restEndedMessage(s, emptyMap())!!

        assertEquals("⏱️ ¡Se acabó el descanso!", message.title)
        assertEquals("Te toca: Press banca · Serie 2 de 2 · 60 kg × 8\nÚltima de Press banca. Aprieta.", message.text)
    }

    @Test
    fun `con todo hecho el aviso pide terminar, y sin ejercicios no hay aviso`() {
        val done = session(bench(WorkoutSet(60_000, 8, done = true)))

        assertEquals("⏱️ Descanso terminado", restEndedMessage(done, emptyMap())?.title)
        assertNull(restEndedMessage(session(), emptyMap()))
    }
}
