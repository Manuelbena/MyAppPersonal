package com.syncro.presentation.workouts

import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.formatKg
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/* Textos de la sección Entrenos (puros, para poder probarlos). */

private val SPANISH = Locale("es", "ES")

/** "60 kg × 8", "× 12" (sin peso), "60 kg" (sin repeticiones) o "—". */
internal fun setText(set: WorkoutSet): String = when {
    set.weightGrams != null && set.reps != null -> "${formatKg(set.weightGrams)} kg × ${set.reps}"
    set.reps != null -> "× ${set.reps}"
    set.weightGrams != null -> "${formatKg(set.weightGrams)} kg"
    else -> "—"
}

/** "12:05" bajo la hora, "1:02:05" desde la hora: el reloj del entreno en curso. */
internal fun clockText(duration: Duration): String {
    val seconds = duration.seconds.coerceAtLeast(0)
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "52 min", "1 h 05 min": la duración de un entreno terminado. */
internal fun durationText(duration: Duration): String {
    val minutes = duration.toMinutes().coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)} min"
}

/** "1:30", "45 s", "Sin descanso". */
internal fun restText(seconds: Int): String = when {
    seconds <= 0 -> "Sin descanso"
    seconds < 60 -> "$seconds s"
    else -> "%d:%02d".format(seconds / 60, seconds % 60)
}

/** "Press banca, Press militar y 3 más" (o "Sin ejercicios todavía"). */
internal fun routinePreview(routine: WorkoutRoutine): String {
    val names = routine.exercises.map { it.name }
    return when {
        names.isEmpty() -> "Sin ejercicios todavía"
        names.size <= 3 -> names.joinToString(", ").replaceLast(", ", " y ")
        else -> names.take(2).joinToString(", ") + " y ${names.size - 2} más"
    }
}

/** "5 ejercicios · 17 series". */
internal fun routineCounts(exercises: List<WorkoutExercise>): String {
    val sets = exercises.sumOf { it.sets.size }
    val ex = if (exercises.size == 1) "1 ejercicio" else "${exercises.size} ejercicios"
    return "$ex · ${if (sets == 1) "1 serie" else "$sets series"}"
}

/** "Hoy", "Ayer", "Lunes 30 nov". */
internal fun historyDay(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Hoy"
    today.minusDays(1) -> "Ayer"
    else -> date.format(DateTimeFormatter.ofPattern("EEEE d MMM", SPANISH))
        .replace(".", "")
        .replaceFirstChar { it.titlecase(SPANISH) }
}

private fun String.replaceLast(old: String, new: String): String {
    val index = lastIndexOf(old)
    return if (index < 0) this else substring(0, index) + new + substring(index + old.length)
}
