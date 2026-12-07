package com.syncro.domain.model

import com.syncro.testutil.DAY
import com.syncro.testutil.aMovement
import com.syncro.testutil.aTask
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.YearMonth

/**
 * Plan de pruebas de las estadísticas de Inicio.
 *
 * Responsabilidades: organización de la semana (tareas hasta hoy, comparación con la pasada, horas
 * con eventos repartidas por día), dinero al mismo punto del mes anterior (sin contar lo ahorrado
 * ni lo previsto) y deporte por semanas.
 *
 * Riesgos: contar tareas de días que aún no han llegado, comparar el mes entero anterior con medio
 * mes actual, contar el ahorro como gasto, dividir entre cero sin datos.
 */
class HomeStatsTest {

    // DAY es sábado 26 sep 2026: la semana va del lunes 21 al domingo 27
    private val monday = DAY.minusDays(5)

    @Test
    fun `organizacion cuenta las tareas hasta hoy y compara con la semana pasada`() {
        val tasks = listOf(
            aTask(date = monday, isCompleted = true),
            aTask(date = DAY, isCompleted = true),
            aTask(date = DAY, isCompleted = false),
            aTask(date = DAY.plusDays(1), isCompleted = false), // mañana: aún no cuenta
            aTask(date = monday.minusDays(3), isCompleted = true),
            aTask(date = monday.minusDays(3), isCompleted = false)
        )

        val stats = organizationStats(tasks, emptyList(), DAY)!!

        assertEquals(2 to 3, stats.tasksDone to stats.tasksTotal)
        assertEquals(66, stats.completionPercent)
        assertEquals(50, stats.lastWeekPercent)
        assertEquals(7, stats.days.size)
        assertEquals(DayTaskCount(DAY.plusDays(1), 0, 1), stats.days.last())
    }

    @Test
    fun `las horas con eventos solo cuentan lo que cae en la semana y sin los de todo el dia`() {
        val events = listOf(
            anEvent(date = DAY, startTime = at("10:00"), endTime = at("11:30")),
            anEvent(date = DAY, startTime = at("00:00"), endTime = at("00:00")),
            // Domingo 23:00 → lunes 01:00: solo la hora del domingo es de esta semana
            anEvent(date = DAY.plusDays(1), endDate = DAY.plusDays(2), startTime = at("23:00"), endTime = at("01:00"))
        )

        val stats = organizationStats(emptyList(), events, DAY)!!

        assertEquals(150L, stats.busyMinutes)
        assertEquals(3, stats.eventCount)
        assertNull(stats.completionPercent)
    }

    @Test
    fun `sin tareas ni eventos esta semana no hay organizacion`() {
        assertNull(organizationStats(listOf(aTask(date = monday.minusDays(1))), emptyList(), DAY))
    }

    @Test
    fun `dinero compara con el mes anterior al mismo dia y no cuenta el ahorro ni lo previsto`() {
        val september = monthMovements(
            YearMonth.of(2026, 9),
            listOf(
                aMovement(id = "a", amountCents = 10_000, category = MovementCategory.GROCERIES, date = DAY.minusDays(5)),
                aMovement(id = "b", amountCents = 5_000, category = MovementCategory.RESTAURANTS, date = DAY),
                aMovement(id = "c", amountCents = 20_000, category = MovementCategory.SAVINGS, date = DAY),
                aMovement(id = "d", amountCents = 99_000, category = MovementCategory.GROCERIES, date = DAY.plusDays(2)),
                aMovement(id = "e", type = MovementType.INCOME, amountCents = 200_000, category = MovementCategory.SALARY, date = DAY.withDayOfMonth(1))
            )
        )
        val august = monthMovements(
            YearMonth.of(2026, 8),
            listOf(
                aMovement(id = "x", amountCents = 10_000, date = DAY.minusMonths(1)), // 26 ago: cuenta
                aMovement(id = "y", amountCents = 50_000, date = DAY.minusMonths(1).plusDays(3)) // 29 ago: aún no
            )
        )

        val stats = moneyStats(september, august, DAY)!!

        assertEquals(15_000L, stats.spentToDateCents)
        assertEquals(10_000L, stats.previousSpentToDateCents)
        assertEquals(50, stats.changePercent)
        assertEquals(15_000L / 26, stats.dailyAverageCents)
        assertEquals(listOf(MovementCategory.GROCERIES, MovementCategory.RESTAURANTS), stats.topCategories.map { it.category })
    }

