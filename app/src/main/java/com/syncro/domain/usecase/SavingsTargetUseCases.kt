package com.syncro.domain.usecase

import com.syncro.domain.model.InvalidSavingsTargetException
import com.syncro.domain.model.MAX_AMOUNT_CENTS
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.SavingsTargetProgress
import com.syncro.domain.model.TARGET_EMOJIS
import com.syncro.domain.model.targetProgress
import com.syncro.domain.model.toSentenceCase
import com.syncro.domain.repository.MovementRepository
import com.syncro.domain.repository.SavingsTargetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** Los objetivos de ahorro con lo apartado hasta hoy para cada uno. */
class ObserveSavingsTargetsUseCase @Inject constructor(
    private val targets: SavingsTargetRepository,
    private val movements: MovementRepository,
    private val clock: Clock
) {
    operator fun invoke(): Flow<List<SavingsTargetProgress>> =
        combine(targets.observeTargets(), movements.observeTargetContributions()) { all, contributions ->
            targetProgress(all, contributions, LocalDate.now(clock))
        }
}

/** Crea un objetivo (sin [id]) o lo cambia. Falla sin guardar si no tiene nombre o la meta no vale. */
class SaveSavingsTargetUseCase @Inject constructor(
    private val targets: SavingsTargetRepository
) {
    suspend operator fun invoke(name: String, targetCents: Long, emoji: String, id: String? = null): Result<SavingsTarget> {
        val clean = name.trim().toSentenceCase()
        if (clean.isBlank()) return Result.failure(InvalidSavingsTargetException("Ponle un nombre al objetivo"))
        if (targetCents !in 1..MAX_AMOUNT_CENTS) return Result.failure(InvalidSavingsTargetException("Introduce una meta mayor que 0"))
        val target = SavingsTarget(
            id = id ?: UUID.randomUUID().toString(),
            name = clean,
            targetCents = targetCents,
            emoji = emoji.takeIf { it in TARGET_EMOJIS } ?: TARGET_EMOJIS.first()
        )
        targets.saveTarget(target)
        return Result.success(target)
    }
}

/**
 * Borra un objetivo. Lo apartado para él no se borra (es dinero que ya salió de la cuenta): sigue
 * siendo "Ahorro e inversión", solo que sin objetivo.
 */
class DeleteSavingsTargetUseCase @Inject constructor(
    private val targets: SavingsTargetRepository,
    private val movements: MovementRepository
) {
    suspend operator fun invoke(id: String) {
        movements.clearTarget(id)
        targets.deleteTarget(id)
    }
}
