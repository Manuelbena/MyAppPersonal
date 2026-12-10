package com.syncro.presentation.workouts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncro.domain.model.EventWorkout
import com.syncro.domain.model.EventWorkoutStatus
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.exerciseKey
import com.syncro.domain.model.formatKg
import com.syncro.domain.model.formatKm
import com.syncro.domain.model.targetText
import com.syncro.domain.model.totalsText
import com.syncro.domain.model.toggleSet
import com.syncro.presentation.components.SubtaskProgress
import com.syncro.presentation.theme.Emerald500

/**
 * Lo que una tarjeta de evento hace con su entreno: marcar una serie, abrir un ejercicio para
 * cambiar kg y repeticiones, y (si se puede) abrir el entreno entero en Entrenos.
 */
class EventWorkoutActions(
    val onToggleSet: (workout: EventWorkout, exerciseIndex: Int, setIndex: Int) -> Unit,
    val onOpenExercise: (workout: EventWorkout, exerciseIndex: Int) -> Unit,
    val onOpenWorkout: ((eventId: String) -> Unit)? = null
)

/**
 * El entreno en la tarjeta del evento, en lugar de las subtareas: una línea con la rutina y las
 * series hechas que se despliega en los ejercicios, cada uno con sus series como fichas ("60×8")
 * que se marcan con un toque. Tocar el nombre de un ejercicio abre su tabla para cambiar los números.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventWorkoutSection(
    workout: EventWorkout,
    accent: Color,
    actions: EventWorkoutActions,
    modifier: Modifier = Modifier
) {
    // En curso se ve desplegado: es lo que se está usando
    var expanded by rememberSaveable(workout.eventId) { mutableStateOf(workout.status == EventWorkoutStatus.IN_PROGRESS) }
    val haptics = LocalHapticFeedback.current
    val done = workout.doneSets
    val total = workout.totalSets

    Column(modifier) {
        Row(
            modifier = Modifier
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = workout.session.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(8.dp))
            SubtaskProgress(done, total.coerceAtLeast(1), accent, Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Text("$done/$total", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent)
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Ocultar ejercicios" else "Ver ejercicios",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = workoutStatusText(workout),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AnimatedVisibility(visible = expanded) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                workout.exercises.forEachIndexed { exerciseIndex, exercise ->
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = workout.status != EventWorkoutStatus.DONE) {
                                    actions.onOpenExercise(workout, exerciseIndex)
                                }
                                .heightIn(min = 32.dp)
                        ) {
                            val exerciseDone = exercise.sets.isNotEmpty() && exercise.sets.all { it.done }
                            Text(
                                exercise.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (exerciseDone) Emerald500 else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${exercise.doneSets.size}/${exercise.sets.size}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (workout.status != EventWorkoutStatus.DONE) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Cambiar ${exercise.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val previous = workout.previous[exerciseKey(exercise.name)]
                            exercise.sets.forEachIndexed { setIndex, set ->
                                SetChip(
                                    number = setIndex + 1,
                                    set = set,
                                    previous = previous?.getOrNull(setIndex),
                                    accent = accent,
                                    enabled = workout.status != EventWorkoutStatus.DONE,
                                    onClick = {
                                        if (!set.done) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        actions.onToggleSet(workout, exerciseIndex, setIndex)
                                    }
                                )
                            }
                        }
                    }
                }
                actions.onOpenWorkout?.let { open ->
                    TextButton(
                        onClick = { open(workout.eventId) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)
                    ) {
                        Text(
                            if (workout.status == EventWorkoutStatus.DONE) "Ver en Entrenos" else "Abrir el entreno completo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
            }
        }
    }
}

private fun workoutStatusText(workout: EventWorkout): String = when (workout.status) {
    EventWorkoutStatus.PLANNED -> "Toca una serie al hacerla y el entreno empieza solo"
    EventWorkoutStatus.IN_PROGRESS -> "Entreno en curso · completa el evento para terminarlo"
    EventWorkoutStatus.DONE -> "Hecho · ${workout.session.totalsText()}"
}

/** "60×8" (o lo de la última vez en gris si aún no se ha escrito nada): una serie que se marca con un toque. */
@Composable
private fun SetChip(
    number: Int,
    set: WorkoutSet,
    previous: WorkoutSet?,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shown = set.filledFrom(previous)
    val weight = shown.weightGrams
    val reps = shown.reps
    val typed = !set.isBlank
    val cardio = shown.targetText().takeIf { shown.seconds != null || shown.meters != null }
    val text = when {
        !cardio.isNullOrBlank() -> cardio
        weight != null && reps != null -> "${formatKg(weight)}×$reps"
        reps != null -> "×$reps"
        weight != null -> "${formatKg(weight)} kg"
        else -> "Serie $number"
    }
    val spoken = buildString {
        append("Serie $number")
        shown.seconds?.let { append(", ${it / 60} minutos") }
        shown.meters?.let { append(", ${formatKm(it)} kilómetros") }
        if (weight != null) append(", ${formatKg(weight)} kilos")
        if (reps != null) append(", $reps repeticiones")
        append(if (set.done) ", hecha" else ", sin hacer")
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (set.done) Emerald500 else accent.copy(alpha = 0.08f),
        border = if (set.done) null else BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .semantics { contentDescription = spoken }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            if (set.done) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    set.done -> Color.White
                    typed -> MaterialTheme.colorScheme.onSurface
                    // Lo de la última vez, sin escribir: en gris, como en la tabla del entreno
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/**
 * Un ejercicio del entreno de un evento, con su tabla de series (kg, repeticiones, lo de la última
 * vez, ✓), abierto desde la tarjeta. Se edita una copia y cada cambio se guarda detrás: los campos
 * nunca esperan a la base de datos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventExerciseSheet(
    workout: EventWorkout,
    exerciseIndex: Int,
    onDismiss: () -> Unit,
    onChange: (WorkoutExercise) -> Unit,
    onRemove: () -> Unit
) {
    val initial = workout.exercises.getOrNull(exerciseIndex) ?: return
    var draft by remember(workout.eventId, exerciseIndex) { mutableStateOf(initial) }
    val previous = workout.previous[exerciseKey(initial.name)]
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        ) {
            Text(
                workout.session.name,
                style = MaterialTheme.typography.labelLarge,
                color = WorkoutAccent,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
            ExerciseCard(
                exercise = draft,
                previous = previous,
                onChange = {
                    draft = it
                    onChange(it)
                },
                onRemove = onRemove,
                onMoveUp = null,
                onMoveDown = null,
                onToggleDone = { setIndex ->
                    if (draft.sets.getOrNull(setIndex)?.done == false) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    draft = draft.toggleSet(setIndex, previous)
                    onChange(draft)
                }
            )
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Listo", fontWeight = FontWeight.Bold)
            }
        }
    }
}
