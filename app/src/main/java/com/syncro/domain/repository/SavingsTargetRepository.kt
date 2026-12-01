package com.syncro.domain.repository

import com.syncro.domain.model.SavingsTarget
import kotlinx.coroutines.flow.Flow

/** Objetivos de ahorro. Solo en el móvil, como el resto de Ahorros. */
interface SavingsTargetRepository {
    fun observeTargets(): Flow<List<SavingsTarget>>
    suspend fun getAllTargets(): List<SavingsTarget>
    /** Crea o cambia un objetivo (mismo id). Uno nuevo va al final de la lista. */
    suspend fun saveTarget(target: SavingsTarget)
    suspend fun deleteTarget(id: String)
}
