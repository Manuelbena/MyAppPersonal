package com.syncro.domain.model

import com.syncro.testutil.DAY
import com.syncro.testutil.aMovement
import com.syncro.testutil.aTask
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Plan de pruebas de lo que el asistente saca por reglas: cargos fijos (detector de fugas),
 * replanificar la semana, seguimiento de cosas grandes, lectura de tickets y las respuestas a
 * preguntas.
 *
 * Riesgos: contar el ahorro como gasto fijo, confundir una compra suelta con algo mensual, mover
 * tareas que se repiten, preguntar todos los días, leer el subtotal o el IVA como total, contar
 * gastos previstos como ya gastados.
 */
class AssistantInsightsTest {

    // DAY es sábado 26 de septiembre de 2026
    private val monday = LocalDate.of(2026, 9, 28)

    // region Cargos fijos

    @Test
    fun `los mensuales y lo que se repite sin marcar son cargos fijos, el ahorro no`() {
        val movements = listOf(
            aMovement(id = "n", amountCents = 1299, category = MovementCategory.SUBSCRIPTIONS, note = "Netflix", repeatsMonthly = true, date = DAY.minusMonths(5)),
            aMovement(id = "f", amountCents = 30000, category = MovementCategory.SAVINGS, note = "Fondo", repeatsMonthly = true, date = DAY.minusMonths(5)),
            // El gimnasio, apuntado a mano tres meses seguidos y con importes parecidos
            aMovement(id = "g1", amountCents = 3500, category = MovementCategory.LEISURE, note = "Gimnasio", date = DAY.minusMonths(2)),
            aMovement(id = "g2", amountCents = 3500, category = MovementCategory.LEISURE, note = "gimnasio ", date = DAY.minusMonths(1)),
            aMovement(id = "g3", amountCents = 3600, category = MovementCategory.LEISURE, note = "Gimnasio", date = DAY.minusDays(3)),
            // Compras sueltas con importes muy distintos: no es un cargo fijo
            aMovement(id = "a1", amountCents = 1000, note = "Amazon", date = DAY.minusMonths(2)),
            aMovement(id = "a2", amountCents = 8000, note = "Amazon", date = DAY.minusMonths(1)),
            aMovement(id = "a3", amountCents = 2500, note = "Amazon", date = DAY)
        )

        val charges = recurringCharges(movements, DAY)

        assertEquals(listOf("Gimnasio", "Netflix"), charges.charges.map { it.label })
        assertEquals(3500 + 1299L, charges.monthlyCents)
        assertEquals((3500 + 1299L) * 12, charges.yearlyCents)
        assertEquals(1299L, charges.subscriptionsMonthlyCents)
        assertTrue(charges.charges.all { it.worthAsking })
    }

    @Test
    fun `lo que dejo de pagarse hace meses ya no es un cargo fijo`() {
        val movements = (3L..5L).map { aMovement(id = "s$it", amountCents = 999, note = "Spotify", date = DAY.minusMonths(it)) }

        assertTrue(recurringCharges(movements, DAY).charges.isEmpty())
    }

    // endregion

    // region Replanificar la semana

    @Test
    fun `el lunes las tareas del dia a tope pasan al dia mas tranquilo, las que se repiten no`() {
        val busy = monday.plusDays(1)
        val events = (8..14).map { hour -> anEvent(date = busy, startTime = at("%02d:00".format(hour)), endTime = at("%02d:00".format(hour + 1))) }
        val tasks = listOf(
            aTask(id = "seguro", title = "Llamar al seguro", date = busy),
            aTask(id = "pastilla", title = "Pastilla", date = busy).copy(seriesId = "serie"),
            aTask(id = "hecha", date = monday.minusDays(3), isCompleted = true),
            aTask(id = "sin", date = monday.minusDays(2))
        )

        val replan = weekReplan(tasks, events, monday)!!

        assertEquals(listOf(busy), replan.busyDays)
        assertEquals(listOf("seguro"), replan.moves.map { it.task.id })
        assertTrue(replan.moves.single().to != busy)
        assertEquals(1, replan.lastWeekDone)
        assertEquals(1, replan.lastWeekPending)
        // Otro día de la semana no se propone
        assertNull(weekReplan(tasks, events, monday.plusDays(1)))
    }

    // endregion

    // region Seguimiento

