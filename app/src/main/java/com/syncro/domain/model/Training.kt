package com.syncro.domain.model

import java.time.Duration
import java.time.LocalDateTime

/*
 * Entrenos de gimnasio como en las apps de entreno (Hevy, Strong): el usuario crea sus rutinas
 * ("Empuje": press banca, press inclinado…), cada ejercicio con sus series numeradas 1, 2, 3… y en
 * cada serie los kg y las repeticiones. Al entrenar empieza una rutina (o un entreno libre), apunta
 * lo que levanta en cada serie y la marca hecha; al terminar queda en el historial y la próxima vez
 * cada serie enseña lo que hizo la anterior ("Anterior: 60 kg × 8").
 *
 * Todo es local (Room), como Ahorros: Google solo ve el evento de Deporte del calendario.
 * Los pesos van en gramos (Int) para no arrastrar decimales: 62,5 kg = 62 500 g.
 */

/**
 * Una serie: kg (en gramos) y repeticiones, vacíos hasta que se apuntan, y si ya está hecha. En el
 * cardio (cinta, bici…) se apuntan en su lugar el tiempo ([seconds]) y la distancia ([meters]).
 */
data class WorkoutSet(
    val weightGrams: Int? = null,
    val reps: Int? = null,
    val done: Boolean = false,
    val seconds: Int? = null,
    val meters: Int? = null
) {
    /** Lo que no está apuntado se toma de [last] (lo de la última vez); [done] no cambia. */
    fun filledFrom(last: WorkoutSet?): WorkoutSet = if (last == null) this else copy(
        weightGrams = weightGrams ?: last.weightGrams,
        reps = reps ?: last.reps,
        seconds = seconds ?: last.seconds,
        meters = meters ?: last.meters
    )

    /** Sin nada apuntado (ni kg, ni repeticiones, ni tiempo, ni distancia). */
    val isBlank: Boolean get() = weightGrams == null && reps == null && seconds == null && meters == null

    /** Kilos movidos en la serie (peso × repeticiones), en gramos; 0 sin peso o sin repeticiones. */
    val volumeGrams: Long get() = (weightGrams ?: 0).toLong() * (reps ?: 0)
}

/** Un ejercicio de una rutina o de un entreno, con sus series en orden (serie 1, 2, 3…). */
data class WorkoutExercise(
    val id: String,
    val name: String,
    val sets: List<WorkoutSet>,
    /** Descanso entre series: al marcar una serie hecha arranca esta cuenta atrás. */
    val restSeconds: Int = DEFAULT_REST_SECONDS,
    val note: String? = null
) {
    val doneSets: List<WorkoutSet> get() = sets.filter { it.done }
}

/** Una rutina que crea el usuario ("Empuje", "Pierna"…): sus ejercicios con las series previstas. */
data class WorkoutRoutine(
    val id: String,
    val name: String,
    val exercises: List<WorkoutExercise>,
    val position: Int = 0
)

/**
 * Un entreno: en curso ([finishedAt] null) o terminado. Sale de una rutina ([routineId]) o es libre,
 * y puede ir unido a un evento de Deporte del calendario ([eventId]), que se marca hecho al terminar.
 */
data class WorkoutSession(
    val id: String,
    val name: String,
    val routineId: String?,
    val eventId: String?,
    val startedAt: LocalDateTime,
    val finishedAt: LocalDateTime? = null,
    val exercises: List<WorkoutExercise>
) {
    val isFinished: Boolean get() = finishedAt != null
    val doneSetCount: Int get() = exercises.sumOf { it.doneSets.size }
    /** Kilos movidos en las series hechas, en gramos. */
    val volumeGrams: Long get() = exercises.sumOf { exercise -> exercise.doneSets.sumOf { it.volumeGrams } }
    /** Metros hechos en las series de cardio. */
    val doneMeters: Int get() = exercises.sumOf { exercise -> exercise.doneSets.sumOf { it.meters ?: 0 } }
    fun duration(now: LocalDateTime): Duration = Duration.between(startedAt, finishedAt ?: now).coerceAtLeast(Duration.ZERO)
}

const val DEFAULT_REST_SECONDS = 90
/** Opciones de descanso del editor (0 = sin cuenta atrás). */
val REST_OPTIONS_SECONDS = listOf(0, 30, 60, 90, 120, 150, 180, 240, 300)
/** Límites de lo que se puede apuntar, para que un dedo torpe no guarde 6000 kg. */
const val MAX_WEIGHT_GRAMS = 1_000_000
const val MAX_REPS = 999
const val MAX_SETS = 20
/** Cardio: hasta 10 horas y 300 km por serie. */
const val MAX_CARDIO_SECONDS = 10 * 3600
const val MAX_METERS = 300_000

