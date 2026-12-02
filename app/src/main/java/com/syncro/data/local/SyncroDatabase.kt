package com.syncro.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.syncro.data.local.dao.BudgetDao
import com.syncro.data.local.dao.EventDao
import com.syncro.data.local.dao.MovementDao
import com.syncro.data.local.dao.SavingsTargetDao
import com.syncro.data.local.dao.NoteDao
import com.syncro.data.local.dao.RepeatSeriesDao
import com.syncro.data.local.dao.SavingsAccountDao
import com.syncro.data.local.dao.TaskDao
import com.syncro.data.local.dao.UserDao
import com.syncro.data.local.dao.WorkoutDao
import com.syncro.data.local.entity.BudgetEntity
import com.syncro.data.local.entity.EventEntity
import com.syncro.data.local.entity.MovementEntity
import com.syncro.data.local.entity.NoteEntity
import com.syncro.data.local.entity.RepeatSeriesEntity
import com.syncro.data.local.entity.SavingsAccountEntity
import com.syncro.data.local.entity.SavingsTargetEntity
import com.syncro.data.local.entity.SubtaskEntity
import com.syncro.data.local.entity.TaskEntity
import com.syncro.data.local.entity.UserEntity
import com.syncro.data.local.entity.RoutineExerciseEntity
import com.syncro.data.local.entity.SessionExerciseEntity
import com.syncro.data.local.entity.WorkoutRoutineEntity
import com.syncro.data.local.entity.WorkoutSessionEntity

@Database(
    entities = [
        TaskEntity::class, UserEntity::class, EventEntity::class, SubtaskEntity::class, NoteEntity::class,
        MovementEntity::class, BudgetEntity::class, RepeatSeriesEntity::class, SavingsAccountEntity::class,
        SavingsTargetEntity::class, WorkoutRoutineEntity::class, RoutineExerciseEntity::class,
        WorkoutSessionEntity::class, SessionExerciseEntity::class
    ],
    version = 20,
    exportSchema = false
)
abstract class SyncroDatabase : RoomDatabase() {
    abstract val taskDao: TaskDao
    abstract val userDao: UserDao
    abstract val eventDao: EventDao
    abstract val noteDao: NoteDao
    abstract val movementDao: MovementDao
    abstract val budgetDao: BudgetDao
    abstract val repeatSeriesDao: RepeatSeriesDao
    abstract val savingsAccountDao: SavingsAccountDao
    abstract val savingsTargetDao: SavingsTargetDao
    abstract val workoutDao: WorkoutDao
}
