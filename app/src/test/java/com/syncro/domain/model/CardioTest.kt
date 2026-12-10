package com.syncro.domain.model

import com.syncro.data.local.decodeSets
import com.syncro.data.local.encodeSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * Cardio en los entrenos (cinta, bici…): se apunta tiempo y km en vez de kg y repeticiones.
 * Riesgos: tomar por cardio un ejercicio de pesas ("Remo con barra"), perder el tiempo/km al
 * guardar o al marcar la serie, y que una sesión de cinta diga "0 kg".
 */
class CardioTest {

    @Test
    fun `reconoce el cardio por el nombre, sin tildes ni mayusculas`() {
        listOf("Cinta", "cinta inclinada", "Bici estática", "ELIPTICA", "Remo (máquina)", "Comba", "Correr en la calle")
            .forEach { assertTrue(it, isCardioExercise(it)) }
        listOf("Press banca", "Remo con barra", "Remo con mancuerna", "Sentadilla", "")
            .forEach { assertFalse(it, isCardioExercise(it)) }
    }

    @Test
    fun `una serie de cardio se escribe con tiempo y km`() {
        assertEquals("30 min · 5 km", WorkoutSet(seconds = 1800, meters = 5000).targetText())
        assertEquals("25 min · 4,2 km", WorkoutSet(seconds = 1500, meters = 4200).targetText())
        assertEquals("1 h 05 min", WorkoutSet(seconds = 3900).targetText())
        assertEquals("3,5 km", WorkoutSet(meters = 3500).targetText())
        assertEquals("60 kg × 8", WorkoutSet(60_000, 8).targetText())
    }

    @Test
    fun `los km admiten coma y tienen un maximo`() {
        assertEquals(5200, parseKm("5,2"))
        assertEquals(5200, parseKm("5.2"))
        assertNull(parseKm("400"))
        assertEquals("10,25", formatKm(10_250))
    }

    @Test
    fun `marcar la serie sin escribir toma el tiempo y los km de la ultima vez`() {
        val exercise = WorkoutExercise("c", "Cinta", listOf(WorkoutSet()))

        val done = exercise.toggleSet(0, listOf(WorkoutSet(seconds = 1800, meters = 5000, done = true)))

        assertEquals(WorkoutSet(seconds = 1800, meters = 5000, done = true), done.sets.single())
    }

    @Test
    fun `el tiempo y los km se guardan, y el texto de las series de pesas no cambia`() {
        val sets = listOf(WorkoutSet(seconds = 1800, meters = 5000, done = true), WorkoutSet(seconds = 600))

        assertEquals(sets, decodeSets(encodeSets(sets)))
        assertEquals("62500/8/1", encodeSets(listOf(WorkoutSet(62_500, 8, done = true))))
    }

    @Test
    fun `el resumen de una sesion de cinta dice los km, no 0 kg`() {
        val session = WorkoutSession(
            id = "s", name = "Cardio", routineId = null, eventId = null,
            startedAt = LocalDateTime.of(2026, 12, 10, 18, 0),
            exercises = listOf(WorkoutExercise("c", "Cinta", listOf(WorkoutSet(seconds = 1800, meters = 5000, done = true))))
        )

        assertEquals("1 serie · 5 km", session.totalsText())
    }

    @Test
    fun `el coach dice el tiempo y los km que tocan`() {
        val session = WorkoutSession(
            id = "s", name = "Cardio", routineId = null, eventId = null,
            startedAt = LocalDateTime.of(2026, 12, 10, 18, 0),
            exercises = listOf(
                WorkoutExercise("p", "Press banca", listOf(WorkoutSet(60_000, 8, done = true))),
                WorkoutExercise("c", "Cinta", listOf(WorkoutSet(seconds = 1200, meters = 3000)))
            )
        )

        val message = restEndedMessage(session, emptyMap())!!

        assertEquals("Te toca: Cinta · Serie 1 de 1 · 20 min · 3 km\nÚltima serie del entreno. ¡Dalo todo! 💪", message.text)
    }
}