class InvalidWorkoutException(message: String) : IllegalArgumentException(message)

/** La clave con la que se reconoce el mismo ejercicio en entrenos distintos ("Press Banca " = "press banca"). */
fun exerciseKey(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

/**
 * Lo que hizo la última vez en cada ejercicio (por nombre): las series hechas del entreno
 * terminado más reciente que lo tenga. Es la columna "Anterior" del entreno.
 */
fun previousSetsByExercise(history: List<WorkoutSession>): Map<String, List<WorkoutSet>> {
    val result = mutableMapOf<String, List<WorkoutSet>>()
    history.filter { it.isFinished }
        .sortedByDescending { it.finishedAt }
        .forEach { session ->
            session.exercises.forEach { exercise ->
                val key = exerciseKey(exercise.name)
                if (key !in result && exercise.doneSets.isNotEmpty()) result[key] = exercise.doneSets
            }
        }
    return result
}

/**
 * La mejor serie de un ejercicio en el historial (la de más peso; a igual peso, más repeticiones),
 * para marcar un récord nuevo. Null si nunca se hizo con peso.
 */
fun bestSet(history: List<WorkoutSession>, exerciseName: String): WorkoutSet? {
    val key = exerciseKey(exerciseName)
    return history.filter { it.isFinished }
        .flatMap { session -> session.exercises.filter { exerciseKey(it.name) == key }.flatMap { it.doneSets } }
        .filter { (it.weightGrams ?: 0) > 0 && (it.reps ?: 0) > 0 }
        .maxWithOrNull(compareBy({ it.weightGrams }, { it.reps }))
}

/** Ejercicios en los que [session] superó el mejor peso de [history] (récords del entreno). */
fun personalRecords(session: WorkoutSession, history: List<WorkoutSession>): List<String> =
    session.exercises.mapNotNull { exercise ->
        val heaviest = exercise.doneSets.filter { (it.reps ?: 0) > 0 }.maxOfOrNull { it.weightGrams ?: 0 } ?: return@mapNotNull null
        val previous = bestSet(history.filter { it.id != session.id }, exercise.name) ?: return@mapNotNull null
        exercise.name.takeIf { heaviest > (previous.weightGrams ?: 0) }
    }

/**
 * Un entreno nuevo a partir de una rutina: sus ejercicios y series con los kg y repeticiones
 * previstos, todo sin hacer. Si la rutina no tiene kg en una serie, se proponen los de la última vez.
 */
fun sessionFromRoutine(
    id: String,
    routine: WorkoutRoutine?,
    name: String,
    eventId: String?,
    startedAt: LocalDateTime,
    previous: Map<String, List<WorkoutSet>>,
    newId: () -> String
): WorkoutSession = WorkoutSession(
    id = id,
    name = name,
    routineId = routine?.id,
    eventId = eventId,
    startedAt = startedAt,
    exercises = routine?.exercises.orEmpty().map { exercise ->
        val last = previous[exerciseKey(exercise.name)].orEmpty()
        exercise.copy(
            id = newId(),
            sets = exercise.sets.mapIndexed { index, set ->
                val before = last.getOrNull(index)
                set.filledFrom(before).copy(done = false)
            }
        )
    }
)

/**
 * La rutina con los kg y repeticiones de lo que se hizo en [session] ("Actualizar la rutina"): cada
 * ejercicio de la rutina toma las series hechas del entreno con su mismo nombre; los que no se
 * hicieron se quedan como estaban. No añade ni quita ejercicios.
 */
fun routineUpdatedFrom(routine: WorkoutRoutine, session: WorkoutSession): WorkoutRoutine {
    val done = session.exercises.associate { exerciseKey(it.name) to it.doneSets }
    return routine.copy(
        exercises = routine.exercises.map { exercise ->
            val sets = done[exerciseKey(exercise.name)].orEmpty()
            if (sets.isEmpty()) exercise else exercise.copy(sets = sets.map { it.copy(done = false) })
        }
    )
}

/** Las series en las que cambió algo respecto a la rutina (para ofrecer actualizarla al terminar). */
fun differsFromRoutine(routine: WorkoutRoutine, session: WorkoutSession): Boolean =
    routineUpdatedFrom(routine, session) != routine

/**
 * Si el ejercicio es de cardio (cinta, bici estática, elíptica, remo, comba, correr…): se apunta
 * tiempo y distancia en vez de kg y repeticiones. Por nombre, sin tildes ni mayúsculas.
 */
fun isCardioExercise(name: String): Boolean {
    val key = stripAccents(exerciseKey(name))
    if (key.isEmpty()) return false
    return key in CARDIO_CATALOG || key.split(Regex("[^a-z]+")).any { it in CARDIO_WORDS }
}

private val CARDIO_CATALOG: Set<String> by lazy {
    EXERCISE_CATALOG.filter { it.muscle == MuscleGroup.CARDIO }.map { stripAccents(exerciseKey(it.name)) }.toSet()
}

private val CARDIO_WORDS = setOf("cinta", "correr", "carrera", "running", "trotar", "bici", "bicicleta", "eliptica", "comba", "cardio", "caminar", "andar", "spinning")

// region Texto de pesos

/** "62,5", "60", "1,25": kilos con coma y sin ceros de sobra. */
fun formatKg(grams: Int): String {
    val kilos = grams / 1000
    val rest = grams % 1000
    if (rest == 0) return kilos.toString()
    val decimals = rest.toString().padStart(3, '0').trimEnd('0')
    return "$kilos,$decimals"
}

/** "62,5" / "62.5" / "60" → gramos; null si no es un peso válido (vacío, negativo o con más de 3 decimales). */
fun parseKg(text: String): Int? {
    val clean = text.trim().replace(',', '.')
    if (clean.isEmpty() || !Regex("""\d{1,4}(\.\d{1,3})?""").matches(clean)) return null
    val parts = clean.split('.')
    val grams = parts[0].toInt() * 1000 + (parts.getOrNull(1)?.padEnd(3, '0')?.toInt() ?: 0)
    return grams.takeIf { it <= MAX_WEIGHT_GRAMS }
}

/** "12.340 kg": volumen con separador de miles, sin decimales. */
fun formatVolume(grams: Long): String {
    val kilos = grams / 1000
    return kilos.toString().reversed().chunked(3).joinToString(".").reversed() + " kg"
}

// endregion

// region Texto de cardio

/** "5", "5,2", "10,25": km con coma, como los kg (los metros van como los gramos). */
fun formatKm(meters: Int): String = formatKg(meters)

/** "5,2" / "5.2" → metros; null si no es una distancia válida. */
fun parseKm(text: String): Int? = parseKg(text)?.takeIf { it <= MAX_METERS }

/** "30 min", "1 h 05 min", "45 s": el tiempo de una serie de cardio. */
fun formatCardioTime(seconds: Int): String {
    val minutes = seconds / 60
    return when {
        seconds < 60 -> "$seconds s"
        minutes < 60 -> if (seconds % 60 == 0) "$minutes min" else "$minutes:${"%02d".format(seconds % 60)} min"
        else -> "${minutes / 60} h ${"%02d".format(minutes % 60)} min"
    }
}

/**
 * Una serie en texto: "30 min · 5 km" en el cardio, "60 kg × 8", "60 kg" o "× 8" con pesas; vacío
 * si no hay nada apuntado.
 */
fun WorkoutSet.targetText(): String {
    if (seconds != null || meters != null) {
        return listOfNotNull(
            seconds?.takeIf { it > 0 }?.let(::formatCardioTime),
            meters?.takeIf { it > 0 }?.let { "${formatKm(it)} km" }
        ).joinToString(" · ")
    }
    return when {
        weightGrams != null && weightGrams > 0 && reps != null -> "${formatKg(weightGrams)} kg × $reps"
        weightGrams != null && weightGrams > 0 -> "${formatKg(weightGrams)} kg"
        reps != null -> "× $reps"
        else -> ""
    }
}

// endregion

/**
 * "6 series · 2.400 kg · 5 km": lo hecho en un entreno. El volumen solo con pesas y los km solo con
 * cardio, para que una sesión de cinta no diga "0 kg".
 */
fun WorkoutSession.totalsText(): String = listOfNotNull(
    if (doneSetCount == 1) "1 serie" else "$doneSetCount series",
    volumeGrams.takeIf { it > 0 }?.let(::formatVolume),
    doneMeters.takeIf { it > 0 }?.let { "${formatKm(it)} km" }
).joinToString(" · ")
