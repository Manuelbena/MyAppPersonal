package com.syncro.data.repository

import com.syncro.data.local.dao.SavingsTargetDao
import com.syncro.data.local.entity.SavingsTargetEntity
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.repository.SavingsTargetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SavingsTargetRepositoryImpl @Inject constructor(
    private val dao: SavingsTargetDao
) : SavingsTargetRepository {

    override fun observeTargets(): Flow<List<SavingsTarget>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAllTargets(): List<SavingsTarget> = dao.getAll().map { it.toDomain() }

    override suspend fun saveTarget(target: SavingsTarget) {
        require(target.id.isNotBlank()) { "El objetivo necesita un id" }
        // Al cambiarlo conserva su sitio; uno nuevo va al final
        val position = dao.getAll().firstOrNull { it.id == target.id }?.position ?: dao.nextPosition()
        dao.save(SavingsTargetEntity(target.id, target.name, target.targetCents, target.emoji, position))
    }

    override suspend fun deleteTarget(id: String) = dao.delete(id)

    private fun SavingsTargetEntity.toDomain() = SavingsTarget(id, name, targetCents, emoji, position)
}
