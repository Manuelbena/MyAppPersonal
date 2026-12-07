package com.syncro.presentation.home

import androidx.compose.ui.platform.LocalContext
import com.syncro.presentation.components.LoadingContent
import com.syncro.presentation.components.rememberCurrentMinute
import com.syncro.presentation.components.shareEvent
import com.syncro.presentation.components.AddFab
import com.syncro.presentation.components.VoiceFab
import com.syncro.presentation.components.TopSnackbarHost
import com.syncro.presentation.components.rememberVoiceInput
import com.syncro.presentation.components.EdgeFades
import com.syncro.presentation.components.LocalWidthClass
import com.syncro.presentation.components.WidthClass
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TextButton
import com.syncro.presentation.home.components.HomeSection
import com.syncro.presentation.home.components.HomeSectionHeader
import com.syncro.presentation.home.components.QuickAction
import com.syncro.presentation.home.components.QuickActionsRow
import com.syncro.presentation.theme.Amber500
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.Indigo500
import com.syncro.presentation.theme.Pink500
import com.syncro.presentation.theme.Sky500
import com.syncro.presentation.theme.Violet500
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.syncro.presentation.event.AddEventScreen
import com.syncro.presentation.event.EventDetailSheet
import com.syncro.presentation.notes.NoteDetailSheet
import com.syncro.presentation.task.TaskDetailSheet
import com.syncro.presentation.home.components.*
import com.syncro.domain.model.ExpenseDraft
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.MovementType
import com.syncro.presentation.savings.MovementSheet
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.model.nextUp
import com.syncro.domain.model.freeGapsBefore
import java.time.LocalDateTime
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import com.syncro.domain.model.EventWorkout
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutLinks
import com.syncro.domain.model.HomeStats
import com.syncro.presentation.home.components.HomeStatsSection
import com.syncro.presentation.workouts.EventExerciseSheet
import com.syncro.presentation.workouts.EventWorkoutActions
import com.syncro.presentation.workouts.EventWorkoutsViewModel
import com.syncro.presentation.navigation.AppScreen
import com.syncro.presentation.maildigest.MailDigestViewModel
import com.syncro.presentation.maildigest.MailDigestUiState
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.maildigest.domain.model.MailItem
import android.widget.Toast
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    // El "+" del widget: abrir la hoja de nueva tarea nada más entrar
    openQuickTask: Boolean = false,
    onQuickTaskOpened: () -> Unit = {},
    onNavigateToNotes: () -> Unit = {},
    onNavigateToSavings: () -> Unit = {},
    // Con el módulo Ahorros apagado no hay acceso rápido a Ahorros
    savingsEnabled: Boolean = true,
    // La tarjeta del correo sin acceso a notificaciones lleva a la pantalla del resumen del correo
    onOpenMailDigest: () -> Unit = {},
    // Entrenos (con el evento de Deporte desde el que se empieza, si hay); null = módulo apagado
    onOpenWorkouts: ((eventId: String?) -> Unit)? = {},
    viewModel: HomeViewModel = hiltViewModel(),
    // El resumen del correo tiene su propio ViewModel (otro módulo, otra fuente de datos)
    mailViewModel: MailDigestViewModel = hiltViewModel(),
    // El entreno dentro de los eventos de Deporte con rutina (series en la tarjeta)
    workoutsViewModel: EventWorkoutsViewModel = hiltViewModel(),
    // Las estadísticas del final (organización, dinero, deporte)
    statsViewModel: HomeStatsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val mailState by mailViewModel.uiState.collectAsState()
    val workoutLinks by workoutsViewModel.links.collectAsState()
    val stats by statsViewModel.stats.collectAsState()
    LaunchedEffect(uiState.today) { statsViewModel.setToday(uiState.today) }
    val context = LocalContext.current
    // El acceso a notificaciones se quita en los ajustes del sistema: se vuelve a mirar al volver
    LifecycleResumeEffect(Unit) {
        mailViewModel.refreshAccess()
        onPauseOrDispose { }
    }
    LaunchedEffect(mailViewModel.messages) {
        mailViewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    HomeScreenContent(
        uiState = uiState,
        effectFlow = viewModel.effect,
        onOpenSettings = onOpenSettings,
        openQuickTask = openQuickTask,
        onQuickTaskOpened = onQuickTaskOpened,
        onNavigateToNotes = onNavigateToNotes,
        onNavigateToSavings = onNavigateToSavings,
        savingsEnabled = savingsEnabled,
        onRefreshToday = viewModel::refreshToday,
        onSyncFromGoogle = { viewModel.syncFromGoogle() },
        onRequestGoogleAccess = viewModel::requestGoogleAccess,
        onGoogleAccessResult = viewModel::onGoogleAccessResult,
        onUndo = viewModel::undo,
        onUndoExpired = viewModel::undoExpired,
        onGoToToday = viewModel::goToToday,
        onDaySelected = viewModel::onDaySelected,
        onHideDailyQuote = viewModel::hideDailyQuote,
        onToggleTaskCompletion = viewModel::toggleTaskCompletion,
        onToggleSubtaskCompletion = viewModel::toggleSubtaskCompletion,
        // Completar un entreno en curso lo termina (y guarda lo hecho); si no, como siempre
        onToggleEventCompletion = { id -> workoutsViewModel.toggleEvent(id) { viewModel.toggleEventCompletion(id) } },
        onSaveNote = viewModel::saveNote,
        onDeleteNote = viewModel::deleteNote,
        onSaveQuickTask = viewModel::saveQuickTask,
        onDeleteEvent = viewModel::deleteEvent,
        onDeleteEventAndFollowing = viewModel::deleteEventAndFollowing,
        onDeleteTask = viewModel::deleteTask,
        onDeleteTaskAndFollowing = viewModel::deleteTaskAndFollowing,
        onSaveEventExpense = viewModel::saveEventExpense,
        onMoveOverdueToToday = viewModel::moveOverdueToToday,
        onAddTaskInline = viewModel::addTaskInline,
        mail = mailState,
        onOpenMail = mailViewModel::open,
        onFixMailAccess = onOpenMailDigest,
        onOpenWorkouts = onOpenWorkouts,
        onMoveEvent = viewModel::moveEvent,
        onAddByVoice = viewModel::addByVoice,
        workoutLinks = workoutLinks.takeIf { onOpenWorkouts != null },
        workoutMessages = workoutsViewModel.messages,
        onToggleWorkoutSet = workoutsViewModel::toggleSet,
        onUpdateWorkoutExercise = workoutsViewModel::updateExercise,
        onRemoveWorkoutExercise = workoutsViewModel::removeExercise,
        stats = stats
    )
}

