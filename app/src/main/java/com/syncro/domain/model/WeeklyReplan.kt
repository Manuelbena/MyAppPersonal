package com.syncro.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

/*
 * Replanificar la semana, los lunes: cómo fue la semana pasada (hechas y pendientes) y, si algún
 * día de esta semana va a tope de eventos (ver [dayLoadOf]), pasar sus tareas a los días más
 * tranquilos. El usuario lo acepta todo o lo deja como está, como el repaso de pendientes.
 */

data class ReplanMove(val task: SyncroItem.Task, val to: LocalDate)

data class WeekReplan(
    val weekStart: LocalDate,
    val lastWeekDone: Int,
    val lastWeekPending: Int,
    val busyDays: List<LocalDate>,
    val moves: List<ReplanMove>
)

/**
 * La propuesta del lunes [today] (null otro día, o si no hay nada que mover). Las tareas que se
 * repiten no se mueven (llega otra igual); van a los días de la semana, desde hoy, que no van a tope
 * y tienen menos cosas, repartidas para no cargar uno solo.
 */
fun weekReplan(tasks: List<SyncroItem.Task>, events: List<SyncroItem.Event>, today: LocalDate): WeekReplan? {
    if (today.dayOfWeek != DayOfWeek.MONDAY) return null
    val lastWeek = today.minusWeeks(1)..today.minusDays(1)
    val lastWeekTasks = tasks.filter { it.date in lastWeek }
    val days = (0L..6L).map { today.plusDays(it) }
    val busyDays = days.filter { dayLoadOf(events, it, today)?.isOverloaded == true }
    val calmDays = days - busyDays.toSet()
    if (busyDays.isEmpty() || calmDays.isEmpty()) return null

    // Cuántas cosas tiene cada día tranquilo, para ir llenando el que menos
    val load = calmDays.associateWith { day -> events.count { it.occursOn(day) } + tasks.count { it.date == day && !it.isCompleted } }.toMutableMap()
    val moves = busyDays.flatMap { day ->
        tasks.filter { it.date == day && !it.isCompleted && it.seriesId == null }.map { task ->
            val to = load.entries.minWith(compareBy({ it.value }, { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(day, it.key)) })).key
            load[to] = load.getValue(to) + 1
            ReplanMove(task, to)
        }
    }
    if (moves.isEmpty()) return null
    return WeekReplan(today, lastWeekTasks.count { it.isCompleted }, lastWeekTasks.count { !it.isCompleted }, busyDays, moves)
}

fun replanId(weekStart: LocalDate) = "replan-$weekStart"
