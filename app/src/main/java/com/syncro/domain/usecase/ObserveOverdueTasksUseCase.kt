package com.syncro.domain.usecase

import com.syncro.domain.model.SyncroItem
import com.syncro.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/**
 * Tareas de días anteriores a [today] que siguen sin hacer, de la más antigua a la más reciente,
 * para ofrecer en Inicio "Pasar a hoy". Las que se repiten no cuentan: ya viene su siguiente
 * repetición (como en el repaso de pendientes del asistente).
 */
class ObserveOverdueTasksUseCase @Inject constructor(
    private val repository: TaskRepository
) {
    operator fun invoke(today: LocalDate): Flow<List<SyncroItem.Task>> =
        repository.getUnfinishedTasksUntil(today.minusDays(1)).map { tasks ->
            tasks
                .filter { !it.isCompleted && it.seriesId == null && it.date.isBefore(today) }
                .sortedWith(compareBy({ it.date }, { it.time }))
        }
}