@Composable
fun HomeScreenContent(
    uiState: HomeUiState,
    effectFlow: kotlinx.coroutines.flow.Flow<HomeEffect>,
    onOpenSettings: () -> Unit,
    openQuickTask: Boolean = false,
    onQuickTaskOpened: () -> Unit = {},
    onNavigateToNotes: () -> Unit = {},
    onNavigateToSavings: () -> Unit = {},
    savingsEnabled: Boolean = true,
    onRefreshToday: () -> Unit,
    onSyncFromGoogle: () -> Unit,
    // "Dar permiso" del aviso sin permiso de Google, y lo que contestó el usuario en la pantalla de Google
    onRequestGoogleAccess: () -> Unit = {},
    onGoogleAccessResult: (granted: Boolean) -> Unit = {},
    onUndo: (HomeUndo) -> Unit,
    onUndoExpired: (HomeUndo) -> Unit,
    onGoToToday: () -> Unit,
    onDaySelected: (LocalDate) -> Unit,
    onHideDailyQuote: () -> Unit,
    onToggleTaskCompletion: (String) -> Unit,
    onToggleSubtaskCompletion: (String, String) -> Unit,
    onToggleEventCompletion: (String) -> Unit,
    onSaveNote: (String?, String, String, Color) -> Unit,
    onDeleteNote: (SyncroItem.Note) -> Unit,
    onSaveQuickTask: (String, String, LocalDate) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onDeleteEventAndFollowing: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onDeleteTaskAndFollowing: (String) -> Unit,
    onSaveEventExpense: (amountCents: Long, category: MovementCategory, date: LocalDate, note: String, repeatsMonthly: Boolean) -> Unit = { _, _, _, _, _ -> },
    // Resumen del correo (solo mirando hoy); null hasta que se sabe su estado
    mail: MailDigestUiState? = null,
    onOpenMail: (MailItem) -> Unit = {},
    onFixMailAccess: () -> Unit = {},
    // Tareas atrasadas → hoy, y la tarea rápida desde la última fila de la lista
    onMoveOverdueToToday: () -> Unit = {},
    onAddTaskInline: (String) -> Unit = {},
    onOpenWorkouts: ((eventId: String?) -> Unit)? = {},
    onMoveEvent: (eventId: String, newStart: LocalTime) -> Unit = { _, _ -> },
    onAddByVoice: (String) -> Unit = {},
    // Entreno dentro de los eventos: rutinas y entrenos guardados (null = módulo apagado) y lo que se hace en la tarjeta
    workoutLinks: WorkoutLinks? = null,
    workoutMessages: Flow<String> = emptyFlow(),
    onToggleWorkoutSet: (EventWorkout, Int, Int) -> Unit = { _, _, _ -> },
    onUpdateWorkoutExercise: (eventId: String, exerciseIndex: Int, WorkoutExercise) -> Unit = { _, _, _ -> },
    onRemoveWorkoutExercise: (eventId: String, exerciseIndex: Int) -> Unit = { _, _ -> },
    // Estadísticas del final; null mientras cargan o si están apagadas
    stats: HomeStats? = null
) {
    // La última frase mostrada: así la tarjeta no se queda vacía mientras se recoge al cerrarla
    var shownQuote by remember { mutableStateOf(uiState.quote) }
    uiState.quote?.let { shownQuote = it }
    // Igual con el aviso de sincronización: se recoge con su último texto
    var shownSyncNotice by remember { mutableStateOf(uiState.syncNotice) }
    uiState.syncNotice?.let { shownSyncNotice = it }
    // Hora actual al minuto: mueve la línea "Ahora" y el progreso de los eventos en curso
    val now = rememberCurrentMinute()
    // Si la app sigue abierta al pasar la medianoche (o vuelve a primer plano otro día), "hoy" avanza
    LaunchedEffect(now.toLocalDate()) { onRefreshToday() }
    LifecycleResumeEffect(Unit) {
        onRefreshToday()
        onPauseOrDispose { }
    }
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    // En tablet horizontal, la columna del resumen tiene su propio scroll
    val summaryScrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    // El micro de Inicio: con hora o lugar se crea un evento, con solo un título una tarea
    val startVoice = rememberVoiceInput("Con hora o lugar es un evento; si no, una tarea") { onAddByVoice(it) }
    var showAddItemSheet by remember { mutableStateOf(false) }
    var showQuickTaskSheet by remember { mutableStateOf(false) }
    LaunchedEffect(openQuickTask) {
        if (openQuickTask) {
            showQuickTaskSheet = true
            onQuickTaskOpened()
        }
    }
    var showDetailedEventSheet by remember { mutableStateOf(false) }
    var selectedEventForEdit by remember { mutableStateOf<com.syncro.domain.model.SyncroItem.Event?>(null) }
    var showAddNoteSheet by remember { mutableStateOf(false) }
    // Se guarda el id y no el elemento para que el detalle refleje los cambios (subtareas, completar)
    var selectedTaskIdForDetail by remember { mutableStateOf<String?>(null) }
    var selectedEventIdForDetail by remember { mutableStateOf<String?>(null) }
    var selectedNoteIdForDetail by remember { mutableStateOf<String?>(null) }
    var noteToEdit by remember { mutableStateOf<SyncroItem.Note?>(null) }
    // El gasto que se está apuntando tras completar un evento (compra, cena, médico…)
    var expenseDraft by remember { mutableStateOf<ExpenseDraft?>(null) }
    // El hueco libre en el que se está creando un evento
    var gapToFill by remember { mutableStateOf<ClosedRange<LocalDateTime>?>(null) }
    // El título con el que se abre ese evento ("Gimnasio" desde "Entrenar"); null = en blanco

    // El ejercicio del entreno de un evento que se está cambiando (id del evento e índice del ejercicio)
    var exerciseToEdit by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val workoutActions = remember(onToggleWorkoutSet, onOpenWorkouts) {
        EventWorkoutActions(
            onToggleSet = onToggleWorkoutSet,
            onOpenExercise = { workout, index -> exerciseToEdit = workout.eventId to index },
            onOpenWorkout = onOpenWorkouts?.let { open -> { eventId: String -> open(eventId) } }
        )
    }
    LaunchedEffect(workoutMessages) {
        workoutMessages.collect { snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short) }
    }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // Si lo dio se sincroniza; si no, se queda el aviso con "Dar permiso" (y la app sigue en local)
        onGoogleAccessResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(effectFlow) {
        effectFlow.collect { effect ->
            when (effect) {
                is HomeEffect.LaunchAuthRecovery -> {
                    authLauncher.launch(effect.intent)
                }
                is HomeEffect.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(
                        message = effect.message,
                        duration = SnackbarDuration.Short
                    )
                }
                // Aparte, para no frenar los demás avisos mientras se espera al "Deshacer"
                is HomeEffect.OfferUndo -> launch {
                    var undone = false
                    try {
                        val result = snackbarHostState.showSnackbar(
                            message = effect.message,
                            actionLabel = "Deshacer",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            undone = true
                            onUndo(effect.undo)
                        }
                    } finally {
                        // También si se sale de Inicio con el aviso en pantalla: el borrado se sube
                        if (!undone) onUndoExpired(effect.undo)
                    }
                }
                // Aparte, como el de "Deshacer": se queda unos segundos sin frenar los demás avisos
                is HomeEffect.OfferExpense -> launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "¿Gastaste algo en «${effect.draft.note}»?",
                        actionLabel = "Apuntar",
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) expenseDraft = effect.draft
                }
            }
        }
    }
    
    // La fecha de hoy para la cabecera y el título de la agenda del día que se mira
    val today = uiState.today
    val formattedDate = fullDayName(today, today)
    val dayTitle = dayTitle(uiState.selectedDate, today)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,

        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VoiceFab(onClick = startVoice)
                AddFab(onClick = { showAddItemSheet = true })
            }
        },
        floatingActionButtonPosition = FabPosition.End
    ) { padding ->
        val widthClass = LocalWidthClass.current
        // Las tareas solo tienen día: van agrupadas en su tarjeta, encima de los eventos
        val dayTasks = uiState.timelineItems.filterIsInstance<SyncroItem.Task>()
        val dayEvents = uiState.timelineItems.filterIsInstance<SyncroItem.Event>()
        val isDayEmpty = !uiState.isLoading && dayTasks.isEmpty() && dayEvents.isEmpty()

        // Piezas de la pantalla: en el móvil van en una columna; en tablet horizontal, en dos
        val header: @Composable () -> Unit = {
            HomeHeader(
                userName = uiState.userName,
                currentDate = formattedDate,
                userPhotoUrl = uiState.userPhotoUrl,
                onOpenSettings = onOpenSettings,
                onTodayClick = onGoToToday,
                // Mirando hoy, el botón no haría nada: solo sale al ver otro día
                showTodayButton = uiState.selectedDate != today
            )
            // Sin conexión, sync fallida o cambios sin subir: se avisa bajo la cabecera
            AnimatedVisibility(
                visible = uiState.syncNotice != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                shownSyncNotice?.let { SyncNoticeBar(notice = it, onRetry = onSyncFromGoogle, onGrantAccess = onRequestGoogleAccess) }
            }
        }
        val weekStrip: @Composable () -> Unit = {
            WeekCalendarStrip(
                today = uiState.today,
                selectedDate = uiState.selectedDate,
                onDateSelected = onDaySelected,
                dayMarks = uiState.dayMarks
            )
        }
        // Deslizar el contenido a los lados cambia de día
        val daySwipe = Modifier.swipeBetweenDays(
            onPreviousDay = { onDaySelected(uiState.selectedDate.minusDays(1)) },
            onNextDay = { onDaySelected(uiState.selectedDate.plusDays(1)) }
        )
        // "De un vistazo": filas finas en vez de tarjetas, para que la agenda siga mandando
        // La frase del día, en cursiva y sin tarjeta, encima de los bloques; al cerrarla se recoge
        val quoteLine: @Composable () -> Unit = {
            AnimatedVisibility(
                visible = uiState.quote != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                shownQuote?.let { QuoteLine(quote = it.text, author = it.author, onClose = onHideDailyQuote) }
            }
        }
        val summaryCards: @Composable () -> Unit = {
            val isToday = uiState.selectedDate == today
            val rows = buildList<@Composable () -> Unit> {
                // Lo que se quedó sin hacer otros días, con "Pasar a hoy" (es de hoy: solo mirando hoy)
                if (isToday && uiState.home.showOverdue && uiState.overdueTasks.isNotEmpty()) {
                    add {
                        OverdueGlance(
                            tasks = uiState.overdueTasks,
                            today = today,
                            onMoveToToday = onMoveOverdueToToday,
                            onToggle = { onToggleTaskCompletion(it.id) },
                            onClick = { selectedTaskIdForDetail = it.id }
                        )
                    }
                }
                // Lo próximo de hoy (evento en curso o el siguiente); solo mirando hoy
                val next = if (isToday && uiState.home.showNextUp) nextUp(uiState.timelineItems, now) else null
                if (next?.current != null || next?.next != null) {
                    add { NextUpGlance(nextUp = next!!, now = now, onEventClick = { selectedEventIdForDetail = it.id }) }
                }
                // Prioridades del día (se eligen en el chat del asistente)
                if (uiState.focusTasks.isNotEmpty()) {
                    add {
                        FocusGlance(
                            tasks = uiState.focusTasks,
                            isToday = isToday,
                            onToggle = { onToggleTaskCompletion(it.id) },
                            onClick = { selectedTaskIdForDetail = it.id }
                        )
                    }
                }
                // Entrenos de la semana y la racha (son de esta semana: solo mirando hoy)
                if (isToday && uiState.home.showWorkouts && onOpenWorkouts != null) uiState.workouts?.let { workouts ->
                    add { WorkoutGlance(workouts, today = today, onOpen = { onOpenWorkouts(null) }) }
                }
                // Ahorros del mes, si se activó en Ajustes > Asistente (es del mes: solo mirando hoy)
                if (isToday) uiState.savings?.let { savings -> add { SavingsGlance(savings, onOpenSavings = onNavigateToSavings) } }
            }
            GlanceList(rows)
        }
        // Tablet en horizontal: la columna de la agenda lleva la misma cabecera que los bloques
        val dayHeading: @Composable () -> Unit = {
            Spacer(modifier = Modifier.height(16.dp))
            HomeSectionHeader(
                title = "Agenda",
                icon = Icons.Rounded.Event,
                accent = Indigo500,
                subtitle = "$dayTitle · " + when (dayEvents.size) {
                    0 -> "sin eventos"
                    1 -> "1 evento"
                    else -> "${dayEvents.size} eventos"
                }
            )
        }
        val emptyDay: @Composable () -> Unit = {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                EmptyStateView(
                    date = uiState.selectedDate,
                    today = today,
                    onAddTask = { showQuickTaskSheet = true },
                    onAddEvent = { showDetailedEventSheet = true }
                )
            }
        }
        val tasksCard: @Composable () -> Unit = {
            // Un día del todo vacío ya ofrece añadir tarea o evento (EmptyStateView); si hay eventos
            // pero ninguna tarea, se ve la lista vacía con "Añadir tarea"
            if (!isDayEmpty) {
                DayTasks(
                    tasks = dayTasks,
                    onToggle = { onToggleTaskCompletion(it.id) },
                    onClick = { selectedTaskIdForDetail = it.id },
                    // La racha es de hoy: mirando otro día no dice nada
                    streak = if (uiState.selectedDate == today && uiState.home.showStreak) uiState.streak else 0,
                    onAddTask = onAddTaskInline,
                    onDelete = { onDeleteTask(it.id) }
                )
            }
        }
        // Timeline de eventos
        val eventsTimeline: @Composable () -> Unit = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                // Huecos libres entre eventos: de hoy en adelante (en un día pasado no hay nada que llenar)
                val gaps = if (uiState.home.showFreeGaps && !uiState.selectedDate.isBefore(today)) {
                    freeGapsBefore(dayEvents, uiState.selectedDate, now)
                } else {
                    emptyMap()
                }
                DayTimeline(
                    events = dayEvents,
                    day = uiState.selectedDate,
                    now = now,
                    window = uiState.dayWindow,
                    gaps = gaps,
                    onAddInGap = { gap ->
                        // Un evento de una hora (o lo que quepa) al principio del hueco
                        val start = uiState.selectedDate.atTime(gap.start)
                        gapToFill = start..minOf(start.plusHours(1), uiState.selectedDate.atTime(gap.end))
                    },
                    onSubtaskToggle = { event, subtaskTitle -> onToggleSubtaskCompletion(event.id, subtaskTitle) },
                    onToggleEvent = { onToggleEventCompletion(it.id) },
                    onEventClick = { selectedEventIdForDetail = it.id },
                    onMoveEvent = { event, start -> onMoveEvent(event.id, start) },
                    onDeleteEvent = { onDeleteEvent(it.id) },
                    workoutFor = { event -> workoutLinks?.workoutFor(event) },
                    workoutActions = workoutActions
                )
            }
        }
        // El correo de las últimas 24 h, debajo del bloque de hoy (es de hoy: solo mirando hoy)
        val mailSection: @Composable () -> Unit = {
            val showMail = uiState.selectedDate == today && mail != null && when (mail.status) {
                MailDigestStatus.DISABLED -> false
                MailDigestStatus.NEEDS_ACCESS -> true
                MailDigestStatus.READY -> mail.digest != null
            }
            if (showMail) {
                val state = mail!!
                Spacer(modifier = Modifier.height(16.dp))
                GlanceList(listOf { MailGlance(state.status, state.digest, onOpenMail = onOpenMail, onFixAccess = onFixMailAccess) })
            }
        }
        // Inicio va por bloques (Accesos rápidos, Hoy, Mi libreta, Estadísticas), cada uno con su
        // cabecera y su fondo, para que se vea dónde empieza y acaba cada cosa
        val quickActions: @Composable () -> Unit = {
            val actions = buildList {
                add(QuickAction("Tarea", Icons.Rounded.CheckCircle, Emerald500) { showQuickTaskSheet = true })
                add(QuickAction("Evento", Icons.Rounded.Event, Indigo500) { showDetailedEventSheet = true })
                add(QuickAction("Nota", Icons.Rounded.EditNote, Amber500) { showAddNoteSheet = true })
                onOpenWorkouts?.let { open -> add(QuickAction("Entreno", Icons.Rounded.FitnessCenter, Pink500) { open(null) }) }
                if (savingsEnabled) add(QuickAction("Ahorros", Icons.Rounded.Savings, Sky500, onNavigateToSavings))
                add(QuickAction("Libreta", Icons.AutoMirrored.Rounded.MenuBook, Violet500, onNavigateToNotes))
            }
            HomeSection(
                title = "Accesos rápidos",
                icon = Icons.Rounded.Bolt,
                accent = Amber500,
                subtitle = "Crea o abre algo en un toque"
            ) {
                QuickActionsRow(actions)
            }
        }
        val dayCounts = buildList {
            if (dayTasks.isNotEmpty()) {
                val done = dayTasks.count { it.isCompleted }
                add("$done de ${dayTasks.size} ${if (dayTasks.size == 1) "tarea" else "tareas"}")
            }
            if (dayEvents.isNotEmpty()) add("${dayEvents.size} ${if (dayEvents.size == 1) "evento" else "eventos"}")
        }.joinToString(" · ").ifEmpty { null }
        val sectionGap = 28.dp
        // El bloque del día que se mira ("Hoy", "Mañana" o la fecha): vistazo, tareas, eventos y correo
        val daySection: @Composable (@Composable ColumnScope.() -> Unit) -> Unit = { content ->
            HomeSection(
                title = dayTitle,
                icon = Icons.Rounded.Today,
                accent = Indigo500,
                subtitle = dayCounts ?: "Nada apuntado todavía",
                content = content
            )
        }
        val notesSection: @Composable () -> Unit = {
            if (uiState.home.showNotes && uiState.notes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(sectionGap))
                HomeSection(
                    title = "Mi libreta",
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    accent = Violet500,
                    subtitle = "${uiState.notes.size} ${if (uiState.notes.size == 1) "nota" else "notas"}",
                    action = {
                        TextButton(onClick = onNavigateToNotes) { Text("Ver todas", fontWeight = FontWeight.Bold) }
                    }
                ) {
                    NotesSection(
                        notes = uiState.notes,
                        onNoteClick = { selectedNoteIdForDetail = it.id },
                        onSeeAllClick = onNavigateToNotes,
                        showHeader = false
                    )
                }
            }
        }
        // Estadísticas de organización, dinero y deporte, lo último de Inicio
        val statsSection: @Composable () -> Unit = {
            if (stats != null && !stats.isEmpty) {
                Spacer(modifier = Modifier.height(sectionGap))
                HomeSection(
                    title = "Estadísticas",
                    icon = Icons.Rounded.Insights,
                    accent = Emerald500,
                    subtitle = "Cómo vas esta semana y este mes"
                ) {
                    HomeStatsSection(stats, Modifier.padding(horizontal = 16.dp), showTitle = false)
                }
            }
        }

        // Hasta que llega todo se ve el esqueleto: la pantalla sale entera, sin piezas que aparecen y se mueven
        LoadingContent(
            isReady = uiState.isContentReady,
            skeleton = {
                HomeSkeleton(
                    Modifier
                        .padding(padding)
                        .widthIn(max = if (widthClass == WidthClass.Medium) 720.dp else Dp.Unspecified)
                )
            }
        ) {
            if (widthClass == WidthClass.Expanded) {
                // Tablet en horizontal: a la izquierda el resumen del día (semana, frase, prioridades,
                // tareas y notas) y a la derecha la agenda de eventos, cada una con su propio scroll
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    header()
                    PullToRefreshBox(
                        isRefreshing = uiState.isLoading,
                        onRefresh = onSyncFromGoogle,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(0.42f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(summaryScrollState)
                                ) {
                                    weekStrip()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    quoteLine()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    quickActions()
                                    Spacer(modifier = Modifier.height(sectionGap))
                                    daySection {
                                        summaryCards()
                                        tasksCard()
                                    }
                                    notesSection()
                                    statsSection()
                                    Spacer(modifier = Modifier.height(160.dp)) // Espacio para el degradado y menú
                                }
                                EdgeFades()
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.58f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(daySwipe)
                                        .verticalScroll(scrollState)
                                ) {
                                    dayHeading()
                                    when {
                                        isDayEmpty -> emptyDay()
                                        dayEvents.isEmpty() && !uiState.isLoading -> Text(
                                            "No hay eventos este día",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                        else -> eventsTimeline()
                                    }
                                    mailSection()
                                    Spacer(modifier = Modifier.height(160.dp))
                                }
                                EdgeFades()
                            }
                        }
                    }
                }
            } else {
                // Móvil, o tablet en vertical con la columna centrada para no estirar las tarjetas
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = if (widthClass == WidthClass.Medium) 720.dp else Dp.Unspecified)
                            .fillMaxSize()
                    ) {
                        // PARTE FIJA: Cabecera y Calendario
                        header()
                        weekStrip()
    
                        // CONTENEDOR CON DEGRADADOS (Arriba y Abajo)
                        PullToRefreshBox(
                            isRefreshing = uiState.isLoading,
                            onRefresh = onSyncFromGoogle,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                // El contenido principal siempre es scrollable para que el Assistant pueda subir
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(daySwipe)
                                        .verticalScroll(scrollState)
                                ) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    quoteLine()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    quickActions()
                                    Spacer(modifier = Modifier.height(sectionGap))
                                    daySection {
                                        summaryCards()
                                        if (isDayEmpty) emptyDay()
                                        tasksCard()
                                        if (dayTasks.isNotEmpty()) Spacer(modifier = Modifier.height(8.dp))
                                        eventsTimeline()
                                        mailSection()
                                    }
                                    notesSection()
                                    statsSection()
                                    Spacer(modifier = Modifier.height(160.dp)) // Espacio extra para el degradado y menú
                                }
                                EdgeFades()
                            }
                        }
                    }
                }
            }
        }
    }

    // Los avisos arriba: abajo chocaban con la barra flotante y los botones
    TopSnackbarHost(snackbarHostState)

    exerciseToEdit?.let { (eventId, index) ->
        val event = uiState.timelineItems.firstOrNull { it is SyncroItem.Event && it.id == eventId } as SyncroItem.Event?
        val workout = event?.let { workoutLinks?.workoutFor(it) }
        if (workout == null) {
            // El evento ya no está (borrado, otro día) o se quedó sin rutina
            LaunchedEffect(Unit) { exerciseToEdit = null }
        } else {
            EventExerciseSheet(
                workout = workout,
                exerciseIndex = index,
                onDismiss = { exerciseToEdit = null },
                onChange = { onUpdateWorkoutExercise(eventId, index, it) },
                onRemove = {
                    exerciseToEdit = null
                    onRemoveWorkoutExercise(eventId, index)
                }
            )
        }
    }

    if (showAddItemSheet) {
        AddItemBottomSheet(
            onDismiss = { showAddItemSheet = false },
            onQuickTaskClick = { 
                showAddItemSheet = false
                showQuickTaskSheet = true
            },
            onDetailedEventClick = { 
                showAddItemSheet = false
                showDetailedEventSheet = true
            },
            onNoteClick = {
                showAddItemSheet = false
                showAddNoteSheet = true
            },
            onWorkoutClick = onOpenWorkouts?.let { open ->
                {
                    showAddItemSheet = false
                    open(null)
                }
            }
        )
    }

    if (showAddNoteSheet) {
        AddNoteSheet(
            initialNote = noteToEdit,
            onDismiss = {
                showAddNoteSheet = false
                noteToEdit = null
            },
            onSave = { id, title, content, color ->
                onSaveNote(id, title, content, color)
                showAddNoteSheet = false
                noteToEdit = null
            }
        )
    }

    selectedNoteIdForDetail
        ?.let { id -> uiState.notes.firstOrNull { it.id == id } }
        ?.let { note ->
            NoteDetailSheet(
                note = note,
                onDismiss = { selectedNoteIdForDetail = null },
                onEdit = {
                    selectedNoteIdForDetail = null
                    noteToEdit = note
                    showAddNoteSheet = true
                },
                onDelete = {
                    selectedNoteIdForDetail = null
                    onDeleteNote(note)
                }
            )
        }

    if (showDetailedEventSheet || selectedEventForEdit != null) {
        AddEventScreen(
            eventToEdit = selectedEventForEdit,
            // Como las tareas: en el día que se mira (hoy, si se mira un día pasado)
            initialDate = maxOf(uiState.selectedDate, uiState.today),
            onDismiss = { 
                showDetailedEventSheet = false 
                selectedEventForEdit = null
            }
        )
    }

    gapToFill?.let { range ->
        AddEventScreen(
            initialDate = range.start.toLocalDate(),
            initialRange = range,
            onDismiss = {
                gapToFill = null
            }
        )
    }

    if (showQuickTaskSheet) {
        QuickTaskSheet(
            onDismiss = { showQuickTaskSheet = false },
            onSave = { title, description, date ->
                onSaveQuickTask(title, description, date)
                showQuickTaskSheet = false
            },
            // Se crea en el día que se está mirando (hoy, si se mira un día pasado)
            initialDate = maxOf(uiState.selectedDate, uiState.today),
            today = uiState.today
        )
    }

    selectedEventIdForDetail
        // El próximo entreno puede ser de otro día: también se busca ahí
        ?.let { id ->
            (uiState.timelineItems.firstOrNull { it is SyncroItem.Event && it.id == id } as SyncroItem.Event?)
                ?: uiState.workouts?.next?.takeIf { it.id == id }
        }
        ?.let { event ->
            EventDetailSheet(
                event = event,
                onDismiss = { selectedEventIdForDetail = null },
                onToggleCompleted = { onToggleEventCompletion(event.id) },
                onSubtaskToggle = { onToggleSubtaskCompletion(event.id, it) },
                onEdit = {
                    selectedEventIdForDetail = null
                    selectedEventForEdit = event
                },
                onShare = { context.shareEvent(event) },
                onDelete = {
                    selectedEventIdForDetail = null
                    onDeleteEvent(event.id)
                },
                onDeleteFollowing = {
                    selectedEventIdForDetail = null
                    onDeleteEventAndFollowing(event.id)
                },
                workout = workoutLinks?.workoutFor(event),
                workoutActions = workoutActions,
                onStartWorkout = onOpenWorkouts?.let { open ->
                    {
                        selectedEventIdForDetail = null
                        open(event.id)
                    }
                }
            )
        }

    expenseDraft?.let { draft ->
        MovementSheet(
            type = MovementType.EXPENSE,
            today = uiState.today,
            presetCategory = draft.category,
            presetNote = draft.note,
            onDismiss = { expenseDraft = null },
            onSave = { amountCents, category, date, note, repeatsMonthly, _ ->
                expenseDraft = null
                onSaveEventExpense(amountCents, category, date, note, repeatsMonthly)
            }
        )
    }

    selectedTaskIdForDetail
        // Las atrasadas no están en el día que se mira: también se buscan entre ellas
        ?.let { id ->
            (uiState.timelineItems.firstOrNull { it is SyncroItem.Task && it.id == id } as SyncroItem.Task?)
                ?: uiState.overdueTasks.firstOrNull { it.id == id }
        }
        ?.let { task ->
            TaskDetailSheet(
                task = task,
                onDismiss = { selectedTaskIdForDetail = null },
                onToggleCompleted = { onToggleTaskCompletion(task.id) },
                onDelete = {
                    selectedTaskIdForDetail = null
                    onDeleteTask(task.id)
                },
                onDeleteFollowing = {
                    selectedTaskIdForDetail = null
                    onDeleteTaskAndFollowing(task.id)
                }
            )
        }
}

