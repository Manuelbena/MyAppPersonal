package com.syncro.presentation.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.model.RoutineTemplate
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.personalRecords
import com.syncro.domain.model.previousSetsByExercise
import com.syncro.domain.usecase.AdjustRestUseCase
import com.syncro.domain.usecase.CreateRoutineFromTemplateUseCase
import com.syncro.domain.usecase.DeleteRoutineUseCase
import com.syncro.domain.usecase.DeleteWorkoutUseCase
import com.syncro.domain.usecase.DiscardWorkoutUseCase
import com.syncro.domain.usecase.FinishWorkoutUseCase
import com.syncro.domain.usecase.ObserveActiveWorkoutUseCase
import com.syncro.domain.usecase.ObserveRestTimerUseCase
import com.syncro.domain.usecase.ObserveRoutinesUseCase
import com.syncro.domain.usecase.ObserveWorkoutHistoryUseCase
import com.syncro.domain.usecase.SaveRoutineUseCase
import com.syncro.domain.usecase.SkipRestUseCase
import com.syncro.domain.usecase.StartRestUseCase
import com.syncro.domain.usecase.StartWorkoutUseCase
import com.syncro.domain.usecase.StartEventWorkoutUseCase
import com.syncro.domain.usecase.UpdateWorkoutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WorkoutsUiState(
    val routines: List<WorkoutRoutine>,
    /** El entreno en curso tal como se está editando (puede ir unos milisegundos por delante de Room). */
    val active: WorkoutSession?,
    val history: List<WorkoutSession>,
    /** "Anterior" de cada ejercicio, por [com.syncro.domain.model.exerciseKey]. */
    val previous: Map<String, List<WorkoutSet>>,
    /** Nombres de ejercicio ya usados, para el buscador. */
    val usedExercises: List<String>
)

/** Lo que se enseña al terminar un entreno. */
data class FinishedWorkout(val session: WorkoutSession, val records: List<String>)

