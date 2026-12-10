package com.syncro.presentation.workouts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.CoachStep
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.WorkoutCoach
import com.syncro.domain.model.coachTip
import com.syncro.domain.model.setTargetText
import com.syncro.domain.model.summary
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/*
 * El coach del entreno en curso fuera de la pantalla del entreno: una barra fija encima de la
 * barra de navegación (lo que toca o la cuenta atrás del descanso) que se abre en una hoja con
 * todo el detalle. Así, aunque se cambie de pantalla, nunca se pierde el hilo del entreno.
 */

// region Piezas compartidas con la pantalla del entreno

/**
 * La hora de ahora, que se repinta cada cuarto de segundo mientras falte para [until] (un descanso
 * en marcha) y cada segundo si no (para el reloj del entreno).
 */
@Composable
internal fun rememberTickingNow(until: Instant?): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(until) {
        while (true) {
            now = Instant.now()
            delay(if (until != null && now.isBefore(until)) 250 else 1_000)
        }
    }
    return now
}

/** Avisa una sola vez cuando el descanso [timer] llega a cero (si se está viendo en ese momento). */
@Composable
internal fun RestEndedEffect(timer: RestTimer?, onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(timer?.endsAt) {
        val endsAt = timer?.endsAt ?: return@LaunchedEffect
        val left = Duration.between(Instant.now(), endsAt)
        if (left.isNegative || left.isZero) return@LaunchedEffect
        delay(left.toMillis())
        finished()
    }
}

/** "1:12": lo que queda del descanso, redondeado hacia arriba (no enseña 0:00 mientras aún queda). */
internal fun restClockText(timer: RestTimer, now: Instant): String =
    clockText(timer.remaining(now).plusMillis(999))

/** "Press banca · Serie 2 de 4 · 60 kg × 8": lo que toca, o lo que viene tras el descanso. */
internal fun coachHeadline(step: CoachStep): String? = when (step) {
    CoachStep.NoExercises -> null
    CoachStep.AllDone -> "Todas las series hechas"
    is CoachStep.Work -> "Te toca: " + step.current.summary
    is CoachStep.Rest -> step.next?.let { "Después: " + it.summary }
}

// endregion

// region Barra del coach

/**
 * La barra del entreno en curso, en cualquier pantalla: qué toca (con "Hecha") o el descanso que
 * corre (con "Saltar"). Tocarla abre la hoja del coach. Vibra al acabar el descanso.
 */
@Composable
fun WorkoutCoachBar(
    coach: WorkoutCoach,
    onCompleteSet: () -> Unit,
    onAdjustRest: (deltaSeconds: Long) -> Unit,
    onSkipRest: () -> Unit,
    onOpenWorkout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var showSheet by remember { mutableStateOf(false) }
    val now = rememberTickingNow(coach.rest?.endsAt)
    val step = coach.step(now)
    RestEndedEffect(coach.rest) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

    Surface(
        onClick = { showSheet = true },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, WorkoutAccent.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        ) {
            CoachBadge(step, now)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    barLabel(step),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = WorkoutAccent
                )
                Text(
                    barTitle(step, coach),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    barDetail(step, coach, now),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            when (step) {
                is CoachStep.Work -> Button(
                    onClick = onCompleteSet,
                    colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hecha", fontWeight = FontWeight.Bold)
                }
                is CoachStep.Rest -> TextButton(onClick = onSkipRest) { Text("Saltar", fontWeight = FontWeight.Bold, color = WorkoutAccent) }
                CoachStep.AllDone -> Button(
                    onClick = onOpenWorkout,
                    colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Terminar", fontWeight = FontWeight.Bold) }
                CoachStep.NoExercises -> TextButton(onClick = onOpenWorkout) { Text("Abrir", fontWeight = FontWeight.Bold, color = WorkoutAccent) }
            }
        }
    }

    if (showSheet) {
        WorkoutCoachSheet(
            coach = coach,
            onDismiss = { showSheet = false },
            onCompleteSet = onCompleteSet,
            onAdjustRest = onAdjustRest,
            onSkipRest = onSkipRest,
            onOpenWorkout = {
                showSheet = false
                onOpenWorkout()
            }
        )
    }
}

/** El círculo de la izquierda: la cuenta atrás alrededor durante el descanso, si no la pesa. */
@Composable
private fun CoachBadge(step: CoachStep, now: Instant) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(46.dp)) {
        if (step is CoachStep.Rest) {
            CircularProgressIndicator(
                progress = { step.timer.progress(now) },
                color = WorkoutAccent,
                trackColor = WorkoutAccent.copy(alpha = 0.15f),
                strokeWidth = 4.dp,
                modifier = Modifier.size(46.dp)
            )
            Text(
                restClockText(step.timer, now),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(WorkoutAccent.copy(alpha = 0.16f))
            ) {
                Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = WorkoutAccent, modifier = Modifier.size(22.dp))
            }
        }
    }
}

