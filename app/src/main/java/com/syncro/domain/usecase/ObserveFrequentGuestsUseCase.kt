package com.syncro.domain.usecase

import com.syncro.domain.model.frequentGuestEmails
import com.syncro.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Los correos con los que más se comparten eventos (la pareja, normalmente), para invitar con un
 * toque desde el formulario. Salen de los propios eventos: no hay una agenda aparte que mantener.
 */
class ObserveFrequentGuestsUseCase @Inject constructor(
    private val repository: EventRepository
) {
    operator fun invoke(): Flow<List<String>> =
        repository.observeRecentGuestLists().map { frequentGuestEmails(it) }
}