    @Test
    fun `sin movimientos no hay dinero`() {
        assertNull(moneyStats(monthMovements(YearMonth.of(2026, 9), emptyList()), null, DAY))
    }

    @Test
    fun `las horas de eventos se reparten por categoria y las pequeñas van a Otros`() {
        val events = listOf("Trabajo" to 300, "trabajo" to 60, "Deporte" to 90, "Ocio" to 60, "Salud" to 30, "Recados" to 20, "Compras" to 10)
            .mapIndexed { i, (category, minutes) ->
                anEvent(date = DAY.minusDays(i.toLong() % 5), categoryText = category, startTime = at("08:00"), endTime = at("08:00").plusMinutes(minutes.toLong()))
            }

        val hours = organizationStats(emptyList(), events, DAY)!!.hoursByCategory

        assertEquals(listOf("Trabajo", "Deporte", "Ocio", "Salud", "Otros"), hours.map { it.name })
        assertEquals(360L, hours.first().minutes)
        assertEquals(30L, hours.last().minutes)
        assertNull(hours.last().color)
        assertEquals(63, hours.first().percent)
    }

    @Test
    fun `el ritmo acumula el gasto por dia y proyecta el final del mes`() {
        val september = monthMovements(
            YearMonth.of(2026, 9),
            listOf(
                aMovement(id = "a", amountCents = 1_000, date = DAY.withDayOfMonth(1)),
                aMovement(id = "b", amountCents = 2_000, date = DAY.withDayOfMonth(3)),
                aMovement(id = "e", type = MovementType.INCOME, amountCents = 10_000, category = MovementCategory.SALARY, date = DAY.withDayOfMonth(1))
            )
        )
        val august = monthMovements(YearMonth.of(2026, 8), listOf(aMovement(id = "x", amountCents = 4_000, date = DAY.minusMonths(1).withDayOfMonth(31))))

        // Día 3 de 30
        val stats = moneyStats(september, august, DAY.withDayOfMonth(3))!!

        assertEquals(listOf(1_000L, 1_000L, 3_000L), stats.pace)
        assertEquals(30, stats.periodDays)
        assertEquals(30_000L, stats.projectedCents)
        assertEquals(-20_000L, stats.projectedLeftoverCents)
        assertEquals(31, stats.previousPace.size)
        assertEquals(4_000L, stats.previousTotalCents)
        // El mes pasado no había gastado nada a día 3: no hay comparación
        assertNull(stats.changePercent)
    }

    @Test
    fun `deporte cuenta los entrenos de cada mes frente a los apuntados`() {
        fun gym(date: java.time.LocalDate, done: Boolean) = anEvent(date = date, categoryText = SPORT_CATEGORY, isCompleted = done)
        val events = listOf(
            gym(DAY.withDayOfMonth(2), true),
            gym(DAY.withDayOfMonth(10), true),
            gym(DAY.withDayOfMonth(20), false),
            gym(DAY.plusDays(2), false), // aún no tocaba
            gym(DAY.minusMonths(1).withDayOfMonth(5), true),
            gym(DAY.minusMonths(1).withDayOfMonth(28), true), // después del 26 de agosto
            gym(DAY.minusMonths(2).withDayOfMonth(5), false),
            anEvent(date = DAY, categoryText = "Trabajo", isCompleted = true)
        )

        val stats = sportStats(events, DAY)!!

        assertEquals(SPORT_MONTHS, stats.months.size)
        assertEquals(MonthWorkouts(YearMonth.of(2026, 9), done = 2, planned = 4), stats.months.last())
        assertEquals(2, stats.doneThisMonth)
        assertEquals(66, stats.completionPercent)
        assertEquals(1, stats.doneLastMonthToDate)
        // Agosto 2 y julio 0 → media 1
        assertEquals(1.0, stats.monthlyAverage!!, 0.001)
    }

    @Test
    fun `sin entrenos no hay deporte`() {
        assertNull(sportStats(listOf(anEvent(date = DAY)), DAY))
    }
}
