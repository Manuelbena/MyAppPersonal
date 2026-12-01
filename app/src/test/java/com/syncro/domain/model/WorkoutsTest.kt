package com.syncro.domain.model

import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Entrenos (eventos de Deporte): la racha de semanas, los de esta semana, el resumen del lunes y el
 * aviso de días sin entrenar.
 * Riesgos: que un lunes sin haber ido aún rompa la racha, contar lo apuntado como hecho, contar
 * eventos de otras categorías, y que el asistente insista a quien no hace deporte.
 */
class WorkoutsTest {

    // Jueves 8 de octubre de 2026; su semana va del lunes 5 al domingo 11
    private val thursday = LocalDate.of(2026, 10, 8)
    private val monday = LocalDate.of(2026, 10, 5)

    private fun gym(date: LocalDate, done: Boolean = true, time: String = "19:00") =
        anEvent(title = "Gimnasio", date = date, startTime = at(time), endTime = at("20:00"), categoryText = "Deporte", isCompleted = done)

    // region Racha y semana

    @Test
    fun `la racha cuenta las semanas seguidas con algun entreno hecho`() {
        val events = listOf(
            gym(monday),                       // esta semana
            gym(monday.minusWeeks(1).plusDays(2)),
            gym(monday.minusWeeks(2)),
            // Semana sin entrenar: corta la racha
            gym(monday.minusWeeks(4))
        )

        assertEquals(3, workoutSummary(events, thursday)!!.streakWeeks)
    }

    @Test
    fun `esta semana sin entrenar aun no rompe la racha`() {
        val events = listOf(gym(monday.minusWeeks(1)), gym(monday.minusWeeks(2)), gym(thursday.plusDays(1), done = false))

        val summary = workoutSummary(events, thursday)!!

        assertEquals(2, summary.streakWeeks)
        assertEquals(0, summary.doneThisWeek)
        assertEquals(1, summary.plannedThisWeek)
    }

    @Test
    fun `lo apuntado sin hacer no cuenta y el proximo es el siguiente sin hacer`() {
        val events = listOf(gym(monday), gym(thursday, done = false, time = "18:00"), gym(thursday.plusDays(2), done = false))

        val summary = workoutSummary(events, thursday)!!

        assertEquals(1, summary.doneThisWeek)
        assertEquals(3, summary.plannedThisWeek)
        assertEquals(thursday, summary.next!!.date)
        assertEquals(at("18:00"), summary.next!!.startTime)
    }

    @Test
    fun `solo cuentan los eventos de Deporte`() {
        val events = listOf(anEvent(categoryText = "Ocio", date = monday, isCompleted = true))

        assertNull(workoutSummary(events, thursday))
        assertTrue(gym(monday).copy(categoryText = " deporte ").isWorkout)
    }

    @Test
    fun `la semana pasada se cuentan los entrenos hechos`() {
        val sunday = monday.minusDays(1)
        val events = listOf(gym(sunday), gym(sunday.minusDays(3)), gym(sunday.minusDays(4), done = false), gym(monday))

        assertEquals(2, workoutsDoneInWeek(events, sunday))
    }

    // endregion

    // region Aviso de días sin entrenar

    @Test
    fun `quien suele entrenar y lleva 5 dias sin hacerlo recibe el aviso`() {
        val nudge = workoutNudge(listOf(gym(thursday.minusDays(6))), thursday)!!

        assertEquals(6L, nudge.daysSince)
        assertEquals(thursday.minusDays(1), nudge.date)
    }

    @Test
    fun `no se avisa antes de tiempo, con un entreno apuntado hoy ni a quien no entrena`() {
        assertNull(workoutNudge(listOf(gym(thursday.minusDays(3))), thursday))
        assertNull(workoutNudge(listOf(gym(thursday.minusDays(6)), gym(thursday, done = false)), thursday))
        // Hace más de un mes: no suele entrenar, no se le insiste
        assertNull(workoutNudge(listOf(gym(thursday.minusDays(40))), thursday))
        assertNull(workoutNudge(emptyList(), thursday))
    }

    // endregion

    // region Mensajes del asistente

    @Test
    fun `el resumen del lunes dice cuantas veces se entreno`() {
        val sunday = monday.minusDays(1)
        val balance = WeeklyBalance(sunday, mapOf("Deporte" to 180L, "Trabajo" to 600L), workoutsDone = 3)

        val message = assistantConversation(answer = DigestAnswer.ACCEPTED, notificationsAllowed = true, weeklyBalance = balance)
            .messages.single { it.id == "week-$sunday" }

        assertTrue(message.text, "Entrenaste 3 veces" in message.text)
    }

    @Test
    fun `sin entrenos el resumen no habla de ellos`() {
        val sunday = monday.minusDays(1)
        val balance = WeeklyBalance(sunday, mapOf("Trabajo" to 600L))

        val message = assistantConversation(answer = DigestAnswer.ACCEPTED, notificationsAllowed = true, weeklyBalance = balance)
            .messages.single { it.id == "week-$sunday" }

        assertFalse(message.text, "Entrenaste" in message.text)
    }

    @Test
    fun `el aviso de dias sin entrenar sale una vez por paron`() {
        val nudge = WorkoutNudge(lastWorkout = monday, daysSince = 6)

        val messages = assistantConversation(answer = DigestAnswer.ACCEPTED, notificationsAllowed = true, workoutNudge = nudge).messages

        val message = messages.single { it.id == "move-$monday" }
        assertTrue(message.text, "6 días sin entrenar" in message.text)
    }

    // endregion
}
