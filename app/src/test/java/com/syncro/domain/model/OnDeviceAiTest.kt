package com.syncro.domain.model

import com.syncro.testutil.DAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/**
 * Respuestas de Gemini Nano → comandos del chat. Riesgos: que el modelo invente un día (las fechas y
 * horas se cuentan con las reglas, no con el modelo), que una respuesta a medias cree algo raro (debe
 * dar null y usar las reglas) y que un formato un poco distinto (negritas, mayúsculas, tildes) se pierda.
 */
class OnDeviceAiTest {

    private val now = DAY.atTime(10, 0) // sábado 26/09/2026

    private fun answer(kind: String, title: String = "", whenWords: String = "", hour: String = "", amount: String = "") =
        "TIPO: $kind\nTITULO: $title\nCUANDO: $whenWords\nHORA: $hour\nIMPORTE: $amount"

    @Test
    fun `una tarea toma el dia con las reglas, no con el modelo`() {
        val command = parseOnDeviceAiAnswer(answer("tarea", "llamar a mamá", "el jueves"), now)

        assertEquals(AssistantCommand.CreateTask("Llamar a mamá", DAY.plusDays(5)), command)
    }

    @Test
    fun `un evento con hora usa las mismas horas que las reglas`() {
        val command = parseOnDeviceAiAnswer(answer("evento", "Dentista", "mañana", "a las 5"), now) as AssistantCommand.CreateEvent

        assertEquals(DAY.plusDays(1), command.date)
        assertEquals(LocalTime.of(17, 0), command.start)
        assertEquals(LocalTime.of(18, 0), command.end)
        assertEquals("Salud", command.category)
    }

    @Test
    fun `algo con hora que el modelo llamo tarea es un evento, y un evento sin hora una tarea`() {
        assertTrue(parseOnDeviceAiAnswer(answer("tarea", "Reunión", "hoy", "de 9 a 11"), now) is AssistantCommand.CreateEvent)
        assertEquals(AssistantCommand.CreateTask("Cumple de Ana", DAY), parseOnDeviceAiAnswer(answer("evento", "Cumple de Ana"), now))
    }

    @Test
    fun `un gasto con importe en euros y fecha pasada`() {
        val command = parseOnDeviceAiAnswer(answer("gasto", "gasolina", "ayer", amount = "12,50 €"), now) as AssistantCommand.AddMovement

        assertEquals(MovementType.EXPENSE, command.type)
        assertEquals(1250L, command.amountCents)
        assertEquals(DAY.minusDays(1), command.date)
        assertEquals("Gasolina", command.note)
    }

    @Test
    fun `preguntas y mover`() {
        assertEquals(AssistantCommand.AskAgenda(DAY.plusDays(1)), parseOnDeviceAiAnswer(answer("agenda", whenWords = "mañana"), now))
        assertEquals(AssistantCommand.SearchNotes("Wifi del piso"), parseOnDeviceAiAnswer(answer("buscar_nota", "Wifi del piso"), now))
        assertEquals(AssistantCommand.Move("banco", DAY.plusDays(6)), parseOnDeviceAiAnswer(answer("mover", "banco", "el viernes"), now))
    }

    @Test
    fun `entiende negritas, mayusculas y tildes en las claves`() {
        val command = parseOnDeviceAiAnswer("**Tipo:** Tarea\n**Título:** Comprar pan\nCuándo: hoy", now)

        assertEquals(AssistantCommand.CreateTask("Comprar pan", DAY), command)
    }

    @Test
    fun `lo que no encaja da null y se usan las reglas`() {
        assertNull(parseOnDeviceAiAnswer("No sé qué quieres decir", now))
        assertNull(parseOnDeviceAiAnswer(answer("desconocido"), now))
        assertNull(parseOnDeviceAiAnswer(answer("tarea"), now))
        assertNull(parseOnDeviceAiAnswer(answer("gasto", "cena"), now))
        assertNull(parseOnDeviceAiAnswer(answer("mover", "banco"), now))
    }

    @Test
    fun `las instrucciones llevan el dia de hoy y la frase`() {
        val prompt = onDeviceAiPrompt("pon dentista el jueves", now)

        assertTrue(prompt.contains("Hoy es 2026-09-26"))
        assertTrue(prompt.endsWith("Frase: pon dentista el jueves"))
    }
}
