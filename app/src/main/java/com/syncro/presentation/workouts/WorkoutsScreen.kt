package com.syncro.presentation.workouts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.syncro.domain.model.RoutineTemplate
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.formatVolume
import com.syncro.domain.model.formatKm
import com.syncro.presentation.components.ShimmerHost
import com.syncro.presentation.components.SkeletonBlock
import com.syncro.presentation.components.SkeletonLine
import com.syncro.presentation.components.SyncroIconButton
import java.time.LocalDate
import java.time.LocalDateTime

/** Las páginas de Entrenos, una encima de otra dentro de la misma pantalla (como Ajustes). */
private sealed interface WorkoutsPage {
    data object List : WorkoutsPage
    data object Session : WorkoutsPage
    data class Editor(val routine: WorkoutRoutine, val isNew: Boolean) : WorkoutsPage
}

/**
 * Entrenos, como en las apps de gimnasio: tus rutinas (crearlas, cambiarlas, empezarlas), el entreno
 * en curso con sus series y el historial. Con [eventId] se abre desde un evento de Deporte: el
 * entreno que se empiece queda unido a él y al terminar se marca hecho.
 */
@Composable
fun WorkoutsScreen(
    eventId: String?,
    onBack: () -> Unit,
    viewModel: WorkoutsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val finished by viewModel.finished.collectAsState()
    val rest by viewModel.rest.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var page by remember { mutableStateOf<WorkoutsPage>(WorkoutsPage.List) }
    // Si ya hay uno en curso, se entra directamente a él (una vez: luego se puede volver a la lista)
    var openedActive by rememberSaveable { mutableStateOf(false) }
    var addingToSession by remember { mutableStateOf(false) }
    var historyDetail by remember { mutableStateOf<WorkoutSession?>(null) }

    LaunchedEffect(viewModel.messages) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    val active = state?.active
    LaunchedEffect(active?.id) {
        if (active != null && !openedActive) {
            openedActive = true
            page = WorkoutsPage.Session
        }
        if (active == null && page == WorkoutsPage.Session) page = WorkoutsPage.List
    }
    // Desde un evento con rutina: se empieza esa rutina sin pasar por la lista (una sola vez; si no
    // tiene rutina o ya hay uno en curso no pasa nada y se ve lo de siempre)
    var triedEventRoutine by rememberSaveable { mutableStateOf(false) }
    val loaded = state != null
    LaunchedEffect(loaded) {
        if (loaded && eventId != null && !triedEventRoutine) {
            triedEventRoutine = true
            viewModel.startForEvent(eventId) {
                openedActive = true
                page = WorkoutsPage.Session
            }
        }
    }
    BackHandler(enabled = page != WorkoutsPage.List) { page = WorkoutsPage.List }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val current = state
        if (current == null) {
            // Esqueleto con la forma de la lista hasta que llegan rutinas, entreno en curso e historial
            ShimmerHost { WorkoutsSkeleton(Modifier.padding(padding)) }
            return@Scaffold
        }
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "workoutsPage",
            modifier = Modifier.padding(padding)
        ) { target ->
            when (target) {
                WorkoutsPage.List -> WorkoutsListContent(
                    state = current,
                    forEvent = eventId != null && current.active == null,
                    today = LocalDate.now(),
                    onBack = onBack,
                    onResume = { page = WorkoutsPage.Session },
                    onStart = { routineId -> viewModel.start(routineId, eventId) { page = WorkoutsPage.Session } },
                    onNewRoutine = { page = WorkoutsPage.Editor(WorkoutRoutine(id = "", name = "", exercises = emptyList()), isNew = true) },
                    onEditRoutine = { page = WorkoutsPage.Editor(it, isNew = false) },
                    onAddTemplate = viewModel::addTemplate,
                    onOpenHistory = { historyDetail = it }
                )
                WorkoutsPage.Session -> current.active?.let { session ->
                    WorkoutSessionContent(
                        session = session,
                        previous = current.previous,
                        routine = current.routines.firstOrNull { it.id == session.routineId },
                        onBack = { page = WorkoutsPage.List },
                        onEdit = viewModel::edit,
                        onAddExercises = { addingToSession = true },
                        onFinish = viewModel::finish,
                        onDiscard = viewModel::discard,
                        rest = rest,
                        onStartRest = viewModel::startRest,
                        onAdjustRest = viewModel::adjustRest,
                        onSkipRest = viewModel::skipRest
                    )
                }
                is WorkoutsPage.Editor -> RoutineEditorContent(
                    initial = target.routine,
                    isNew = target.isNew,
                    usedExercises = current.usedExercises,
                    onBack = { page = WorkoutsPage.List },
                    onSave = { routine -> viewModel.saveRoutine(routine) { page = WorkoutsPage.List } },
                    onDelete = if (target.isNew) null else ({
                        viewModel.deleteRoutine(target.routine.id)
                        page = WorkoutsPage.List
                    })
                )
            }
        }

        if (addingToSession) {
            ExercisePickerSheet(
                usedExercises = current.usedExercises,
                onDismiss = { addingToSession = false },
                onAdd = { names ->
                    addingToSession = false
                    viewModel.edit { s -> s.copy(exercises = s.exercises + names.map { newSessionExercise(it, current.previous) }) }
                }
            )
        }
    }

    historyDetail?.let { session ->
        WorkoutDetailSheet(
            session = session,
            onDismiss = { historyDetail = null },
            onDelete = {
                historyDetail = null
                viewModel.deleteWorkout(session.id)
            }
        )
    }

    finished?.let { done ->
        AlertDialog(
            onDismissRequest = viewModel::dismissFinished,
            title = { Text("¡Entreno terminado! 💪") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(done.session.name, fontWeight = FontWeight.Bold)
                    Text(workoutStats(done.session))
                    done.records.forEach { Text("🏆 Récord en $it") }
                    Text(
                        "Queda en tu historial y el evento de Deporte se marca como hecho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(onClick = viewModel::dismissFinished) { Text("Genial") } }
        )
    }
}

/** "52 min · 8.400 kg · 16 series" (o "30 min · 5 km · 1 serie" con cardio). */
internal fun workoutStats(session: WorkoutSession, now: LocalDateTime = LocalDateTime.now()): String =
    listOfNotNull(
        durationText(session.duration(now)),
        session.volumeGrams.takeIf { it > 0 || session.doneMeters == 0 }?.let(::formatVolume),
        session.doneMeters.takeIf { it > 0 }?.let { "${formatKm(it)} km" },
        if (session.doneSetCount == 1) "1 serie" else "${session.doneSetCount} series"
    ).joinToString(" · ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutsListContent(
    state: WorkoutsUiState,
    forEvent: Boolean,
    today: LocalDate,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onStart: (routineId: String?) -> Unit,
    onNewRoutine: () -> Unit,
    onEditRoutine: (WorkoutRoutine) -> Unit,
    onAddTemplate: (RoutineTemplate) -> Unit,
    onOpenHistory: (WorkoutSession) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                SyncroIconButton(icon = Icons.AutoMirrored.Outlined.ArrowBack, onClick = onBack, contentDescription = "Volver")
                Spacer(Modifier.width(16.dp))
                Text("Entrenos", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        state.active?.let { session ->
            item(key = "active") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = WorkoutAccent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onResume)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Entreno en curso", style = MaterialTheme.typography.labelMedium, color = WorkoutAccent, fontWeight = FontWeight.Bold)
                            Text(session.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${session.doneSetCount} series hechas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = onResume, colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent)) { Text("Seguir") }
                    }
                }
            }
        }

        if (forEvent) {
            item(key = "forEvent") {
                Text(
                    "Elige la rutina de hoy: al terminar, el evento se marca como hecho.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (state.active == null) {
            item(key = "free") {
                OutlinedButton(
                    onClick = { onStart(null) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Empezar entreno libre", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item(key = "routinesTitle") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Mis rutinas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onNewRoutine) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Nueva")
                }
            }
        }

        if (state.routines.isEmpty()) {
            item(key = "noRoutines") {
                Text(
                    "Crea tus rutinas (por ejemplo «Empuje»: press banca, press militar…) con sus series, kg y repeticiones, y empiézalas cuando entrenes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.routines, key = { "routine-${it.id}" }) { routine ->
            RoutineCard(
                routine = routine,
                canStart = state.active == null,
                onStart = { onStart(routine.id) },
                onEdit = { onEditRoutine(routine) }
            )
        }

        item(key = "templates") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (state.routines.isEmpty()) "O empieza con una de ejemplo:" else "Ideas para otra rutina:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoutineTemplate.entries.forEach { template ->
                        AssistChip(onClick = { onAddTemplate(template) }, label = { Text("${template.emoji} ${template.title}") })
                    }
                }
            }
        }

        if (state.history.isNotEmpty()) {
            item(key = "historyTitle") {
                Text("Historial", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            }
            items(state.history, key = { "session-${it.id}" }) { session ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenHistory(session) }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        "${historyDay(session.startedAt.toLocalDate(), today)} · ${session.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(workoutStats(session), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
        item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun RoutineCard(routine: WorkoutRoutine, canStart: Boolean, onStart: () -> Unit, onEdit: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .clickable(onClick = onEdit)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(routine.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(routinePreview(routine), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(routineCounts(routine.exercises), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (canStart) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onStart,
                    enabled = routine.exercises.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Empezar ${routine.name}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Un entreno del historial: cada ejercicio con sus series ("1  60 kg × 8"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutDetailSheet(session: WorkoutSession, onDismiss: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(session.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "${historyDay(session.startedAt.toLocalDate(), LocalDate.now())} · ${workoutStats(session)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            session.exercises.forEach { exercise ->
                Column {
                    Text(exercise.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = WorkoutAccent)
                    exercise.sets.forEachIndexed { index, set ->
                        Row {
                            Text("${index + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                            Text(setText(set))
                        }
                    }
                }
            }
            TextButton(onClick = { confirmDelete = true }) {
                Text("Borrar del historial", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Borrar este entreno?") },
            text = { Text("Se borra del historial. El evento del calendario se queda.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
        )
    }
}

/** La forma de la lista mientras carga: cabecera, botón de entreno libre y dos rutinas. */
@Composable
private fun WorkoutsSkeleton(modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SkeletonLine(width = 160.dp, height = 28.dp, modifier = Modifier.padding(start = 60.dp, top = 8.dp, bottom = 8.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(52.dp), RoundedCornerShape(16.dp))
        SkeletonLine(width = 120.dp, height = 20.dp, modifier = Modifier.padding(top = 8.dp))
        repeat(2) { SkeletonBlock(Modifier.fillMaxWidth().height(150.dp), RoundedCornerShape(20.dp)) }
    }
}
