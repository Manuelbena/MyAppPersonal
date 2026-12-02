package com.syncro.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/*
 * Entrenos: los eventos de la categoría Deporte (gimnasio, correr, pádel…). Cuenta como hecho un
 * entreno marcado como completado: es lo que el usuario confirma, no lo que tenía apuntado.
 *
 * Con ellos se cuentan la racha de semanas seguidas entrenando (Inicio), cuántas veces entrenó la
 * semana pasada (el resumen del lunes del asistente) y si lleva días sin moverse (un aviso amable).
 */

/** La categoría de los entrenos (la misma de las sugerencias por título y los avisos por categoría). */
const val SPORT_CATEGORY = "Deporte"

/** Su color (el de la categoría en el formulario y al bajar de Google), para los eventos que crea un entreno. */
val SPORT_CATEGORY_COLOR = ArgbColor(0xFFEC4899)

/** Hasta dónde se mira hacia atrás para la racha; una más larga se muestra como este número. */
const val WORKOUT_STREAK_LOOKBACK_WEEKS = 26L

val SyncroItem.Event.isWorkout: Boolean get() = categoryText.trim().equals(SPORT_CATEGORY, ignoreCase = true)

/** El lunes de la semana de [date]. */
fun weekStartOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/**
 * Cómo van los entrenos: los de esta semana (hechos de apuntados) y la racha de semanas seguidas
 * con al menos uno hecho.
 */
data class WorkoutSummary(
    val doneThisWeek: Int,
    val plannedThisWeek: Int,
    val streakWeeks: Int,
    /** El próximo entreno apuntado sin hacer, de hoy en adelante (para decir cuándo toca). */
    val next: SyncroItem.Event?,
    /** El título que más se repite en los entrenos ("Gimnasio"), para proponerlo en un hueco libre. */
    val usualTitle: String = SPORT_CATEGORY
)

/**
 * Los entrenos alrededor de [today]. La racha son las semanas seguidas (de lunes a domingo) con
 * algún entreno hecho; la de esta semana solo suma cuando ya hay uno, así que un lunes sin haber
 * ido aún no la rompe (como la racha de tareas con el día de hoy). Null si no hay ningún entreno
 * apuntado en el tiempo que se mira: no hay nada que contar.
 */
fun workoutSummary(events: List<SyncroItem.Event>, today: LocalDate): WorkoutSummary? {
    val workouts = events.filter { it.isWorkout }
    if (workouts.isEmpty()) return null
    val thisWeek = weekStartOf(today)
    val inThisWeek = workouts.filter { weekStartOf(it.date) == thisWeek }
    val doneWeeks = workouts.filter { it.isCompleted }.map { weekStartOf(it.date) }.toSet()

    var streak = 0
    var week = thisWeek
    val oldest = thisWeek.minusWeeks(WORKOUT_STREAK_LOOKBACK_WEEKS)
    while (!week.isBefore(oldest)) {
        when {
            week in doneWeeks -> streak++
            week == thisWeek -> Unit // aún hay tiempo esta semana
            else -> break
        }
        week = week.minusWeeks(1)
    }

    return WorkoutSummary(
        doneThisWeek = inThisWeek.count { it.isCompleted },
        plannedThisWeek = inThisWeek.size,
        streakWeeks = streak,
        next = workouts
            .filter { !it.isCompleted && !it.date.isBefore(today) }
            .minWithOrNull(compareBy({ it.date }, { it.startTime })),
        usualTitle = workouts.groupingBy { it.title.trim() }.eachCount().maxByOrNull { it.value }?.key ?: SPORT_CATEGORY
    )
}

/** Cuántos entrenos se hicieron en la semana que acaba en [weekEnd] (domingo). */
fun workoutsDoneInWeek(events: List<SyncroItem.Event>, weekEnd: LocalDate): Int {
    val start = weekEnd.minusDays(6)
    return events.count { it.isWorkout && it.isCompleted && !it.date.isBefore(start) && !it.date.isAfter(weekEnd) }
}

/** Días sin entrenar a partir de los que el asistente lo comenta. */
const val WORKOUT_NUDGE_DAYS = 5L

/** Hasta dónde se mira para saber si el usuario suele entrenar (si no, no se le dice nada). */
const val WORKOUT_HABIT_LOOKBACK_DAYS = 30L

/**
 * "Llevas 5 días sin entrenar": el último entreno hecho fue hace [daysSince] días. Se dice una vez
 * por parón (el id va con [lastWorkout]) y el día en que se cumplen los [WORKOUT_NUDGE_DAYS].
 */
data class WorkoutNudge(val lastWorkout: LocalDate, val daysSince: Long) {
    val date: LocalDate get() = lastWorkout.plusDays(WORKOUT_NUDGE_DAYS)
}

/**
 * Si conviene animar a moverse: el usuario suele entrenar (alguno hecho en los últimos
 * [WORKOUT_HABIT_LOOKBACK_DAYS] días), el último fue hace [WORKOUT_NUDGE_DAYS] días o más y no tiene
 * ninguno apuntado para hoy (si ya lo tiene, no hace falta decírselo). Null en otro caso: a quien no
 * hace deporte no se le insiste.
 */
fun workoutNudge(events: List<SyncroItem.Event>, today: LocalDate): WorkoutNudge? {
    val workouts = events.filter { it.isWorkout }
    val last = workouts
        .filter { it.isCompleted && !it.date.isAfter(today) && !it.date.isBefore(today.minusDays(WORKOUT_HABIT_LOOKBACK_DAYS)) }
        .maxOfOrNull { it.date }
        ?: return null
    val days = ChronoUnit.DAYS.between(last, today)
    if (days < WORKOUT_NUDGE_DAYS) return null
    if (workouts.any { it.date == today && !it.isCompleted }) return null
    return WorkoutNudge(last, days)
}
