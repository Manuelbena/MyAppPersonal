package com.syncro.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/*
 * Entrenos (solo locales, nunca se sincronizan): las rutinas del usuario y los entrenos hechos o en
 * curso, cada uno con sus ejercicios. Las series de un ejercicio van en una columna de texto
 * ([com.syncro.data.local.encodeSets]): siempre se leen y guardan juntas, con su ejercicio.
 */

@Entity(tableName = "workout_routines")
data class WorkoutRoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val position: Int
)

@Entity(
    tableName = "routine_exercises",
    foreignKeys = [ForeignKey(
        entity = WorkoutRoutineEntity::class,
        parentColumns = ["id"],
        childColumns = ["routineId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("routineId")]
)
data class RoutineExerciseEntity(
    @PrimaryKey val id: String,
    val routineId: String,
    val position: Int,
    val name: String,
    val restSeconds: Int,
    val note: String?,
    val sets: String
)

/** [startedAt]/[finishedAt] en ISO ("2026-12-02T18:30:00"): ordenan bien como texto. Sin fin = en curso. */
@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val routineId: String?,
    val eventId: String?,
    val startedAt: String,
    val finishedAt: String?
)

@Entity(
    tableName = "session_exercises",
    foreignKeys = [ForeignKey(
        entity = WorkoutSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("sessionId")]
)
data class SessionExerciseEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val position: Int,
    val name: String,
    val restSeconds: Int,
    val note: String?,
    val sets: String
)

data class RoutineWithExercises(
    @Embedded val routine: WorkoutRoutineEntity,
    @Relation(parentColumn = "id", entityColumn = "routineId")
    val exercises: List<RoutineExerciseEntity>
)

data class SessionWithExercises(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val exercises: List<SessionExerciseEntity>
)
