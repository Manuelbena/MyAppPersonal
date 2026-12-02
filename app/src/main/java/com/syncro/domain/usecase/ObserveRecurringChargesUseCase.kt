package com.syncro.domain.usecase

import com.syncro.domain.model.RecurringCharges
import com.syncro.domain.model.recurringCharges
import com.syncro.domain.repository.MovementRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Los cargos fijos de todas las cuentas (marcados como mensuales o que se repiten), al día. */
class ObserveRecurringChargesUseCase @Inject constructor(
    private val movements: MovementRepository,
    private val clock: Clock
) {
    operator fun invoke(): Flow<RecurringCharges> =
        movements.observeAllMovements().map { recurringCharges(it, LocalDate.now(clock)) }
}