@androidx.compose.ui.tooling.preview.Preview
@Composable
fun HomeScreenPreview() {
    com.syncro.presentation.theme.SyncroTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                userName = "Usuario",
                today = LocalDate.now(),
                selectedDate = LocalDate.now(),
                timelineItems = listOf(
                    com.syncro.domain.model.SyncroItem.Task(
                        id = "1",
                        title = "Tarea de prueba",
                        description = "Esta es una tarea",
                        date = LocalDate.now(),
                        time = java.time.LocalTime.MIDNIGHT,
                        isCompleted = false
                    )
                )
            ),
            effectFlow = kotlinx.coroutines.flow.emptyFlow(),
            onOpenSettings = {},
            openQuickTask = false,
            onQuickTaskOpened = {},
            onNavigateToNotes = {},
            onNavigateToSavings = {},
            onRefreshToday = {},
            onSyncFromGoogle = {},
            onUndo = {},
            onUndoExpired = {},
            onGoToToday = {},
            onDaySelected = {},
            onHideDailyQuote = {},
            onToggleTaskCompletion = {},
            onToggleSubtaskCompletion = { _, _ -> },
            onToggleEventCompletion = {},
            onSaveNote = { _, _, _, _ -> },
            onDeleteNote = {},
            onSaveQuickTask = { _, _, _ -> },
            onDeleteEvent = {},
            onDeleteEventAndFollowing = {},
            onDeleteTask = {},
            onDeleteTaskAndFollowing = {}
        )
    }
}
