package com.syncro.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Un objetivo de ahorro (solo local). Lo apartado no se guarda aquí: se suma de los movimientos. */
@Entity(tableName = "savings_targets")
data class SavingsTargetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetCents: Long,
    val emoji: String,
    val position: Int
)
