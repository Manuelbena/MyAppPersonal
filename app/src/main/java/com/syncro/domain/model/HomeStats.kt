package com.syncro.domain.model

import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/*
 * Las estadísticas del final de Inicio: cómo va la semana en organización (tareas hechas, racha y en
 * qué categorías se van las horas de eventos), el ritmo del mes en dinero (gasto acumulado día a día
 * frente al mes anterior y a dónde llegará a este ritmo) y la progresión en deporte (entrenos de
 * cada mes frente a los apuntados).
 *
 * Todo sale de lo que ya hay en el móvil (Room); se calcula aquí, puro, para poder probarlo. Cada
 * bloque es null cuando no hay nada que contar o su módulo está apagado: no se enseñan ceros vacíos.
 */

data class HomeStats(
    val organization: OrganizationStats?,
    val money: MoneyStats?,
    val sport: SportStats?
) {
    val isEmpty: Boolean get() = organization == null && money == null && sport == null
}

// region Organización

/** Un día de la semana: cuántas tareas había y cuántas se hicieron. */
data class DayTaskCount(val date: LocalDate, val done: Int, val total: Int)

/** Horas de eventos de una categoría en la semana; [color] null = "Otros" (varias juntas). */
data class CategoryHours(val name: String, val color: ArgbColor?, val minutes: Long, val percent: Int)

data class OrganizationStats(
    val today: LocalDate,
    /** De lunes a domingo de esta semana (los días que faltan, con lo que tienen apuntado). */
    val days: List<DayTaskCount>,
    /** Tareas de esta semana hasta hoy: hechas y en total. */
    val tasksDone: Int,
    val tasksTotal: Int,
    /** % de tareas hechas hasta hoy; null sin tareas. */
    val completionPercent: Int?,
    /** Lo mismo la semana pasada entera, para comparar; null si no tuvo tareas. */
    val lastWeekPercent: Int?,
    /** Días seguidos con todas las tareas hechas (ver [taskStreak]). */
    val streakDays: Int,
    /** Minutos con eventos con hora esta semana (lo ocupada que está la agenda). */
    val busyMinutes: Long,
    val eventCount: Int,
    /** En qué categorías se van esas horas, de más a menos (como mucho [MAX_HOUR_CATEGORIES], el resto en "Otros"). */
    val hoursByCategory: List<CategoryHours>
)

const val MAX_HOUR_CATEGORIES = 5

/**
 * Organización de la semana de [today]. [tasks] debe cubrir desde el lunes de la semana pasada
 * (y para la racha, [STREAK_LOOKBACK_DAYS] hacia atrás); [events], al menos esta semana. Null si no
 * hay ni tareas ni eventos esta semana.
 */
fun organizationStats(tasks: List<SyncroItem.Task>, events: List<SyncroItem.Event>, today: LocalDate): OrganizationStats? {
    val monday = weekStartOf(today)
    val sunday = monday.plusDays(6)
    val thisWeek = tasks.filter { !it.date.isBefore(monday) && !it.date.isAfter(sunday) }
    val weekEvents = events.filter { e -> e.days.any { !it.isBefore(monday) && !it.isAfter(sunday) } }
    if (thisWeek.isEmpty() && weekEvents.isEmpty()) return null

    val untilToday = thisWeek.filter { !it.date.isAfter(today) }
    val lastWeek = tasks.filter { !it.date.isBefore(monday.minusWeeks(1)) && it.date.isBefore(monday) }
    // Minutos de cada evento con hora dentro de la semana
    val minutes = weekEvents.filter { !it.isAllDay }.associateWith { event ->
        event.days.filter { !it.isBefore(monday) && !it.isAfter(sunday) }.sumOf { minutesOn(event, it) }
    }
    val busy = minutes.values.sum()
    return OrganizationStats(
        today = today,
        days = (0L..6L).map { offset ->
            val day = monday.plusDays(offset)
            val ofDay = thisWeek.filter { it.date == day }
            DayTaskCount(day, ofDay.count { it.isCompleted }, ofDay.size)
        },
        tasksDone = untilToday.count { it.isCompleted },
        tasksTotal = untilToday.size,
        completionPercent = percentDone(untilToday),
        lastWeekPercent = percentDone(lastWeek),
        streakDays = taskStreak(tasks, today),
        busyMinutes = busy,
        eventCount = weekEvents.size,
        hoursByCategory = hoursByCategory(minutes, busy)
    )
}

