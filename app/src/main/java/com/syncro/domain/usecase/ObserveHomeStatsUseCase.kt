package com.syncro.domain.usecase

import com.syncro.domain.model.HomeStats
import com.syncro.domain.model.MoneyStats
import com.syncro.domain.model.SPORT_MONTHS
import com.syncro.domain.model.STREAK_LOOKBACK_DAYS
import com.syncro.domain.model.SportStats
import com.syncro.domain.model.moneyStats
import com.syncro.domain.model.organizationStats
import com.syncro.domain.model.sportStats
import com.syncro.domain.model.weekStartOf
import com.syncro.domain.repository.EventRepository
import com.syncro.domain.repository.SettingsRepository
import com.syncro.domain.repository.TaskRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/**
 * Las estadísticas del final de Inicio alrededor de [today] (ver [HomeStats]). Null si están
 * apagadas en Ajustes > Inicio. Dinero sale de la cuenta activa de Ahorros y solo con el módulo
 * Ahorros; deporte (eventos de Deporte de los últimos meses), solo con el módulo Entrenos.
 */
class ObserveHomeStatsUseCase @Inject constructor(
    private val settings: SettingsRepository,
    private val tasks: TaskRepository,
    private val events: EventRepository,
    private val getMonthMovements: GetMonthMovementsUseCase,
    private val observeAccounts: ObserveSavingsAccountsUseCase
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(today: LocalDate): Flow<HomeStats?> =
        settings.settings
            .map { Triple(it.home.showStats, it.modules.savings, it.modules.workouts) }
            .distinctUntilChanged()
            .flatMapLatest { (show, savingsOn, workoutsOn) ->
                if (!show) return@flatMapLatest flowOf(null)
                val monday = weekStartOf(today)
                val sunday = monday.plusDays(6)
                val thisMonth = YearMonth.from(today)
                val firstSportDay = thisMonth.minusMonths(SPORT_MONTHS - 1L).atDay(1)
                // Hasta fin de mes (lo apuntado cuenta) y, para la racha de semanas, el domingo
                val lastSportDay = maxOf(thisMonth.atEndOfMonth(), sunday)
                val organization = combine(
                    tasks.getTasksInRange(minOf(today.minusDays(STREAK_LOOKBACK_DAYS), monday.minusWeeks(1)), sunday),
                    events.getEventsInRange(monday, sunday)
                ) { taskList, eventList -> organizationStats(taskList, eventList, today) }
                val money = if (savingsOn) money(today) else flowOf(null)
                val sport = if (workoutsOn) {
                    events.getEventsInRange(firstSportDay, lastSportDay).map { sportStats(it, today) }
                } else flowOf<SportStats?>(null)
                combine(organization, money, sport) { o, m, s -> HomeStats(o, m, s) }
            }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun money(today: LocalDate): Flow<MoneyStats?> =
        observeAccounts()
            .map { it.active.id }
            .distinctUntilChanged()
            .flatMapLatest { accountId ->
                getMonthMovements(today, accountId).flatMapLatest { current ->
                    getMonthMovements(current.period.start.minusDays(1), accountId).map { previous ->
                        moneyStats(current, previous, today)
                    }
                }
            }
}
