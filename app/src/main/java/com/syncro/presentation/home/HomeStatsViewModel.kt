package com.syncro.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.model.HomeStats
import com.syncro.domain.usecase.ObserveHomeStatsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/**
 * Las estadísticas del final de Inicio. Tienen su propio ViewModel (como el correo): son otra
 * fuente de datos y llegan después del resto sin frenar la pantalla. Siguen al "hoy" de Inicio.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeStatsViewModel @Inject constructor(
    observeStats: ObserveHomeStatsUseCase
) : ViewModel() {

    private val today = MutableStateFlow<LocalDate?>(null)

    /** null mientras carga o si están apagadas en Ajustes > Inicio. */
    val stats: StateFlow<HomeStats?> = today
        .filterNotNull()
        .flatMapLatest { observeStats(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setToday(date: LocalDate) {
        today.value = date
    }
}