@HiltViewModel
class WorkoutsViewModel @Inject constructor(
    observeRoutines: ObserveRoutinesUseCase,
    observeActive: ObserveActiveWorkoutUseCase,
    observeHistory: ObserveWorkoutHistoryUseCase,
    private val saveRoutineUseCase: SaveRoutineUseCase,
    private val createFromTemplate: CreateRoutineFromTemplateUseCase,
    private val deleteRoutineUseCase: DeleteRoutineUseCase,
    private val startWorkoutUseCase: StartWorkoutUseCase,
    private val startEventWorkoutUseCase: StartEventWorkoutUseCase,
    private val updateWorkoutUseCase: UpdateWorkoutUseCase,
    private val finishWorkoutUseCase: FinishWorkoutUseCase,
    private val discardWorkoutUseCase: DiscardWorkoutUseCase,
    private val deleteWorkoutUseCase: DeleteWorkoutUseCase,
    // El descanso, guardado fuera de la pantalla: lo comparten la pantalla del entreno y la barra del coach
    observeRestTimer: ObserveRestTimerUseCase,
    private val startRestUseCase: StartRestUseCase,
    private val adjustRestUseCase: AdjustRestUseCase,
    private val skipRestUseCase: SkipRestUseCase
) : ViewModel() {

    /** El descanso que corre (la pantalla solo lo enseña si es de su entreno). */
    val rest: StateFlow<RestTimer?> = observeRestTimer()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // El entreno en curso se edita aquí y se guarda detrás (cada serie, cada número): la pantalla
    // nunca espera a Room mientras se escribe
    private val draft = MutableStateFlow<WorkoutSession?>(null)
    private var draftLoaded = false
    private var pendingSave: Job? = null
    // Uno descartado puede llegar aún de Room un instante antes de borrarse: no debe volver a abrirse
    private var discardedId: String? = null

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Mensajes de una vez (validaciones, errores) para el snackbar. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val _finished = MutableStateFlow<FinishedWorkout?>(null)
    val finished: StateFlow<FinishedWorkout?> = _finished

    init {
        viewModelScope.launch {
            observeActive().collect { stored ->
                // Room manda cuando empieza o acaba uno; mientras se edita, manda el borrador
                if (stored != null && stored.id == discardedId) return@collect
                val current = draft.value
                if (!draftLoaded || stored?.id != current?.id) draft.value = stored
                draftLoaded = true
            }
        }
    }

    /** null mientras carga. */
    val uiState: StateFlow<WorkoutsUiState?> =
        combine(observeRoutines(), draft, observeHistory()) { routines, active, history ->
            WorkoutsUiState(
                routines = routines,
                active = active,
                history = history,
                previous = previousSetsByExercise(history),
                usedExercises = (routines.flatMap { r -> r.exercises.map { it.name } } +
                    history.flatMap { s -> s.exercises.map { it.name } }).distinct()
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // region Rutinas

    /** Guarda la rutina; [onSaved] solo si se pudo (si no, el motivo sale en [messages]). */
    fun saveRoutine(routine: WorkoutRoutine, onSaved: () -> Unit) {
        viewModelScope.launch {
            saveRoutineUseCase(routine)
                .onSuccess { onSaved() }
                .onFailure { _messages.send(it.message ?: "No se pudo guardar la rutina") }
        }
    }

    fun addTemplate(template: RoutineTemplate) {
        viewModelScope.launch {
            createFromTemplate(template)
            _messages.send("Rutina «${template.title}» añadida: cámbiala a tu gusto")
        }
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch { deleteRoutineUseCase(id) }
    }

    // endregion

    // region Entreno en curso

    /** Empieza un entreno; [onStarted] cuando ya existe (para abrir su página). */
    fun start(routineId: String?, eventId: String?, onStarted: () -> Unit) {
        viewModelScope.launch {
            startWorkoutUseCase(routineId, eventId)
                .onSuccess { session ->
                    draft.value = session
                    onStarted()
                }
                .onFailure { _messages.send(it.message ?: "No se pudo empezar el entreno") }
        }
    }

    /**
     * Empieza la rutina del evento [eventId] (abierto desde su tarjeta). Si no tiene rutina o ya hay
     * un entreno en curso no hace nada ni avisa: la pantalla enseña lo de siempre.
     */
    fun startForEvent(eventId: String, onStarted: () -> Unit) {
        viewModelScope.launch {
            startEventWorkoutUseCase(eventId).onSuccess { session ->
                draft.value = session
                onStarted()
            }
        }
    }

    /** Cambia el entreno en curso y lo guarda (el último cambio gana). */
    fun edit(transform: (WorkoutSession) -> WorkoutSession) {
        val updated = draft.value?.let(transform) ?: return
        draft.value = updated
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch {
            updateWorkoutUseCase(updated).onFailure { _messages.send(it.message ?: "No se pudo guardar") }
        }
    }

    fun finish(updateRoutine: Boolean) {
        val session = draft.value ?: return
        viewModelScope.launch {
            // Lo último que se escribió, guardado antes de terminar
            pendingSave?.join()
            updateWorkoutUseCase(session)
            val history = uiState.value?.history.orEmpty()
            finishWorkoutUseCase(session.id, updateRoutine)
                .onSuccess { done ->
                    draft.value = null
                    _finished.value = FinishedWorkout(done, personalRecords(done, history))
                }
                .onFailure { _messages.send(it.message ?: "No se pudo terminar el entreno") }
        }
    }

    fun discard() {
        val session = draft.value ?: return
        discardedId = session.id
        pendingSave?.cancel()
        draft.value = null
        viewModelScope.launch { discardWorkoutUseCase(session.id) }
    }

    /** Arranca el descanso del entreno en curso; 0 lo quita (tras la última serie). */
    fun startRest(seconds: Int) {
        val session = draft.value ?: return
        viewModelScope.launch { startRestUseCase(session.id, seconds) }
    }

    fun adjustRest(deltaSeconds: Long) {
        viewModelScope.launch { adjustRestUseCase(deltaSeconds) }
    }

    fun skipRest() {
        viewModelScope.launch { skipRestUseCase() }
    }

    fun dismissFinished() = _finished.update { null }

    // endregion

    fun deleteWorkout(id: String) {
        viewModelScope.launch { deleteWorkoutUseCase(id) }
    }
}
