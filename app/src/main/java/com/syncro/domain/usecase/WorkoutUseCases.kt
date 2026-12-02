package com.syncro.domain.usecase

import com.syncro.domain.model.InvalidWorkoutException
import com.syncro.domain.model.MAX_REPS
import com.syncro.domain.model.MAX_SETS
import com.syncro.domain.model.MAX_WEIGHT_GRAMS
import com.syncro.domain.model.RoutineTemplate
import com.syncro.domain.model.SPORT_CATEGORY
import com.syncro.domain.model.SPORT_CATEGORY_COLOR
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.isWorkout
import com.syncro.domain.model.previousSetsByExercise
import com.syncro.domain.model.routineUpdatedFrom
import com.syncro.domain.model.sessionFromRoutine
import com.syncro.domain.model.toSentenceCase
import com.syncro.domain.repository.EventRepository
import com.syncro.domain.repository.GoogleSyncRepository
import com.syncro.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject

/*
 * Entrenos: rutinas del usuario y entrenos con series (kg × repeticiones). Todo local; lo único que
 * llega a Google es el evento de Deporte del calendario, que se marca hecho (o se crea) al terminar.
 */

class ObserveRoutinesUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    operator fun invoke(): Flow<List<WorkoutRoutine>> = workouts.observeRoutines()
}

class ObserveActiveWorkoutUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    operator fun invoke(): Flow<WorkoutSession?> = workouts.observeActiveSession()
}

/** Los entrenos terminados, del más reciente al más antiguo. */
class ObserveWorkoutHistoryUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    operator fun invoke(): Flow<List<WorkoutSession>> = workouts.observeHistory()
}

/**
 * Crea una rutina (id null) o la cambia. Falla sin guardar si no tiene nombre o un número no vale;
 * los ejercicios sin nombre se descartan y los nombres se escriben como frase ("press banca" →
 * "Press banca").
 */
class SaveRoutineUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    suspend operator fun invoke(routine: WorkoutRoutine): Result<WorkoutRoutine> {
        val name = routine.name.trim().toSentenceCase()
        if (name.isBlank()) return Result.failure(InvalidWorkoutException("Ponle un nombre a la rutina"))
        val exercises = cleanExercises(routine.exercises).getOrElse { return Result.failure(it) }
        val clean = routine.copy(
            id = routine.id.ifBlank { UUID.randomUUID().toString() },
            name = name,
            exercises = exercises.map { exercise -> exercise.copy(sets = exercise.sets.map { it.copy(done = false) }) }
        )
        workouts.saveRoutine(clean)
        return Result.success(clean)
    }
}

/** Una rutina nueva copiada de una plantilla (Empuje, Tirón, Pierna, Full body), ya del usuario. */
class CreateRoutineFromTemplateUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    suspend operator fun invoke(template: RoutineTemplate): WorkoutRoutine {
        val routine = template.toRoutine(UUID.randomUUID().toString()) { UUID.randomUUID().toString() }
        workouts.saveRoutine(routine)
        return routine
    }
}

class DeleteRoutineUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    suspend operator fun invoke(id: String) = workouts.deleteRoutine(id)
}

/**
 * Empieza un entreno con una rutina ([routineId]) o libre (null), unido al evento de Deporte
 * [eventId]. Sin evento se une al entreno de hoy que aún no está hecho (el más cercano a ahora), si
 * hay. Las series vienen con los kg y repeticiones de la rutina o, si no tiene, de la última vez.
 *
 * Solo puede haber uno en curso: si ya hay uno, falla y no cambia nada (la pantalla ofrece seguirlo
 * o descartarlo).
 */
class StartWorkoutUseCase @Inject constructor(
    private val workouts: WorkoutRepository,
    private val events: EventRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(routineId: String?, eventId: String? = null): Result<WorkoutSession> {
        if (workouts.observeActiveSession().first() != null) {
            return Result.failure(InvalidWorkoutException("Ya tienes un entreno en curso"))
        }
        val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)
        val routine = routineId?.let { workouts.getRoutine(it) }
        val event = eventId?.let { events.getEventById(it) } ?: todaysWorkout(now)
        val session = sessionFromRoutine(
            id = UUID.randomUUID().toString(),
            routine = routine,
            name = routine?.name ?: event?.title ?: "Entreno libre",
            eventId = event?.id,
            startedAt = now,
            previous = previousSetsByExercise(workouts.observeHistory().first()),
            newId = { UUID.randomUUID().toString() }
        )
        workouts.saveSession(session)
        return Result.success(session)
    }

    private suspend fun todaysWorkout(now: LocalDateTime): SyncroItem.Event? =
        events.getEventsByDate(now.toLocalDate()).first()
            .filter { it.isWorkout && !it.isCompleted && it.occursOn(now.toLocalDate()) }
            .minByOrNull { kotlin.math.abs(ChronoUnit.MINUTES.between(now, it.date.atTime(it.startTime))) }
}

/** Guarda lo que se va apuntando en el entreno en curso (cada serie, cada ejercicio añadido…). */
class UpdateWorkoutUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    suspend operator fun invoke(session: WorkoutSession): Result<Unit> {
        if (session.isFinished) return Result.failure(InvalidWorkoutException("Este entreno ya está terminado"))
        val exercises = cleanExercises(session.exercises, keepBlankNames = true).getOrElse { return Result.failure(it) }
        workouts.saveSession(session.copy(exercises = exercises))
        return Result.success(Unit)
    }
}

