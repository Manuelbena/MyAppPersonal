package com.syncro.presentation.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.model.EventWorkout
import com.syncro.domain.model.EventWorkoutStatus
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutLinks
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.formatVolume
import com.syncro.domain.model.personalRecords
import com.syncro.domain.model.toggleSet
import com.syncro.domain.model.withExercise
import com.syncro.domain.model.withoutExercise
import com.syncro.domain.usecase.DiscardWorkoutUseCase
import com.syncro.domain.usecase.EditEventWorkoutUseCase
import com.syncro.domain.usecase.FinishWorkoutUseCase
import com.syncro.domain.usecase.GetSettingsUseCase
import com.syncro.domain.usecase.ObserveWorkoutLinksUseCase
import com.syncro.domain.usecase.RestAfterSetUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * El entreno dentro de los eventos de Deporte (Inicio, Calendario y el formulario del evento): las
 * rutinas para elegir una, el entreno de cada evento para su tarjeta y lo que se hace en ella
 * (marcar series, cambiar kg y repeticiones, terminar). Con el módulo Entrenos apagado no hay nada.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EventWorkoutsViewModel @Inject constructor(
    observeLinks: ObserveWorkoutLinksUseCase,
    getSettings: GetSettingsUseCase,
    private val editEventWorkout: EditEventWorkoutUseCase,
    private val finishWorkout: FinishWorkoutUseCase,
    private val discardWorkout: DiscardWorkoutUseCase,
    private val restAfterSet: RestAfterSetUseCase
) : ViewModel() {

    /** Rutinas y entrenos; null con el módulo Entrenos apagado (o mientras carga). */
    val links: StateFlow<WorkoutLinks?> = getSettings()
        .map { it.modules.workouts }
        .distinctUntilChanged()
        .flatMapLatest { enabled -> if (enabled) observeLinks() else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val routines: StateFlow<List<WorkoutRoutine>> = links
        .map { it?.routines.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Avisos de una vez (otro entreno en curso, entreno guardado…) para el snackbar de la pantalla. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    /**
     * Marca o desmarca una serie; la primera que se toca empieza el entreno del evento. Al marcarla
     * hecha arranca el descanso de su ejercicio (lo enseña la barra del coach en cualquier pantalla).
     */
    fun toggleSet(workout: EventWorkout, exerciseIndex: Int, setIndex: Int) {
        if (workout.status == EventWorkoutStatus.DONE) return
        viewModelScope.launch {
            var before: WorkoutSession? = null
            editEventWorkout(workout.eventId) { session ->
                before = session
                session.toggleSet(exerciseIndex, setIndex, workout.previous)
            }
                .onSuccess { after -> before?.let { restAfterSet(it, after, exerciseIndex, setIndex) } }
                .onFailure { _messages.send(it.message ?: "No se pudo guardar") }
        }
    }

    /** Cambia un ejercicio (kg, repeticiones, series, descanso) desde su hoja. */
    fun updateExercise(eventId: String, exerciseIndex: Int, exercise: WorkoutExercise) =
        edit(eventId) { session -> session.withExercise(exerciseIndex) { exercise } }

    fun removeExercise(eventId: String, exerciseIndex: Int) =
        edit(eventId) { it.withoutExercise(exerciseIndex) }

    private fun edit(eventId: String, transform: (WorkoutSession) -> WorkoutSession) {
        viewModelScope.launch {
            editEventWorkout(eventId, transform).onFailure { _messages.send(it.message ?: "No se pudo guardar") }
        }
    }

    /**
     * Completar un evento con su entreno en curso lo termina (se queda lo hecho y el evento se marca
     * hecho); si no se marcó ninguna serie, se descarta y el evento se completa como cualquier otro
     * ([completeEvent]). Sin entreno en curso, solo [completeEvent].
     */
    fun toggleEvent(eventId: String, completeEvent: () -> Unit) {
        val workout = links.value?.let { links ->
            links.active?.takeIf { it.eventId == eventId }
        }
        if (workout == null) {
            completeEvent()
            return
        }
        viewModelScope.launch {
            if (workout.doneSetCount == 0) {
                discardWorkout(workout.id)
                completeEvent()
                return@launch
            }
            val history = links.value?.history.orEmpty()
            finishWorkout(workout.id)
                .onSuccess { done ->
                    val records = personalRecords(done, history)
                    val summary = "💪 Entreno guardado · ${done.doneSetCount} series · ${formatVolume(done.volumeGrams)}"
                    _messages.send(if (records.isEmpty()) summary else "$summary · 🏆 Récord en ${records.joinToString()}")
                }
                .onFailure { _messages.send(it.message ?: "No se pudo terminar el entreno") }
        }
    }
}
