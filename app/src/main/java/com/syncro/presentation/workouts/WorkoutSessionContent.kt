package com.syncro.presentation.workouts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.differsFromRoutine
import com.syncro.domain.model.exerciseKey
import com.syncro.domain.model.isCardioExercise
import com.syncro.domain.model.formatVolume
import com.syncro.domain.model.formatKm
import com.syncro.domain.model.totalsText
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.SetRef
import com.syncro.domain.model.coachStep
import com.syncro.domain.model.pendingSets
import com.syncro.presentation.components.SyncroIconButton
import com.syncro.presentation.theme.Emerald500
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID

/**
 * El entreno en curso: reloj, volumen y series hechas arriba; cada ejercicio con sus series (kg y
 * repeticiones, lo de la última vez al lado) que se marcan hechas; al marcar una arranca la cuenta
 * atrás del descanso. "Terminar" lo guarda en el historial.
 */
@Composable
internal fun WorkoutSessionContent(
    session: WorkoutSession,
    previous: Map<String, List<WorkoutSet>>,
    routine: WorkoutRoutine?,
    onBack: () -> Unit,
    onEdit: ((WorkoutSession) -> WorkoutSession) -> Unit,
    onAddExercises: () -> Unit,
    onFinish: (updateRoutine: Boolean) -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    // El descanso vive fuera de la pantalla: sigue contando al salir y volver (y en la barra del coach)
    rest: RestTimer? = null,
    onStartRest: (seconds: Int) -> Unit = {},
    onAdjustRest: (deltaSeconds: Long) -> Unit = {},
    onSkipRest: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    fun editExercise(index: Int, transform: (WorkoutExercise) -> WorkoutExercise) = onEdit { current ->
        current.copy(exercises = current.exercises.mapIndexed { i, e -> if (i == index) transform(e) else e })
    }

    fun toggleSet(exerciseIndex: Int, setIndex: Int) {
        val exercise = session.exercises.getOrNull(exerciseIndex) ?: return
        val set = exercise.sets.getOrNull(setIndex) ?: return
        val last = previous[exerciseKey(exercise.name)]?.getOrNull(setIndex)
        // Tras la última serie del entreno no hay descanso: toca terminar
        val lastPending = session.pendingSets() == listOf(SetRef(exerciseIndex, setIndex))
        editExercise(exerciseIndex) { e ->
            e.copy(sets = e.sets.mapIndexed { j, s ->
                when {
                    j != setIndex -> s
                    s.done -> s.copy(done = false)
                    // Sin escribir nada, vale lo de la última vez (lo que se ve en gris)
                    else -> s.filledFrom(last).copy(done = true)
                }
            })
        }
        if (!set.done) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onStartRest(if (lastPending) 0 else exercise.restSeconds)
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                SyncroIconButton(icon = Icons.AutoMirrored.Outlined.ArrowBack, onClick = onBack, contentDescription = "Volver")
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(session.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("Entreno en curso", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = { confirmFinish = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Terminar", fontWeight = FontWeight.Bold) }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
            ) {
                Stat("Duración") { ElapsedClock(session.startedAt) }
                if (session.volumeGrams == 0L && session.doneMeters > 0) Stat("Distancia") { StatValue("${formatKm(session.doneMeters)} km") }
                else Stat("Volumen") { StatValue(formatVolume(session.volumeGrams)) }
                Stat("Series") { StatValue("${session.doneSetCount}") }
            }
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                itemsIndexed(session.exercises, key = { _, e -> e.id }) { index, exercise ->
                    ExerciseCard(
                        exercise = exercise,
                        previous = previous[exerciseKey(exercise.name)],
                        onChange = { changed -> editExercise(index) { changed } },
                        onRemove = { onEdit { s -> s.copy(exercises = s.exercises.filterIndexed { i, _ -> i != index }) } },
                        onMoveUp = if (index > 0) ({ onEdit { s -> s.copy(exercises = s.exercises.swap(index, index - 1)) } }) else null,
                        onMoveDown = if (index < session.exercises.lastIndex) ({ onEdit { s -> s.copy(exercises = s.exercises.swap(index, index + 1)) } }) else null,
                        onToggleDone = { setIndex -> toggleSet(index, setIndex) }
                    )
                }
                item(key = "footer") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 120.dp)
                    ) {
                        if (session.exercises.isEmpty()) {
                            Text(
                                "Añade los ejercicios que vas a hacer y apunta cada serie: kg y repeticiones.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        Button(
                            onClick = onAddExercises,
                            colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent.copy(alpha = 0.14f), contentColor = WorkoutAccent),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Añadir ejercicio", fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Descartar entreno", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        RestBar(
            timer = rest?.takeIf { it.sessionId == session.id },
            session = session,
            previous = previous,
            onChange = onAdjustRest,
            onSkip = onSkipRest,
            onFinished = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (confirmFinish) {
        val pending = session.exercises.sumOf { e -> e.sets.count { !it.done } }
        val offerUpdate = routine != null && differsFromRoutine(routine, session)
        var updateRoutine by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("¿Terminar el entreno?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(session.totalsText())
                    if (pending > 0) {
                        Text(
                            if (pending == 1) "La serie sin marcar no se guarda." else "Las $pending series sin marcar no se guardan.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (offerUpdate) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { updateRoutine = !updateRoutine }
                        ) {
                            Checkbox(checked = updateRoutine, onCheckedChange = { updateRoutine = it })
                            Text("Guardar estos kg y repeticiones en «${routine!!.name}»")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    onFinish(offerUpdate && updateRoutine)
                }) { Text("Terminar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Seguir entrenando") } }
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("¿Descartar el entreno?") },
            text = { Text("Se borra lo apuntado en este entreno. El evento del calendario no se toca.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscard()
                }) { Text("Descartar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancelar") } }
        )
    }
}

/** Un ejercicio nuevo en el entreno: tres series (una en el cardio), con lo de la última vez si ya lo hizo. */
internal fun newSessionExercise(name: String, previous: Map<String, List<WorkoutSet>>): WorkoutExercise {
    val last = previous[exerciseKey(name)].orEmpty()
    val sets = when {
        last.isNotEmpty() -> last.map { it.copy(done = false) }
        isCardioExercise(name) -> listOf(WorkoutSet())
        else -> List(3) { WorkoutSet() }
    }
    return WorkoutExercise(id = UUID.randomUUID().toString(), name = name, sets = sets)
}

internal fun <T> List<T>.swap(i: Int, j: Int): List<T> = toMutableList().also {
    val tmp = it[i]
    it[i] = it[j]
    it[j] = tmp
}

@Composable
private fun Stat(label: String, value: @Composable () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value()
    }
}

