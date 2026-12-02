package com.syncro.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.syncro.data.local.entity.RoutineExerciseEntity
import com.syncro.data.local.entity.RoutineWithExercises
import com.syncro.data.local.entity.SessionExerciseEntity
import com.syncro.data.local.entity.SessionWithExercises
import com.syncro.data.local.entity.WorkoutRoutineEntity
import com.syncro.data.local.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class WorkoutDao {

    // region Rutinas

    @Transaction
    @Query("SELECT * FROM workout_routines ORDER BY position, name")
    abstract fun observeRoutines(): Flow<List<RoutineWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_routines WHERE id = :id")
    abstract suspend fun getRoutine(id: String): RoutineWithExercises?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM workout_routines")
    abstract suspend fun nextRoutinePosition(): Int

    @Query("SELECT COUNT(*) FROM workout_routines")
    abstract suspend fun countRoutines(): Int

    // Upsert y no REPLACE: un REPLACE borra la fila (y en cascada sus ejercicios) antes de insertarla
    @Upsert
    protected abstract suspend fun upsertRoutine(routine: WorkoutRoutineEntity)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    protected abstract suspend fun deleteRoutineExercises(routineId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertRoutineExercises(exercises: List<RoutineExerciseEntity>)

    /** La rutina con exactamente estos ejercicios (los que ya no están se borran). */
    @Transaction
    open suspend fun saveRoutine(routine: WorkoutRoutineEntity, exercises: List<RoutineExerciseEntity>) {
        upsertRoutine(routine)
        deleteRoutineExercises(routine.id)
        insertRoutineExercises(exercises)
    }

    /** Sus ejercicios se van en cascada; los entrenos hechos con ella se quedan en el historial. */
    @Query("DELETE FROM workout_routines WHERE id = :id")
    abstract suspend fun deleteRoutine(id: String)

    // endregion

    // region Entrenos

    /** El entreno en curso (sin terminar), si hay; si quedara más de uno, el más reciente. */
    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    abstract fun observeActiveSession(): Flow<SessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAt IS NOT NULL ORDER BY finishedAt DESC")
    abstract fun observeFinishedSessions(): Flow<List<SessionWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    abstract suspend fun getSession(id: String): SessionWithExercises?

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE finishedAt IS NOT NULL")
    abstract suspend fun countFinishedSessions(): Int

    @Upsert
    protected abstract suspend fun upsertSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM session_exercises WHERE sessionId = :sessionId")
    protected abstract suspend fun deleteSessionExercises(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertSessionExercises(exercises: List<SessionExerciseEntity>)

    @Transaction
    open suspend fun saveSession(session: WorkoutSessionEntity, exercises: List<SessionExerciseEntity>) {
        upsertSession(session)
        deleteSessionExercises(session.id)
        insertSessionExercises(exercises)
    }

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    abstract suspend fun deleteSession(id: String)

    // endregion
}
