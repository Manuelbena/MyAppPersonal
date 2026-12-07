package com.syncro.presentation.event

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.model.startDateTime
import com.syncro.domain.model.isWorkout
import com.syncro.domain.model.EventWorkout
import com.syncro.presentation.workouts.EventWorkoutActions
import com.syncro.presentation.workouts.EventWorkoutSection
import com.syncro.domain.model.isShared
import com.syncro.domain.model.organizer
import androidx.compose.ui.text.font.FontWeight
import java.time.LocalDate
import com.syncro.presentation.components.*
import com.syncro.presentation.home.components.SubtaskRow
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.color
import com.syncro.presentation.theme.label
import com.syncro.presentation.theme.toColor
import java.time.Duration
import java.time.temporal.ChronoUnit

/**
 * Detalle completo de un evento. El sheet se abre a la altura de su contenido: entero si cabe y, si
 * no, a pantalla completa con scroll. Sin estado parcial: hasta un evento sencillo mide algo más de
 * media pantalla y se quedaría cortado.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailSheet(
    event: SyncroItem.Event,
    onDismiss: () -> Unit,
    onToggleCompleted: () -> Unit,
    onSubtaskToggle: (String) -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    // Si se repite: borrar también las siguientes repeticiones
    onDeleteFollowing: () -> Unit = {},
    // Evento de Deporte: abrir Entrenos para empezar la rutina unida a él (null = no se ofrece)
    onStartWorkout: (() -> Unit)? = null,
    // Su entreno (rutina enlazada, en curso o hecho) y lo que se hace con él; null = ninguno
    workout: EventWorkout? = null,
    workoutActions: EventWorkoutActions? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // La raya se dibuja dentro de la cabecera para que el degradado empiece en el borde del sheet
        dragHandle = null,
        // Sin el hueco de arriba de Material: lo pone la cabecera, dentro del degradado
        contentWindowInsets = { GradientSheetInsets },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        EventDetailContent(
            event = event,
            onToggleCompleted = onToggleCompleted,
            onSubtaskToggle = onSubtaskToggle,
            onEdit = onEdit,
            onShare = onShare,
            onDelete = onDelete,
            onDeleteFollowing = onDeleteFollowing,
            onStartWorkout = onStartWorkout,
            workout = workout,
            workoutActions = workoutActions
        )
    }
}

@Composable
fun EventDetailContent(
    event: SyncroItem.Event,
    onToggleCompleted: () -> Unit,
    onSubtaskToggle: (String) -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDeleteFollowing: () -> Unit = {},
    // Evento de Deporte: abrir Entrenos para empezar la rutina unida a él (null = no se ofrece)
    onStartWorkout: (() -> Unit)? = null,
    // Su entreno (rutina enlazada, en curso o hecho) y lo que se hace con él; null = ninguno
    workout: EventWorkout? = null,
    workoutActions: EventWorkoutActions? = null
) {
    // Igual que en la tarjeta: verde si está completado, si no el color de la categoría
    val accent = if (event.isCompleted) Emerald500 else event.categoryColor.toColor()
    val whenText = event.whenText()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        DetailHeader(
            accent = accent,
            title = event.title,
            isCompleted = event.isCompleted,
            pills = {
                Pill(categoryIcon(event.categoryText), event.categoryText, event.categoryColor.toColor())
                event.priority?.let { Pill(Icons.Rounded.Flag, it.label, it.color) }
                event.repeat?.let { Pill(Icons.Rounded.Repeat, it.shortLabel, event.categoryColor.toColor()) }
                if (event.isShared) Pill(Icons.Rounded.Group, "Compartido", event.categoryColor.toColor())
                if (event.isCompleted) Pill(Icons.Rounded.CheckCircle, "Completado", Emerald500)
            },
            actions = {
                QuickAction(
                    icon = if (event.isCompleted) Icons.Rounded.RestartAlt else Icons.Rounded.CheckCircleOutline,
                    label = if (event.isCompleted) "Pendiente" else "Completar",
                    color = accent,
                    filled = true,
                    onClick = onToggleCompleted,
                    modifier = Modifier.weight(1f)
                )
                QuickAction(Icons.Rounded.Edit, "Editar", accent, onClick = onEdit, modifier = Modifier.weight(1f))
                QuickAction(Icons.Rounded.Share, "Compartir", accent, onClick = onShare, modifier = Modifier.weight(1f))
            }
        )

        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (workout != null && workoutActions != null) {
                Column {
                    SectionTitle(Icons.Rounded.FitnessCenter, "Entreno", trailing = "${workout.doneSets}/${workout.totalSets} series")
                    DetailCard {
                        EventWorkoutSection(workout, accent, workoutActions, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                    }
                }
            } else if (event.isWorkout && !event.isCompleted && onStartWorkout != null) {
                Button(
                    onClick = onStartWorkout,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Rounded.FitnessCenter, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Empezar entreno", fontWeight = FontWeight.Bold)
                }
            }

            DetailCard {
                InfoRow(Icons.Rounded.Schedule, accent, "Cuándo", whenText.headline, whenText.detail)
                event.repeat?.let { repeat ->
                    InfoDivider()
                    InfoRow(Icons.Rounded.Repeat, accent, "Se repite", repeat.describe(event.date))
                }
                event.reminderMinutes?.let { minutes ->
                    InfoDivider()
                    InfoRow(Icons.Rounded.NotificationsActive, accent, "Aviso", reminderLabel(minutes, event.startDateTime, event.isAllDay, LocalDate.now()))
                }
                if (!event.location.isNullOrBlank()) {
                    InfoDivider()
                    InfoRow(Icons.Rounded.Place, accent, "Dónde", event.location)
                }
            }

            if (event.isShared) {
                Column {
                    SectionTitle(Icons.Rounded.Group, "Compartido", trailing = sharedWithText(event.guests).removePrefix("Con "))
                    DetailCard {
                        // Quien organiza primero (si nos invitaron), luego el resto
                        event.guests.sortedByDescending { it.isOrganizer }.forEachIndexed { index, guest ->
                            if (index > 0) InfoDivider()
                            GuestRow(guest, accent)
                        }
                    }
                }
            }

            if (!event.description.isNullOrBlank()) {
                Column {
                    SectionTitle(Icons.AutoMirrored.Rounded.Notes, "Descripción")
                    DetailCard { DetailText(event.description) }
                }
            }

            if (event.subtasks.isNotEmpty()) {
                val done = event.subtasks.count { it.isCompleted }
                Column {
                    SectionTitle(Icons.Rounded.Checklist, "Subtareas", trailing = "$done/${event.subtasks.size}")
                    DetailCard {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            SubtaskProgress(done, event.subtasks.size, accent, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            event.subtasks.forEach { subtask ->
                                SubtaskRow(
                                    subtask = subtask,
                                    color = accent,
                                    onClick = { onSubtaskToggle(subtask.title) }
                                )
                            }
                        }
                    }
                }
            }

            SyncStatus(isSynced = event.remoteId != null)

            DeleteItemButton(
                label = "Eliminar evento",
                confirmTitle = "¿Eliminar este evento?",
                warning = deleteWarning(isSynced = event.remoteId != null, googleService = "Google Calendar") +
                    sharedDeleteNote(event),
                onDelete = onDelete,
                onDeleteFollowing = onDeleteFollowing.takeIf { event.repeat != null },
                feminine = false
            )
        }
    }
}

/**
 * Lo que pasa con los invitados al borrar: si es nuestro, Google les avisa de que se cancela; si nos
 * invitaron, solo desaparece de nuestro calendario.
 */