private fun barLabel(step: CoachStep): String = when (step) {
    is CoachStep.Rest -> "DESCANSO"
    is CoachStep.Work -> "TE TOCA"
    CoachStep.AllDone -> "ENTRENO HECHO"
    CoachStep.NoExercises -> "ENTRENO EN CURSO"
}

private fun barTitle(step: CoachStep, coach: WorkoutCoach): String = when (step) {
    is CoachStep.Work -> "${step.current.exerciseName} · ${step.current.setNumber}/${step.current.setCount}"
    is CoachStep.Rest -> step.next?.let { "Luego: ${it.exerciseName} · ${it.setNumber}/${it.setCount}" } ?: "Era la última serie"
    CoachStep.AllDone, CoachStep.NoExercises -> coach.session.name
}

private fun barDetail(step: CoachStep, coach: WorkoutCoach, now: Instant): String = when (step) {
    is CoachStep.Work -> step.current.target.ifBlank { coachTip(step, coach.session, now) }
    else -> coachTip(step, coach.session, now)
}

// endregion

// region Hoja del coach

/**
 * La hoja del coach: lo que toca en grande (o la cuenta atrás con −15/+15/Saltar), la frase del
 * coach, lo que viene después y cómo va cada ejercicio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkoutCoachSheet(
    coach: WorkoutCoach,
    onDismiss: () -> Unit,
    onCompleteSet: () -> Unit,
    onAdjustRest: (deltaSeconds: Long) -> Unit,
    onSkipRest: () -> Unit,
    onOpenWorkout: () -> Unit
) {
    val now = rememberTickingNow(coach.rest?.endsAt)
    val step = coach.step(now)
    val session = coach.session
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "Entreno en curso · ${clockText(Duration.between(session.startedAt, LocalDateTime.now()))} · ${session.doneSetCount} series",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            Surface(shape = RoundedCornerShape(24.dp), color = WorkoutAccent.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (step) {
                        is CoachStep.Rest -> RestPanel(step, now, onAdjustRest, onSkipRest)
                        is CoachStep.Work -> WorkPanel(step, onCompleteSet)
                        CoachStep.AllDone -> {
                            Text("🏆", style = MaterialTheme.typography.displaySmall)
                            Text("Todas las series hechas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        CoachStep.NoExercises -> Text("Aún no hay ejercicios", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "💬 " + coachTip(step, session, now),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            val upNext = when (step) {
                is CoachStep.Work -> step.after
                else -> null
            }
            upNext?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Después: " + it.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))
            Text("Ejercicios", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            val currentIndex = when (step) {
                is CoachStep.Work -> step.current.ref.exerciseIndex
                is CoachStep.Rest -> step.next?.ref?.exerciseIndex
                else -> null
            }
            session.exercises.forEachIndexed { index, exercise ->
                if (exercise.name.isBlank()) return@forEachIndexed
                val done = exercise.doneSets.size
                val complete = exercise.sets.isNotEmpty() && done == exercise.sets.size
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        (if (complete) "✓ " else "") + exercise.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (index == currentIndex) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            index == currentIndex -> WorkoutAccent
                            complete -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("$done/${exercise.sets.size}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onOpenWorkout, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (step == CoachStep.AllDone) "Terminar el entreno" else "Abrir el entreno completo", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RestPanel(step: CoachStep.Rest, now: Instant, onAdjustRest: (Long) -> Unit, onSkipRest: () -> Unit) {
    Text("Descanso", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(restClockText(step.timer, now), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { step.timer.progress(now) },
        color = WorkoutAccent,
        trackColor = WorkoutAccent.copy(alpha = 0.15f),
        modifier = Modifier.fillMaxWidth()
    )
    step.next?.let {
        Spacer(Modifier.height(12.dp))
        Text(
            "Después: " + it.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onAdjustRest(-15) }) { Text("−15 s") }
        OutlinedButton(onClick = { onAdjustRest(15) }) { Text("+15 s") }
        Button(onClick = onSkipRest, colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent)) { Text("Saltar") }
    }
}

@Composable
private fun WorkPanel(step: CoachStep.Work, onCompleteSet: () -> Unit) {
    val set = step.current
    Text("Te toca", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(set.exerciseName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text("Serie ${set.setNumber} de ${set.setCount}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (set.target.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(set.target, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = WorkoutAccent)
    }
    set.lastTime?.let { last ->
        setTargetText(last.weightGrams, last.reps).takeIf { it.isNotBlank() }?.let {
            Text("La última vez: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = onCompleteSet,
        colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("Serie hecha", fontWeight = FontWeight.Bold)
    }
}

// endregion