/** Las categorías por minutos (sin distinguir mayúsculas; el color, el del evento con más minutos). */
private fun hoursByCategory(minutes: Map<SyncroItem.Event, Long>, total: Long): List<CategoryHours> {
    if (total <= 0) return emptyList()
    fun percent(value: Long) = ((value * 100.0) / total).let { Math.round(it).toInt() }
    val byCategory = minutes.entries
        .filter { it.value > 0 }
        .groupBy { it.key.categoryText.trim().lowercase() }
        .map { (_, entries) ->
            val main = entries.maxBy { it.value }.key
            val sum = entries.sumOf { it.value }
            CategoryHours(main.categoryText.trim().ifEmpty { "Sin categoría" }, main.categoryColor, sum, percent(sum))
        }
        .sortedByDescending { it.minutes }
    if (byCategory.size <= MAX_HOUR_CATEGORIES) return byCategory
    val shown = byCategory.take(MAX_HOUR_CATEGORIES - 1)
    val rest = byCategory.drop(MAX_HOUR_CATEGORIES - 1).sumOf { it.minutes }
    return shown + CategoryHours("Otros", null, rest, percent(rest))
}

private fun percentDone(tasks: List<SyncroItem.Task>): Int? =
    if (tasks.isEmpty()) null else tasks.count { it.isCompleted } * 100 / tasks.size

/** Los minutos de [event] que caen dentro de [day] (un evento que cruza la medianoche se reparte). */
private fun minutesOn(event: SyncroItem.Event, day: LocalDate): Long {
    val start = maxOf(event.date.atTime(event.startTime), day.atStartOfDay())
    val end = minOf(event.endDate.atTime(event.endTime), day.plusDays(1).atStartOfDay())
    return Duration.between(start, end).toMinutes().coerceAtLeast(0)
}

// endregion

// region Dinero

data class MoneyStats(
    val period: SavingsPeriod,
    /** Gastado de verdad (sin lo ahorrado) desde que empezó el periodo hasta hoy. */
    val spentToDateCents: Long,
    /** Lo gastado en el periodo anterior hasta el mismo día (el 12.º día contra el 12.º); null si no hubo nada. */
    val previousSpentToDateCents: Long?,
    val incomeCents: Long,
    /** Ver [MonthMovements.savingsRatePercent]; null sin ingresos. */
    val savingsRatePercent: Int?,
    /** En qué se va el dinero hasta hoy, de más a menos (como mucho [TOP_CATEGORIES]). */
    val topCategories: List<CategoryTotal>,
    /** Gasto medio por día hasta hoy. */
    val dailyAverageCents: Long,
    /** El ritmo: gasto acumulado al final de cada día del periodo, desde el primero hasta hoy. */
    val pace: List<Long>,
    /** Lo mismo en el periodo anterior entero (vacío si no hubo gasto), para comparar las curvas. */
    val previousPace: List<Long>,
    /** Días que tiene el periodo (el eje del ritmo). */
    val periodDays: Int,
    /** A dónde llega el gasto al final del periodo si se sigue al mismo ritmo (media diaria × días). */
    val projectedCents: Long
) {
    /** Cuánto más (+) o menos (−) se lleva gastado que el periodo anterior al mismo día, en %. */
    val changePercent: Int?
        get() = previousSpentToDateCents?.takeIf { it > 0 }?.let { ((spentToDateCents - it) * 100 / it).toInt() }

    /** Lo que gastó el periodo anterior entero; null sin gasto. */
    val previousTotalCents: Long? get() = previousPace.lastOrNull()?.takeIf { it > 0 }

    /** Lo que quedaría de los ingresos a final de mes a este ritmo (negativo = faltaría); null sin ingresos. */
    val projectedLeftoverCents: Long? get() = incomeCents.takeIf { it > 0 }?.let { it - projectedCents }
}

const val TOP_CATEGORIES = 3

/**
 * Dinero del periodo [current] (el que contiene [today]) frente a [previous] (el anterior). Null si
 * no hay ningún movimiento en ninguno de los dos.
 */