@Composable
private fun StatValue(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** El reloj del entreno; solo él se repinta cada segundo. */
@Composable
private fun ElapsedClock(startedAt: LocalDateTime) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000)
        }
    }
    StatValue(clockText(Duration.between(startedAt, now)))
}

/**
 * La cuenta atrás del descanso, abajo: −15 s, +15 s y Saltar. Desaparece al llegar a cero. El
 * descanso se guarda fuera de la pantalla, así que al volver sigue por donde iba.
 */
@Composable
private fun RestBar(
    timer: RestTimer?,
    session: WorkoutSession,
    previous: Map<String, List<WorkoutSet>>,
    onChange: (Long) -> Unit,
    onSkip: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = rememberTickingNow(timer?.endsAt)
    // El último que corrió: así la barra se va con su texto en vez de vaciarse
    var shown by remember { mutableStateOf(timer) }
    val running = timer != null && timer.isRunning(now)
    if (running) shown = timer
    RestEndedEffect(timer, onFinished)
    AnimatedVisibility(
        visible = running,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier
    ) {
        val current = shown ?: return@AnimatedVisibility
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                LinearProgressIndicator(
                    progress = { current.progress(now) },
                    color = WorkoutAccent,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Descanso", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            restClockText(current, now),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        // Lo que toca al acabar, como lo diría el coach
                        coachHeadline(coachStep(session, previous, current, now))?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                    OutlinedButton(onClick = { onChange(-15) }) { Text("−15") }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = { onChange(15) }) { Text("+15") }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = onSkip,
                        colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent)
                    ) { Text("Saltar") }
                }
            }
        }
    }
}

