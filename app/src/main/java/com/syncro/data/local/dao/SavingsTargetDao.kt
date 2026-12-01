package com.syncro.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.syncro.data.local.entity.SavingsTargetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavingsTargetDao {
    @Query("SELECT * FROM savings_targets ORDER BY position, name")
    fun observeAll(): Flow<List<SavingsTargetEntity>>

    @Query("SELECT * FROM savings_targets ORDER BY position, name")
    suspend fun getAll(): List<SavingsTargetEntity>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM savings_targets")
    suspend fun nextPosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(target: SavingsTargetEntity)

    @Query("DELETE FROM savings_targets WHERE id = :id")
    suspend fun delete(id: String)
}