    @Test
    fun `se pregunta por lo grande que se acerca, una vez por semana y no mas de una al dia`() {
        val move = anEvent(
            id = "mudanza", title = "Mudanza", date = DAY.plusDays(4),
            subtasks = listOf(Subtask("Cajas", true), Subtask("Furgoneta", false), Subtask("Avisar al casero", false))
        )
        val small = anEvent(id = "cena", date = DAY.plusDays(1), subtasks = listOf(Subtask("Reservar", false)))

        val question = followUpFor(listOf(small, move), DAY, emptySet(), answeredToday = false)!!

        assertEquals("mudanza", question.event.id)
        assertEquals(1, question.done)
        assertNull(followUpFor(listOf(move), DAY, setOf(question.id), answeredToday = false))
        assertNull(followUpFor(listOf(move), DAY, emptySet(), answeredToday = true))
    }

    // endregion

    // region Tickets

    @Test
    fun `de un ticket se saca el total, la fecha y la tienda, no el subtotal ni el iva`() {
        val text = """
            MERCADONA, S.A.
            C/ Mayor 12, Valencia
            CIF A-46103834
            FACTURA SIMPLIFICADA
            24/09/2026 18:32
            LECHE ENTERA          1,05
            PAN                   0,90
            SUBTOTAL             12,10
            IVA 10%               1,21
            TOTAL (€)            13,31
            TARJETA BANCARIA     13,31
        """.trimIndent()

        val draft = parseReceipt(text, DAY)

        assertEquals(1331L, draft.amountCents)
        assertEquals(LocalDate.of(2026, 9, 24), draft.date)
        assertEquals("Mercadona, s.a.", draft.merchant)
        assertEquals(MovementCategory.GROCERIES, draft.category)
    }

    @Test
    fun `un ticket sin la palabra total se queda con el importe mayor y sin fecha futura`() {
        val draft = parseReceipt("Bar Pepe\n2 cafés 3,00\nTostada 2,50\n5,50\n12/12/2026", DAY)

        assertEquals(550L, draft.amountCents)
        assertNull(draft.date)
        assertEquals(MovementCategory.RESTAURANTS, draft.category)
    }

    // endregion

    // region Respuestas

    @Test
    fun `cuanto gaste cuenta lo de ese periodo hasta hoy, los mensuales una vez por mes y sin el ahorro`() {
        val movements = listOf(
            aMovement(id = "cine", amountCents = 900, category = MovementCategory.LEISURE, note = "Cine", date = LocalDate.of(2026, 9, 5)),
            aMovement(id = "gym", amountCents = 3000, category = MovementCategory.LEISURE, note = "Gimnasio", repeatsMonthly = true, date = LocalDate.of(2026, 7, 1)),
            aMovement(id = "concierto", amountCents = 4000, category = MovementCategory.LEISURE, note = "Concierto", date = LocalDate.of(2026, 9, 30)),
            aMovement(id = "fondo", amountCents = 10000, category = MovementCategory.SAVINGS, date = LocalDate.of(2026, 9, 2))
        )
        val question = AssistantCommand.AskMoney(MovementType.EXPENSE, null, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), "este mes")

        val lines = moneyLines(movements, question.type, question.category, question.from, question.to, DAY)

        assertEquals(setOf("cine", "gym"), lines.map { it.movement.id }.toSet())
        // euros() pone un espacio duro antes del símbolo
        assertTrue(moneyAnswer(question, lines).replace(' ', ' ').startsWith("Has gastado 39,00 € este mes (2 gastos)."))
    }

    @Test
    fun `la agenda de un dia y cuando fue algo`() {
        val events = listOf(anEvent(title = "Dentista", date = DAY.plusDays(1), startTime = at("17:00"), endTime = at("18:00")))
        val tasks = listOf(aTask(title = "Comprar pilas", date = DAY.plusDays(1)))

        assertEquals("Mañana tienes 1 evento y 1 tarea:\n• ☐ Comprar pilas\n• 17:00 · Dentista", agendaAnswer(DAY.plusDays(1), DAY, events, tasks))
        assertEquals("Hoy no tienes nada apuntado 🙌", agendaAnswer(DAY, DAY, events, tasks))

        val past = listOf(anEvent(title = "Dentista", date = LocalDate.of(2026, 3, 3), startTime = at("10:00"), endTime = at("11:00")))
        assertEquals(
            "La última vez fue el martes 3 de marzo a las 10:00: «Dentista».",
            whenAnswer(AssistantCommand.AskWhen("dentista", past = true), DAY, past, emptyList())
        )
    }

    @Test
    fun `deshacer se guarda como texto y vuelve igual`() {
        val undo = CommandUndo.MoveBack(mapOf("t1" to DAY), mapOf("e1" to DAY.atTime(17, 30)))
        assertEquals(undo, decodeCommandUndo(undo.encode()))
        assertEquals(CommandUndo.DeleteEvent("x"), decodeCommandUndo(CommandUndo.DeleteEvent("x").encode()))
        assertNull(decodeCommandUndo("rubbish"))
    }

    // endregion
}