/**
 * Termina el entreno en curso: se quedan solo las series hechas (y los ejercicios con alguna). Falla
 * sin cambiar nada si no hay ninguna hecha.
 *
 * Calendario: su evento de Deporte se marca hecho; si no tenía (o se borró), se crea uno ya hecho
 * con la hora del entreno, para que cuente en la racha y se vea en Inicio y en Google Calendar.
 * Con [updateRoutine], la rutina toma los kg y repeticiones de lo que se hizo.
 */
class FinishWorkoutUseCase @Inject constructor(
    private val workouts: WorkoutRepository,
    private val events: EventRepository,
    private val googleSync: GoogleSyncRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(sessionId: String, updateRoutine: Boolean = false): Result<WorkoutSession> {
        val session = workouts.getSession(sessionId)
            ?: return Result.failure(InvalidWorkoutException("No se encuentra el entreno"))
        if (session.isFinished) return Result.success(session)
        val exercises = session.exercises
            .filter { it.name.isNotBlank() }
            .map { exercise -> exercise.copy(sets = exercise.doneSets) }
            .filter { it.sets.isNotEmpty() }
        if (exercises.isEmpty()) {
            return Result.failure(InvalidWorkoutException("Marca al menos una serie como hecha para terminar"))
        }
        val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)
        val event = session.eventId?.let { events.getEventById(it) }
        val eventId = event?.id ?: UUID.randomUUID().toString()
        val finished = session.copy(
            finishedAt = maxOf(now, session.startedAt),
            exercises = exercises,
            eventId = eventId
        )
        workouts.saveSession(finished)

        if (updateRoutine) {
            session.routineId?.let { workouts.getRoutine(it) }?.let { routine ->
                workouts.saveRoutine(routineUpdatedFrom(routine, finished))
            }
        }

        when {
            event == null -> events.insertEvent(workoutEvent(eventId, finished))
            !event.isCompleted -> events.toggleEventCompletion(event.id)
            else -> return Result.success(finished)
        }
        // Si no hay conexión se queda pendiente y se sube después, como cualquier cambio
        googleSync.pushEvent(eventId)
        return Result.success(finished)
    }

    /** El evento de Deporte de un entreno sin evento: de la hora de empezar a la de terminar (al menos 1 min). */
    private fun workoutEvent(id: String, session: WorkoutSession): SyncroItem.Event {
        val start = session.startedAt.truncatedTo(ChronoUnit.MINUTES)
        val end = maxOf(session.finishedAt!!.truncatedTo(ChronoUnit.MINUTES), start.plusMinutes(1))
        return SyncroItem.Event(
            id = id,
            title = session.name,
            description = null,
            date = start.toLocalDate(),
            endDate = end.toLocalDate(),
            startTime = start.toLocalTime(),
            endTime = end.toLocalTime(),
            categoryText = SPORT_CATEGORY,
            categoryColor = SPORT_CATEGORY_COLOR,
            priority = null,
            subtasks = emptyList(),
            isCompleted = true,
            location = null
        )
    }
}

/** Descarta el entreno en curso sin guardarlo (no toca el calendario). */
class DiscardWorkoutUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    suspend operator fun invoke(sessionId: String) {
        val session = workouts.getSession(sessionId) ?: return
        if (!session.isFinished) workouts.deleteSession(sessionId)
    }
}

/** Borra un entreno del historial. El evento del calendario se queda (se borra desde él). */
class DeleteWorkoutUseCase @Inject constructor(private val workouts: WorkoutRepository) {
    suspend operator fun invoke(sessionId: String) = workouts.deleteSession(sessionId)
}

/**
 * Comprueba los números de los ejercicios (series, kg, repeticiones dentro de lo razonable) y
 * escribe los nombres como frase; sin [keepBlankNames] descarta los ejercicios sin nombre.
 */
private fun cleanExercises(exercises: List<WorkoutExercise>, keepBlankNames: Boolean = false): Result<List<WorkoutExercise>> {
    val kept = exercises
        .map { it.copy(name = it.name.trim().toSentenceCase(), note = it.note?.trim()?.ifBlank { null }) }
        .filter { keepBlankNames || it.name.isNotBlank() }
    kept.forEach { exercise ->
        if (exercise.sets.size > MAX_SETS) return Result.failure(InvalidWorkoutException("Como mucho $MAX_SETS series por ejercicio"))
        if (exercise.restSeconds < 0) return Result.failure(InvalidWorkoutException("El descanso no puede ser negativo"))
        exercise.sets.forEach { set -> set.validate()?.let { return Result.failure(it) } }
    }
    return Result.success(kept)
}

private fun WorkoutSet.validate(): InvalidWorkoutException? = when {
    weightGrams != null && weightGrams !in 0..MAX_WEIGHT_GRAMS -> InvalidWorkoutException("Ese peso no es válido")
    reps != null && reps !in 0..MAX_REPS -> InvalidWorkoutException("Esas repeticiones no son válidas")
    else -> null
}
