package com.syncro.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * Plan de pruebas de los entrenos (modelo puro).
 *
 * Responsabilidades: pesos en gramos ↔ texto con coma; "Anterior" = las series hechas del último
 * entreno terminado con ese ejercicio; un entreno nuevo copia la rutina y completa con lo de la
 * última vez lo que la rutina no dice; "actualizar la rutina" toma lo hecho sin añadir ni quitar
 * ejercicios; récords por peso; volumen solo de series hechas.
 *
 * Riesgos: decimales mal leídos (62,5 → 625 kg), mezclar mayúsculas/espacios en el nombre y perder
 * el "Anterior", contar series no hechas en el volumen, marcar récord la primera vez.
 */
class TrainingTest {

    private val start = LocalDateTime.of(2026, 12, 1, 18, 0)

    private fun session(
        id: String,
        finishedAt: LocalDateTime?,
        vararg exercises: Pair<String, List<WorkoutSet>>,
        routineId: String? = null
    ) = WorkoutSession(
        id = id,
        name = "Empuje",
        routineId = routineId,
        eventId = null,
        startedAt = finishedAt?.minusHours(1) ?: start,
        finishedAt = finishedAt,
        exercises = exercises.mapIndexed { i, (name, sets) -> WorkoutExercise("$id-$i", name, sets) }
    )

    private fun done(kg: Int, reps: Int) = WorkoutSet(kg * 1000, reps, done = true)

    @Test
    fun `los kilos se escriben con coma y se leen con coma o punto`() {
        assertEquals("62,5", formatKg(62_500))
        assertEquals("60", formatKg(60_000))
        assertEquals("1,25", formatKg(1_250))
        assertEquals(62_500, parseKg("62,5"))
        assertEquals(62_500, parseKg("62.5"))
        assertEquals(100_000, parseKg(" 100 "))
        assertNull(parseKg(""))
        assertNull(parseKg("62,"))
        assertNull(parseKg("-5"))
        assertNull(parseKg("1,2345"))
        // Un dedo torpe no guarda 6 toneladas
        assertNull(parseKg("6000"))
    }

    @Test
    fun `el volumen cuenta solo las series hechas`() {
        val s = session("s", null, "Press banca" to listOf(done(60, 8), WorkoutSet(60_000, 8, done = false)))
        assertEquals(480_000L, s.volumeGrams)
        assertEquals(1, s.doneSetCount)
        assertEquals("12.340 kg", formatVolume(12_340_500))
    }

    @Test
    fun `anterior son las series hechas del ultimo entreno con ese ejercicio, sin importar mayusculas`() {
        val old = session("a", start.minusDays(7), "Press banca" to listOf(done(50, 10)))
        val last = session("b", start.minusDays(2), "press  BANCA " to listOf(done(60, 8), WorkoutSet(60_000, 8)))
        val running = session("c", null, "Press banca" to listOf(done(70, 5)))

        val previous = previousSetsByExercise(listOf(old, last, running))

        assertEquals(listOf(done(60, 8)), previous[exerciseKey("Press banca")])
    }

    @Test
    fun `un entreno nuevo copia la rutina y completa con lo de la ultima vez lo que falta`() {
        val routine = WorkoutRoutine(
            "r", "Empuje",
            listOf(WorkoutExercise("e", "Press banca", listOf(WorkoutSet(reps = 8), WorkoutSet(65_000, 6), WorkoutSet(reps = 8))))
        )
        val previous = mapOf(exerciseKey("Press banca") to listOf(done(60, 8), done(60, 7)))
        var n = 0

        val s = sessionFromRoutine("s", routine, "Empuje", "ev", start, previous) { "id${n++}" }

        assertEquals("r", s.routineId)
        assertEquals("ev", s.eventId)
        assertEquals(
            listOf(WorkoutSet(60_000, 8), WorkoutSet(65_000, 6), WorkoutSet(null, 8)),
            s.exercises.single().sets
        )
        // Ids propios: el entreno no comparte filas con la rutina
        assertEquals("id0", s.exercises.single().id)
    }

    @Test
    fun `actualizar la rutina toma lo hecho y deja igual lo que no se hizo`() {
        val routine = WorkoutRoutine(
            "r", "Empuje",
            listOf(
                WorkoutExercise("e1", "Press banca", listOf(WorkoutSet(reps = 8))),
                WorkoutExercise("e2", "Fondos", listOf(WorkoutSet(reps = 10)))
            )
        )
        val s = session("s", start, "Press banca" to listOf(done(60, 8), done(62, 6)), "Curl" to listOf(done(12, 12)))

        val updated = routineUpdatedFrom(routine, s)

        assertEquals(listOf(WorkoutSet(60_000, 8), WorkoutSet(62_000, 6)), updated.exercises[0].sets)
        assertEquals(routine.exercises[1], updated.exercises[1])
        assertEquals(2, updated.exercises.size)
        assertTrue(differsFromRoutine(routine, s))
        assertFalse(differsFromRoutine(updated, s))
    }

    @Test
    fun `es record cuando se levanta mas que nunca, no la primera vez`() {
        val before = session("a", start.minusDays(3), "Press banca" to listOf(done(60, 8)), "Sentadilla" to listOf(done(100, 5)))
        val now = session("b", start, "Press banca" to listOf(done(62, 5)), "Sentadilla" to listOf(done(100, 6)), "Curl" to listOf(done(14, 10)))

        assertEquals(listOf("Press banca"), personalRecords(now, listOf(before, now)))
    }

    @Test
    fun `el buscador mezcla los ejercicios usados y el catalogo, sin repetir y sin tildes`() {
        val all = exerciseSuggestions("", listOf("Hip thrust", "Mi ejercicio"))
        assertEquals("Hip thrust", all.first())
        assertEquals(1, all.count { exerciseKey(it) == "hip thrust" })
        assertTrue("Mi ejercicio" in all)

        assertTrue("Extensión de cuádriceps" in exerciseSuggestions("cuadri", emptyList()))
    }

    @Test
    fun `las plantillas son rutinas con series y repeticiones, sin kg`() {
        var n = 0
        val routine = RoutineTemplate.PUSH.toRoutine("r") { "e${n++}" }

        assertEquals("Empuje", routine.name)
        assertTrue(routine.exercises.size >= 4)
        assertTrue(routine.exercises.all { e -> e.sets.isNotEmpty() && e.sets.all { it.reps != null && it.weightGrams == null } })
    }
}
