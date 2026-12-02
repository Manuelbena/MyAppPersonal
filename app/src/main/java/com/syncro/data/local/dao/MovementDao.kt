package com.syncro.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.syncro.data.local.entity.MovementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MovementDao {
    /**
     * Los del rango [start, end] más los mensuales que empezaron antes de [end] (días desde 1970),
     * de la cuenta [accountId] o de todas si es null.
     */
    @Query(
        "SELECT * FROM movements WHERE ((date BETWEEN :start AND :end) OR (repeatsMonthly = 1 AND date <= :end)) " +
            "AND (:accountId IS NULL OR accountId = :accountId)"
    )
    fun observeForRange(start: Long, end: Long, accountId: String?): Flow<List<MovementEntity>>

    @Query("SELECT * FROM movements ORDER BY date")
    suspend fun getAll(): List<MovementEntity>

    @Query("SELECT * FROM movements ORDER BY date")
    fun observeAll(): Flow<List<MovementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovement(movement: MovementEntity)

    @Query("DELETE FROM movements WHERE id = :id")
    suspend fun deleteMovement(id: String)

    /** Las aportaciones a objetivos de ahorro (de todas las cuentas y fechas). */
    @Query("SELECT * FROM movements WHERE targetId IS NOT NULL")
    fun observeTargetContributions(): Flow<List<MovementEntity>>

    /** Al borrar un objetivo, lo apartado para él sigue siendo ahorro, pero ya sin objetivo. */
    @Query("UPDATE movements SET targetId = NULL WHERE targetId = :targetId")
    suspend fun clearTarget(targetId: String)

    @Query("SELECT COUNT(*) FROM movements")
    suspend fun count(): Int
}
