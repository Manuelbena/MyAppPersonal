package com.syncro.domain.model

import java.time.LocalDateTime

/*
 * El entreno dentro del evento: un evento de Deporte ("Gimnasio", "Pesas"…) puede llevar una rutina
 * de Entrenos (`SyncroItem.Event.routineId`). En Inicio la tarjeta del evento enseña los ejercicios
 * de esa rutina como sus subtareas, cada uno con sus series (kg × repeticiones), y se van marcando y
 * cambiando ahí mismo mientras se entrena: la primera serie que se toca empieza el entreno unido al
 * evento, y completar el evento lo termina (queda en el historial con lo que se hizo).
 *
 * Qué se ve depende de en qué punto está:
 * - [EventWorkoutStatus.PLANNED]: aún sin empezar, la rutina con los kg de la última vez.
 * - [EventWorkoutStatus.IN_PROGRESS]: el entreno en curso de este evento, tal como va.
 * - [EventWorkoutStatus.DONE]: el entreno terminado de este evento, con las series que se hicieron.
 */

enum class EventWorkoutStatus { PLANNED, IN_PROGRESS, DONE }

/** El entreno de un evento tal como se ve en su tarjeta. */
data class EventWorkout(
    val eventId: String,
    val status: EventWorkoutStatus,
    /** Los ejercicios con sus series: los de la rutina si no ha empezado, si no los del entreno. */
    val session: WorkoutSession,
    /** "Anterior" de cada ejercicio, por [exerciseKey]: lo que vale una serie que se marca sin escribir nada. */
    val previous: Map<String, List<WorkoutSet>>
) {
    val doneSets: Int get() = session.exercises.sumOf { it.doneSets.size }
    val totalSets: Int get() = session.exercises.sumOf { it.sets.size }
    val exercises: List<WorkoutExercise> get() = session.exercises
}

/**
 * Las rutinas y los entrenos guardados, de los que sale el entreno de cada evento con [workoutFor].
 * [history] son los terminados (del más reciente al más antiguo).
 */
data class WorkoutLinks(
    val routines: List<WorkoutRoutine>,
    val active: WorkoutSession?,
    val history: List<WorkoutSession>
) {
    private val routinesById = routines.associateBy { it.id }
    val previous: Map<String, List<WorkoutSet>> = previousSetsByExercise(history)

    fun routine(id: String?): WorkoutRoutine? = id?.let(routinesById::get)

    /**
     * El entreno de [event]: el que está en curso unido a él, si no el terminado, si no el de su rutina
     * aún sin empezar. Null si no tiene nada de eso (un evento normal, o su rutina se borró).
     */
    fun workoutFor(event: SyncroItem.Event): EventWorkout? {
        active?.takeIf { it.eventId == event.id }?.let {
            return EventWorkout(event.id, EventWorkoutStatus.IN_PROGRESS, it, previous)
        }
        history.firstOrNull { it.eventId == event.id }?.let {
            return EventWorkout(event.id, EventWorkoutStatus.DONE, it, previous)
        }
        // Un entreno ya hecho sin entreno guardado (se marcó a mano): no hay series que enseñar
        if (event.isCompleted) return null
        val routine = routine(event.routineId) ?: return null
        // Los ids de los ejercicios, los de la rutina (sessionFromRoutine pide uno por ejercicio, en orden)
        val exerciseIds = routine.exercises.map { it.id }.iterator()
        val planned = sessionFromRoutine(
            id = "",
            routine = routine,
            name = routine.name,
            eventId = event.id,
            startedAt = LocalDateTime.MIN,
            previous = previous,
            newId = { exerciseIds.next() }
        )
        return EventWorkout(event.id, EventWorkoutStatus.PLANNED, planned, previous)
    }
}

/**
 * Marca (o desmarca) la serie [setIndex] del ejercicio [exerciseIndex]. Si se marca sin haber escrito
 * kg o repeticiones, valen los de la última vez (lo que se ve en gris), como en la pantalla del entreno.
 */
fun WorkoutSession.toggleSet(
    exerciseIndex: Int,
    setIndex: Int,
    previous: Map<String, List<WorkoutSet>>
): WorkoutSession {
    val exercise = exercises.getOrNull(exerciseIndex) ?: return this
    return withExercise(exerciseIndex) { it.toggleSet(setIndex, previous[exerciseKey(exercise.name)]) }
}

/** Lo mismo en un ejercicio suelto; [previous] son sus series de la última vez. */
fun WorkoutExercise.toggleSet(setIndex: Int, previous: List<WorkoutSet>?): WorkoutExercise {
    if (setIndex !in sets.indices) return this
    val last = previous?.getOrNull(setIndex)
    return copy(sets = sets.mapIndexed { j, s ->
        when {
            j != setIndex -> s
            s.done -> s.copy(done = false)
            // Sin escribir nada, vale lo de la última vez
            else -> s.copy(weightGrams = s.weightGrams ?: last?.weightGrams, reps = s.reps ?: last?.reps, done = true)
        }
    })
}

/** El entreno con el ejercicio [index] cambiado por [transform]; igual si no existe. */
fun WorkoutSession.withExercise(index: Int, transform: (WorkoutExercise) -> WorkoutExercise): WorkoutSession =
    if (index !in exercises.indices) this
    else copy(exercises = exercises.mapIndexed { i, e -> if (i == index) transform(e) else e })

/** El entreno sin el ejercicio [index]. */
fun WorkoutSession.withoutExercise(index: Int): WorkoutSession =
    if (index !in exercises.indices) this
    else copy(exercises = exercises.filterIndexed { i, _ -> i != index })

/**
 * La rutina que encaja con el título de un evento nuevo ("Pierna en el gym" → la rutina "Pierna"):
 * la de nombre más largo que aparece entera en el título, sin mirar mayúsculas ni acentos. Null si
 * ninguna.
 */
fun routineForTitle(title: String, routines: List<WorkoutRoutine>): WorkoutRoutine? {
    val words = matchWords(title)
    if (words.isBlank()) return null
    return routines
        .filter { routine ->
            val name = matchWords(routine.name)
            name.isNotBlank() && Regex("(^| )${Regex.escape(name)}( |$)").containsMatchIn(words)
        }
        .maxByOrNull { it.name.length }
}

/** Las palabras de un texto en minúsculas, sin tildes y separadas por un espacio ("Gym: PIERNA" → "gym pierna"). */
private fun matchWords(text: String): String =
    normalizeForMatch(text).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