fun moneyStats(current: MonthMovements, previous: MonthMovements?, today: LocalDate): MoneyStats? {
    if (current.occurrences.isEmpty() && previous?.occurrences.isNullOrEmpty()) return null
    val periodDays = current.period.days()
    val daysIn = ChronoUnit.DAYS.between(current.period.start, today).toInt().coerceIn(0, periodDays - 1)
    val pace = current.cumulativeSpending(daysIn + 1)
    val spent = pace.last()
    val previousPace = previous?.let { it.cumulativeSpending(it.period.days()) }.orEmpty()
        .takeIf { (it.lastOrNull() ?: 0L) > 0 }.orEmpty()
    val previousSpent = previousPace.getOrNull(daysIn.coerceAtMost(previousPace.lastIndex))?.takeIf { it > 0 }
    val untilToday = MonthMovements(current.period, current.occurrences.filter { !it.date.isAfter(today) })
    val dailyAverage = spent / (daysIn + 1)
    return MoneyStats(
        period = current.period,
        spentToDateCents = spent,
        previousSpentToDateCents = previousSpent,
        incomeCents = current.incomeCents,
        savingsRatePercent = current.savingsRatePercent,
        topCategories = untilToday.totalsByCategory(MovementType.EXPENSE).take(TOP_CATEGORIES),
        dailyAverageCents = dailyAverage,
        pace = pace,
        previousPace = previousPace,
        periodDays = periodDays,
        // Con la media exacta (no la redondeada al céntimo) para no perder céntimos por día
        projectedCents = spent * periodDays / (daysIn + 1)
    )
}

private fun SavingsPeriod.days(): Int = (ChronoUnit.DAYS.between(start, end) + 1).toInt()

/** Gasto de verdad (sin ahorro) acumulado al final de cada uno de los primeros [days] días del periodo. */
private fun MonthMovements.cumulativeSpending(days: Int): List<Long> {
    val byDay = LongArray(days)
    occurrences
        .filter { it.movement.type == MovementType.EXPENSE && !it.movement.category.isSaving }
        .forEach { occurrence ->
            val index = ChronoUnit.DAYS.between(period.start, occurrence.date).toInt()
            if (index in 0 until days) byDay[index] += occurrence.movement.amountCents
        }
    var total = 0L
    return byDay.map { total += it; total }
}

// endregion

// region Deporte

/** Un mes de entrenos: los hechos y los apuntados (los de Deporte, hechos o no). */
data class MonthWorkouts(val month: YearMonth, val done: Int, val planned: Int)

data class SportStats(
    /** Las últimas [SPORT_MONTHS] meses, del más antiguo a este. */
    val months: List<MonthWorkouts>,
    val doneThisMonth: Int,
    /** Entrenos hechos el mes pasado hasta el mismo día, para comparar. */
    val doneLastMonthToDate: Int,
    /** De los apuntados este mes hasta hoy, qué % se hicieron; null si no había ninguno. */
    val completionPercent: Int?,
    val streakWeeks: Int,
    /** Media de entrenos al mes en los meses anteriores con alguno apuntado (sin el actual); null sin historia. */
    val monthlyAverage: Double?
)

const val SPORT_MONTHS = 6

/**
 * Progresión en deporte alrededor de [today]: [events] de los últimos [SPORT_MONTHS] meses (los de la
 * categoría Deporte cuentan como entreno, ver [isWorkout]). Null si no hay ninguno en ese tiempo.
 */
fun sportStats(events: List<SyncroItem.Event>, today: LocalDate): SportStats? {
    val workouts = events.filter { it.isWorkout }
    val thisMonth = YearMonth.from(today)
    val first = thisMonth.minusMonths(SPORT_MONTHS - 1L)
    val inRange = workouts.filter { YearMonth.from(it.date) in first..thisMonth }
    if (inRange.isEmpty()) return null
    val byMonth = inRange.groupBy { YearMonth.from(it.date) }

    val months = (SPORT_MONTHS - 1 downTo 0).map { back ->
        val month = thisMonth.minusMonths(back.toLong())
        val ofMonth = byMonth[month].orEmpty()
        MonthWorkouts(month, ofMonth.count { it.isCompleted }, ofMonth.size)
    }
    val due = byMonth[thisMonth].orEmpty().filter { !it.date.isAfter(today) }
    val lastMonth = thisMonth.minusMonths(1)
    // El mismo día del mes pasado (el 31 se queda en su último día)
    val sameDayLastMonth = lastMonth.atDay(minOf(today.dayOfMonth, lastMonth.lengthOfMonth()))
    val previous = months.dropLast(1).filter { it.planned > 0 }
    return SportStats(
        months = months,
        doneThisMonth = months.last().done,
        doneLastMonthToDate = byMonth[lastMonth].orEmpty().count { it.isCompleted && !it.date.isAfter(sameDayLastMonth) },
        completionPercent = if (due.isEmpty()) null else due.count { it.isCompleted } * 100 / due.size,
        streakWeeks = workoutSummary(workouts, today)?.streakWeeks ?: 0,
        monthlyAverage = previous.takeIf { it.isNotEmpty() }?.let { list -> list.sumOf { it.done }.toDouble() / list.size }
    )
}

// endregion
