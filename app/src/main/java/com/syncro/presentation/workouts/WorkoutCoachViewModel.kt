package com.syncro.presentation.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.model.WorkoutCoach
import com.syncro.domain.usecase.AdjustRestUseCase
import com.syncro.domain.usecase.CompleteNextSetUseCase
import com.syncro.domain.usecase.ObserveWorkoutCoachUseCase
import com.syncro.domain.usecase.SkipRestUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * El coach del entreno en curso, en toda la app (MainScaffold tiene uno solo): qué serie toca, el
 * descanso y "Hecha" sin tener que volver a la pantalla del entreno.
 */
@HiltViewModel
class WorkoutCoachViewModel @Inject constructor(
    observeCoach: ObserveWorkoutCoachUseCase,
    private val completeNextSet: CompleteNextSetUseCase,
    private val adjustRestUseCase: AdjustRestUseCase,
    private val skipRestUseCase: SkipRestUseCase
) : ViewModel() {

    /** null sin entreno en curso (o con el módulo Entrenos apagado). */
    val coach: StateFlow<WorkoutCoach?> = observeCoach()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Avisos de una vez (no se pudo marcar la serie…). */
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** "Hecha": la serie que toca, y arranca el descanso. */
    fun completeSet() {
        viewModelScope.launch {
            completeNextSet().onFailure { _messages.send(it.message ?: "No se pudo marcar la serie") }
        }
    }

    fun adjustRest(deltaSeconds: Long) {
        viewModelScope.launch { adjustRestUseCase(deltaSeconds) }
    }

    fun skipRest() {
        viewModelScope.launch { skipRestUseCase() }
    }
}