internal fun sharedDeleteNote(event: SyncroItem.Event): String = when {
    !event.isShared || event.remoteId == null -> ""
    event.organizer != null -> " Solo se quita de tu calendario: ${event.organizer?.displayName} lo seguirá teniendo."
    else -> " Google avisará de que se cancela: ${sharedWithText(event.guests).replaceFirstChar { it.lowercase() }}."
}

// region Textos de fecha y duración

internal data class EventWhen(val headline: String, val detail: String)

/**
 * Cuándo ocurre el evento, en dos líneas: el día (o el rango de días) y el horario con su duración.
 * "Sábado, 26 de septiembre" / "10:00 – 11:30 · 1 h 30 min".
 */
internal fun SyncroItem.Event.whenText(): EventWhen {
    val multiDay = endDate != date
    val headline = if (multiDay) {
        "${date.toShortDisplayDate().replaceFirstChar { it.uppercase() }} → ${endDate.toShortDisplayDate()}"
    } else {
        date.toLongDisplayDate()
    }
    if (isAllDay) {
        val days = ChronoUnit.DAYS.between(date, endDate) + 1
        return EventWhen(headline, if (multiDay) "Todo el día · $days días" else "Todo el día")
    }
    val minutes = Duration.between(date.atTime(startTime), endDate.atTime(endTime)).toMinutes()
    val range = "${startTime.toDisplayTime()} – ${endTime.toDisplayTime()}"
    return EventWhen(headline, if (minutes > 0) "$range · ${formatDuration(minutes)}" else range)
}

internal fun formatDuration(minutes: Long): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0L -> "$rest min"
        rest == 0L -> "$hours h"
        else -> "$hours h $rest min"
    }
}

// endregion
