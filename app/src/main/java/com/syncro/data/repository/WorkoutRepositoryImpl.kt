package com.syncro.data.repository

import com.syncro.data.local.dao.WorkoutDao
import com.syncro.data.local.decodeSets
import com.syncro.data.local.encodeSets
import com.syncro.data.local.entity.RoutineExerciseEntity
import com.syncro.data.local.entity.RoutineWithExercises
import com.syncro.data.local.entity.SessionExerciseEntity
import com.syncro.data.local.entity.SessionWithExercises
import com.syncro.data.local.entity.WorkoutRoutineEntity
import com.syncro.data.local.entity.WorkoutSessionEntity
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkoutRepositoryImpl @Inject constructor(
    private val dao: WorkoutDao
) : WorkoutRepository {

    override fun observeRoutines(): Flow<List<WorkoutRoutine>> = dao.observeRoutines().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getRoutine(id: String): WorkoutRoutine? = dao.getRoutine(id)?.toDomain()

    override suspend fun saveRoutine(routine: WorkoutRoutine) {
        require(routine.id.isNotBlank()) { "La rutina necesita un id" }
        // Al cambiarla conserva su sitio; una nueva va al final
        val position = dao.getRoutine(routine.id)?.routine?.position ?: dao.nextRoutinePosition()
        dao.saveRoutine(
            WorkoutRoutineEntity(routine.id, routine.name, position),
            routine.exercises.mapIndexed { index, exercise ->
                RoutineExerciseEntity(exercise.id, routine.id, index, exercise.name, exercise.restSeconds, exercise.note, encodeSets(exercise.sets))
            }
        )
    }

    override suspend fun deleteRoutine(id: String) = dao.deleteRoutine(id)

    override fun observeActiveSession(): Flow<WorkoutSession?> = dao.observeActiveSession().map { it?.toDomain() }

    override fun observeHistory(): Flow<List<WorkoutSession>> = dao.observeFinishedSessions().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getSession(id: String): WorkoutSession? = dao.getSession(id)?.toDomain()

    override suspend fun saveSession(session: WorkoutSession) {
        require(session.id.isNotBlank()) { "El entreno necesita un id" }
        dao.saveSession(
            WorkoutSessionEntity(
                id = session.id,
                name = session.name,
                routineId = session.routineId,
                eventId = session.eventId,
                startedAt = session.startedAt.toString(),
                finishedAt = session.finishedAt?.toString()
            ),
            session.exercises.mapIndexed { index, exercise ->
                SessionExerciseEntity(exercise.id, session.id, index, exercise.name, exercise.restSeconds, exercise.note, encodeSets(exercise.sets))
            }
        )
    }

    override suspend fun deleteSession(id: String) = dao.deleteSession(id)

    override suspend fun countSaved(): Int = dao.countRoutines() + dao.countFinishedSessions()

    private fun RoutineWithExercises.toDomain() = WorkoutRoutine(
        id = routine.id,
        name = routine.name,
        position = routine.position,
        // @Relation no garantiza el orden: se ordena por la posición guardada
        exercises = exercises.sortedBy { it.position }.map {
            WorkoutExercise(it.id, it.name, decodeSets(it.sets), it.restSeconds, it.note)
        }
    )

    private fun SessionWithExercises.toDomain() = WorkoutSession(
        id = session.id,
        name = session.name,
        routineId = session.routineId,
        eventId = session.eventId,
        startedAt = LocalDateTime.parse(session.startedAt),
        finishedAt = session.finishedAt?.let(LocalDateTime::parse),
        exercises = exercises.sortedBy { it.position }.map {
            WorkoutExercise(it.id, it.name, decodeSets(it.sets), it.restSeconds, it.note)
        }
    )
}
