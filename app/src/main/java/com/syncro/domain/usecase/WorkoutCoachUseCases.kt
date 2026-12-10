package com.syncro.domain.usecase

import com.syncro.domain.model.InvalidWorkoutException
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.WorkoutCoach
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.nextPendingSet
import com.syncro.domain.model.previousSetsByExercise
import com.syncro.domain.model.toggleSet
import com.syncro.domain.repository.RestTimerRepository
import com.syncro.domain.repository.SettingsRepository
import com.syncro.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/*
 * El coach del entreno en curso: lo que toca, el descanso (guardado fuera de la pantalla para que
 * no se pierda al cambiar de pantalla) y "Hecha" desde cualquier sitio de la app.
 */

/** El entreno en curso para el coach; null sin entreno en curso o con el módulo Entrenos apagado. */
class ObserveWorkoutCoachUseCase @Inject constructor(
    private val workouts: WorkoutRepository,
    private val restTimers: RestTimerRepository,
    private val settings: SettingsRepository
) {
    operator fun invoke(): Flow<WorkoutCoach?> = combine(
        workouts.observeActiveSession(),
        workouts.observeHistory(),
        restTimers.timer,
        settings.settings
    ) { active, history, rest, appSettings ->
        if (active == null || !appSettings.modules.workouts) return@combine null
        WorkoutCoach(active, previousSetsByExercise(history), rest?.takeIf { it.sessionId == active.id })
    }
}

/** El descanso que corre ahora; uno de un entreno anterior ya no cuenta (lo filtra quien lo use). */
class ObserveRestTimerUseCase @Inject constructor(private val restTimers: RestTimerRepository) {
    operator fun invoke(): Flow<RestTimer?> = restTimers.timer
}

/** Arranca el descanso de [seconds] del entreno [sessionId]; 0 o menos lo quita (sin descanso). */
class StartRestUseCase @Inject constructor(
    private val restTimers: RestTimerRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(sessionId: String, seconds: Int) {
        if (seconds <= 0) {
            restTimers.set(null)
            return
        }
        val total = Duration.ofSeconds(seconds.toLong())
        restTimers.set(RestTimer(sessionId, Instant.now(clock).plus(total), total))
    }
}

/** −15 s / +15 s al descanso que corre; si se queda en nada, se acaba. Sin descanso no hace nada. */
class AdjustRestUseCase @Inject constructor(
    private val restTimers: RestTimerRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(deltaSeconds: Long) {
        val current = restTimers.timer.first() ?: return
        val now = Instant.now(clock)
        if (!current.isRunning(now)) return
        val endsAt = current.endsAt.plusSeconds(deltaSeconds)
        if (!endsAt.isAfter(now)) {
            restTimers.set(null)
            return
        }
        val total = current.total.plusSeconds(deltaSeconds).coerceAtLeast(Duration.between(now, endsAt))
        restTimers.set(current.copy(endsAt = endsAt, total = total))
    }
}

/** "Saltar": se acaba el descanso. */
class SkipRestUseCase @Inject constructor(private val restTimers: RestTimerRepository) {
    suspend operator fun invoke() = restTimers.set(null)
}

/**
 * "Hecha" en el coach: marca hecha la próxima serie del entreno en curso (con lo apuntado o, si no
 * hay nada, lo de la última vez) y arranca el descanso de ese ejercicio; tras la última serie no hay
 * descanso. Falla sin cambiar nada sin entreno en curso o sin series por hacer.
 * Los toques van de uno en uno: dos rápidos marcan dos series, nunca la misma dos veces.
 */
@Singleton
class CompleteNextSetUseCase @Inject constructor(
    private val workouts: WorkoutRepository,
    private val updateWorkout: UpdateWorkoutUseCase,
    private val startRest: StartRestUseCase
) {
    private val mutex = Mutex()

    suspend operator fun invoke(): Result<WorkoutSession> = mutex.withLock {
        val session = workouts.observeActiveSession().first()
            ?: return Result.failure(InvalidWorkoutException("No hay ningún entreno en curso"))
        val ref = session.nextPendingSet()
            ?: return Result.failure(InvalidWorkoutException("No quedan series por hacer"))
        val previous = previousSetsByExercise(workouts.observeHistory().first())
        val updated = session.toggleSet(ref.exerciseIndex, ref.setIndex, previous)
        updateWorkout(updated).getOrElse { return Result.failure(it) }
        val rest = if (updated.nextPendingSet() == null) 0 else session.exercises[ref.exerciseIndex].restSeconds
        startRest(session.id, rest)
        Result.success(updated)
    }
}

/**
 * Después de marcar una serie desde otro sitio (la pantalla del entreno, la tarjeta del evento):
 * si quedó hecha y aún quedan series, arranca el descanso de su ejercicio; si se desmarcó, nada.
 */
class RestAfterSetUseCase @Inject constructor(private val startRest: StartRestUseCase) {
    suspend operator fun invoke(before: WorkoutSession, after: WorkoutSession, exerciseIndex: Int, setIndex: Int) {
        val wasDone = before.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done ?: return
        val isDone = after.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done ?: return
        if (wasDone || !isDone) return
        val rest = if (after.nextPendingSet() == null) 0 else after.exercises[exerciseIndex].restSeconds
        startRest(after.id, rest)
    }
}
