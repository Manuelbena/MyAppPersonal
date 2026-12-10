package com.syncro.presentation.assistant

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.syncro.domain.model.AssistantConversation
import com.syncro.domain.model.ChatMessage
import com.syncro.domain.model.ChatOption
import com.syncro.domain.model.ChatReply
import com.syncro.domain.model.ChatTask
import com.syncro.domain.model.DigestAnswer
import com.syncro.domain.model.MoveTarget
import com.syncro.domain.model.TaskAction
import com.syncro.presentation.components.LoadingContent
import com.syncro.presentation.navigation.LocalFloatingNavSpace
import com.syncro.presentation.components.MascotAvatar
import com.syncro.presentation.components.SkeletonBlock
import com.syncro.presentation.components.SkeletonCircle
import com.syncro.presentation.components.SyncroIconButton
import com.syncro.presentation.components.canAskNotificationPermission
import com.syncro.presentation.components.markNotificationPermissionAsked
import com.syncro.presentation.components.notificationsAllowed
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Cada vez que la app vuelve a primer plano, pone al día el [AssistantViewModel]: el permiso de
 * avisos (se puede cambiar en los ajustes) y el repaso de pendientes (puede que ya sean las 21:00).
 */
@Composable
fun TrackAssistantOnResume(viewModel: AssistantViewModel) {
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.onResume(context.notificationsAllowed())
        onPauseOrDispose { }
    }
}

@Composable
fun AssistantMainScreen(
    viewModel: AssistantViewModel,
    // "Apuntar nómina": abre Ahorros con el formulario de ingreso preparado
    onRegisterSalary: () -> Unit = {},
    // "Hacer copia" en el recordatorio de copia de seguridad: abre Ajustes > Tus datos
    onOpenBackup: () -> Unit = {},
    // Desde el widget o el aviso: abrir con la caja de escribir lista o dictando ya
    inputMode: AssistantInputMode? = null,
    onInputModeHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    // "Cambiar" en una propuesta: el texto vuelve a la caja para corregirlo
    LaunchedEffect(viewModel) { viewModel.editRequests.collect { input = it } }

    // Dictar: el reconocimiento de voz del móvil (sin red si tiene el idioma descargado). Lo dictado
    // se envía tal cual: lo que proponga el asistente hay que confirmarlo igualmente
    val startVoice = com.syncro.presentation.components.rememberVoiceInput("Por ejemplo: «mañana dentista a las 5»") { viewModel.send(it) }
    val focusInput = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(inputMode) {
        when (inputMode) {
            AssistantInputMode.VOICE -> startVoice()
            AssistantInputMode.TYPE -> runCatching { focusInput.requestFocus() }
            null -> return@LaunchedEffect
        }
        onInputModeHandled()
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Primero el permiso y luego la respuesta: así no asoma un instante el mensaje de "bloqueado"
        viewModel.onNotificationsAllowedChanged(context.notificationsAllowed())
        viewModel.answerDigest(DigestAnswer.ACCEPTED)
    }

    // Lo que está en pantalla queda leído (también las respuestas que llegan con el chat abierto)
    val messages = state?.conversation?.messages
    LaunchedEffect(messages) { if (messages != null) viewModel.markAllRead() }

    val thinking by viewModel.thinking.collectAsState()
    AssistantChatContent(
        conversation = state?.conversation,
        thinking = thinking,
        today = state?.today,
        firstSelectableDay = viewModel.firstSelectableDay(),
        onReply = { reply, selectedTaskIds, messageId ->
            when (reply) {
                ChatReply.ENABLE_DIGEST ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && context.canAskNotificationPermission()) {
                        context.markNotificationPermissionAsked()
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        // Sin diálogo que mostrar (Android 12 o denegado para siempre): se da por aceptado
                        // y, si Android lo bloquea, el asistente explica cómo activarlo en los ajustes
                        viewModel.answerDigest(DigestAnswer.ACCEPTED)
                    }
                ChatReply.NOT_NOW -> viewModel.answerDigest(DigestAnswer.DECLINED)
                ChatReply.LEFTOVERS_MOVE_ALL, ChatReply.LEFTOVERS_ONE_BY_ONE, ChatReply.LEFTOVERS_KEEP ->
                    viewModel.answerLeftovers(reply)
                ChatReply.FOCUS_CONFIRM, ChatReply.FOCUS_SKIP -> viewModel.answerFocus(reply, selectedTaskIds)
                ChatReply.PAYDAY_REGISTER -> {
                    viewModel.answerPayday(reply)
                    onRegisterSalary()
                }
                ChatReply.PAYDAY_LATER -> viewModel.answerPayday(reply)
                ChatReply.HABIT_REPEAT, ChatReply.HABIT_DISMISS -> viewModel.answerHabit(reply, messageId)
                ChatReply.STUCK_DONE, ChatReply.STUCK_DELETE, ChatReply.STUCK_KEEP -> viewModel.answerStuck(reply, messageId)
                // Las opciones se quedan hasta que se actualice: si vuelve sin actualizar, puede tocar otra vez
                ChatReply.UPDATE_NOW -> context.openInPlayStore()
                ChatReply.UPDATE_LATER -> viewModel.dismissUpdate()
                ChatReply.COMMAND_DO, ChatReply.COMMAND_EDIT, ChatReply.COMMAND_CANCEL, ChatReply.COMMAND_UNDO ->
                    viewModel.answerCommand(reply, messageId)
                ChatReply.LEAK_KEEP, ChatReply.LEAK_CANCEL -> viewModel.answerLeak(reply, messageId)
                ChatReply.REPLAN_MOVE, ChatReply.REPLAN_KEEP -> viewModel.answerReplan(reply)
                ChatReply.FOLLOWUP_OK, ChatReply.FOLLOWUP_POSTPONE -> viewModel.answerFollowUp(reply, messageId)
                ChatReply.BACKUP_NOW -> {
                    viewModel.answerBackup(reply)
                    onOpenBackup()
                }
                ChatReply.BACKUP_LATER -> viewModel.answerBackup(reply)
            }
        },
        onTaskAction = viewModel::resolveLeftover,
        onClearChat = viewModel::clearChat,
        input = input,
        onInputChange = { input = it },
        onSend = {
            viewModel.send(input)
            input = ""
        },
        onVoice = startVoice,
        inputFocus = focusInput
    )
}

/** Cómo se abre el chat desde fuera (widget, aviso): escribiendo o dictando. */
enum class AssistantInputMode { TYPE, VOICE }


/** Chat al estilo WhatsApp: el asistente a la izquierda, el usuario a la derecha y opciones para contestar. */
@Composable
fun AssistantChatContent(
    conversation: AssistantConversation?,
    /** Para los chips de día ("Hoy", "Ayer"…); sin él, la fecha. */
    today: LocalDate? = null,
    firstSelectableDay: LocalDate,
    /** La opción tocada, las tareas marcadas (si el mensaje lo permite) y el mensaje contestado. */
    onReply: (reply: ChatReply, selectedTaskIds: List<String>, messageId: String) -> Unit,
    onTaskAction: (taskId: String, action: TaskAction, otherDay: LocalDate?) -> Unit,
    onClearChat: () -> Unit,
    // La caja para escribir o dictar; sin [onSend], el chat es solo de respuestas rápidas
    input: String = "",
    onInputChange: (String) -> Unit = {},
    onSend: (() -> Unit)? = null,
    onVoice: (() -> Unit)? = null,
    inputFocus: androidx.compose.ui.focus.FocusRequester? = null,
    /** Lo que se acaba de enviar y aún se está entendiendo: se ve con "Pensando…". */
    thinking: String? = null
) {
    // Con la caja de escribir, la lista deja sitio solo para ella (la caja ya va sobre la barra de abajo)
    val listBottom = if (onSend != null) 16.dp else 140.dp
    val listState = rememberLazyListState()
    val messages = conversation?.messages.orEmpty()
    var confirmClear by remember { mutableStateOf(false) }
    // Tarea para la que se está eligiendo "Otro día"
    var pickingDayFor by remember { mutableStateOf<String?>(null) }
    // Al tocar una opción se ocultan en el acto (sin esperar a que se guarde la respuesta)
    var answeredIds by remember { mutableStateOf(emptySet<String>()) }
    var selections by remember { mutableStateOf(emptyMap<String, Set<String>>()) }

    // Al abrir, directamente al final; al llegar un mensaje nuevo, baja hasta él como en cualquier chat
    var scrolledToEnd by remember { mutableStateOf(false) }
    LaunchedEffect(messages.lastOrNull()?.id, messages.size, thinking) {
        if (messages.isEmpty()) return@LaunchedEffect
        val last = if (thinking != null) messages.size else messages.lastIndex
        if (scrolledToEnd) listState.animateScrollToItem(last) else listState.scrollToItem(last)
        scrolledToEnd = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ChatHeader(
            canClear = messages.isNotEmpty(),
            onClearClick = { confirmClear = true }
        )

        // Hasta que se arma la conversación, burbujas de esqueleto (así no aparece "No hay mensajes" un instante)
        LoadingContent(isReady = conversation != null, skeleton = { ChatSkeleton() }, modifier = Modifier.weight(1f)) {
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = listBottom),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MascotAvatar(size = 96.dp)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "No hay mensajes",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    // Abajo deja sitio a la barra de navegación flotante
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = listBottom),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                        // Como en WhatsApp: el día encima del primer mensaje de cada día
                        val newDay = index == 0 || messages[index - 1].day != message.day
                        // Solo el primero de una racha del mismo lado lleva el "pico" de la burbuja
                        val startsRun = newDay || messages[index - 1].fromAssistant != message.fromAssistant
                        Column(modifier = Modifier.animateItem()) {
                            if (newDay) {
                                message.day?.let {
                                    DayChip(chatDayLabel(it, today), Modifier.padding(top = if (index == 0) 0.dp else 12.dp))
                                }
                            }
                            Row(
                                modifier = Modifier.padding(top = if (startsRun) 12.dp else 0.dp)
                            ) {
                                // La cara del asistente junto al primer mensaje de cada racha suya; los
                                // siguientes dejan el hueco para que las burbujas sigan alineadas
                                if (message.fromAssistant) {
                                    if (startsRun) MascotAvatar(size = CHAT_AVATAR_SIZE) else Spacer(Modifier.width(CHAT_AVATAR_SIZE))
                                    Spacer(Modifier.width(8.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    // Tareas marcadas en este mensaje (prioridades); solo mientras se contesta
                                    val selected = selections[message.id].orEmpty()
                                    ChatBubble(
                                        message = message,
                                        withTail = startsRun,
                                        selected = selected,
                                        onToggleSelected = { taskId ->
                                            selections = selections + (message.id to (if (taskId in selected) selected - taskId else selected + taskId))
                                        },
                                        onTaskAction = { taskId, action ->
                                            if (action == TaskAction.OTHER_DAY) pickingDayFor = taskId
                                            else onTaskAction(taskId, action, null)
                                        }
                                    )
                                    // Por mensaje y opciones: tras "Hacerlo", el mismo mensaje trae "Deshacer" y esa sí se ve
                                    val answerKey = message.id + message.options.joinToString { it.reply.name }
                                    val options = if (answerKey in answeredIds) emptyList() else message.options
                                    if (options.isNotEmpty()) {
                                        ReplyOptions(
                                            options = options,
                                            // "Listo" sin nada marcado no significa nada: se desactiva
                                            isEnabled = { it != ChatReply.FOCUS_CONFIRM || selected.isNotEmpty() },
                                            onReply = { reply ->
                                                // "Actualizar" solo abre la tienda: si vuelve sin actualizar, los botones siguen
                                                if (reply != ChatReply.UPDATE_NOW) answeredIds = answeredIds + answerKey
                                                // En el orden de la lista, no en el que se tocaron
                                                onReply(reply, message.tasks.map { it.id }.filter { it in selected }, message.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (thinking != null) {
                        item(key = "thinking") { ThinkingRows(thinking, Modifier.animateItem()) }
                    }
                }
            }
        }

        if (onSend != null) {
            ChatInputBar(
                text = input,
                onTextChange = onInputChange,
                onSend = onSend,
                onVoice = onVoice,
                focusRequester = inputFocus
            )
        }
    }

    pickingDayFor?.let { taskId ->
        OtherDayPicker(
            firstSelectableDay = firstSelectableDay,
            onDismiss = { pickingDayFor = null },
            onPick = { day ->
                pickingDayFor = null
                onTaskAction(taskId, TaskAction.OTHER_DAY, day)
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("¿Vaciar el chat?") },
            text = { Text("Se borrarán todos los mensajes de la conversación.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearChat()
                }) { Text("Vaciar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancelar") }
            }
        )
    }
}

/** Foto del asistente junto a sus mensajes. */
private val CHAT_AVATAR_SIZE = 32.dp

/** El verde de "en línea" (el de WhatsApp), en el punto de la foto. */
private val OnlineGreen = Color(0xFF25D366)

/**
 * El chat mientras carga: unas burbujas grises del asistente (con su foto) y una del usuario, en
 * los mismos sitios que las de verdad.
 */
@Composable
private fun ChatSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // "Hoy"
        SkeletonBlock(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 56.dp, height = 24.dp),
            RoundedCornerShape(50)
        )
        listOf(
            true to listOf(240.dp to 64.dp, 200.dp to 44.dp),
            false to listOf(150.dp to 40.dp),
            true to listOf(260.dp to 84.dp)
        ).forEach { (fromAssistant, bubbles) ->
            Spacer(Modifier.height(12.dp))
            bubbles.forEachIndexed { index, (width, height) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (fromAssistant) Arrangement.Start else Arrangement.End
                ) {
                    if (fromAssistant) {
                        if (index == 0) SkeletonCircle(CHAT_AVATAR_SIZE) else Spacer(Modifier.width(CHAT_AVATAR_SIZE))
                        Spacer(Modifier.width(8.dp))
                    }
                    SkeletonBlock(Modifier.size(width = width, height = height), RoundedCornerShape(18.dp))
                }
            }
        }
    }
}

/** Como la cabecera de Inicio (título grande, subtítulo, botones redondos a la derecha) con la foto del asistente delante. */
@Composable
private fun ChatHeader(canClear: Boolean, onClearClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Foto de perfil como en WhatsApp: la cafetera es el asistente, con el punto verde de "en línea"
        Box {
            MascotAvatar(size = 52.dp, contentDescription = "Foto del asistente")
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    // Aro del color del fondo para que el punto se separe de la foto
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen)
                    .semantics { contentDescription = "En línea" }
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Asistente",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                "en línea",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (canClear) {
            SyncroIconButton(
                icon = Icons.Outlined.DeleteSweep,
                onClick = onClearClick,
                contentDescription = "Vaciar el chat"
            )
        }
    }
}

/** Lo que se acaba de enviar y, debajo, el asistente "pensando" mientras lo entiende. */
@Composable
private fun ThinkingRows(text: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.CenterEnd) {
            Surface(
                modifier = Modifier.widthIn(max = 320.dp),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 1.dp
            ) {
                Text(
                    text,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            MascotAvatar(size = CHAT_AVATAR_SIZE)
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Text(
                    "Pensando…",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    withTail: Boolean,
    selected: Set<String>,
    onToggleSelected: (taskId: String) -> Unit,
    onTaskAction: (taskId: String, action: TaskAction) -> Unit
) {
    val fromAssistant = message.fromAssistant
    val tail = if (withTail) 4.dp else 18.dp
    val shape = if (fromAssistant) {
        RoundedCornerShape(topStart = tail, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = tail, bottomEnd = 18.dp, bottomStart = 18.dp)
    }
    val textColor = if (fromAssistant) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (fromAssistant) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = shape,
            color = if (fromAssistant) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        message.text,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                    if (!fromAssistant) {
                        // El doble check de "leído", como en WhatsApp
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.DoneAll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (message.tasks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    val selectable = message.maxSelectable > 0
                    message.tasks.forEachIndexed { index, task ->
                        // Con acciones, cada tarea es un bloque: una línea las separa para que no se mezclen
                        if (index > 0 && message.taskTarget != null) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            )
                        }
                        val isSelected = task.id in selected
                        TaskRow(
                            task = task,
                            target = message.taskTarget,
                            selection = when {
                                !selectable -> null
                                // Con el cupo lleno, las demás no se pueden marcar (sí desmarcar)
                                else -> TaskSelection(isSelected, enabled = isSelected || selected.size < message.maxSelectable)
                            },
                            onToggle = { onToggleSelected(task.id) },
                            onAction = { onTaskAction(task.id, it) }
                        )
                    }
                    if (selectable) {
                        Text(
                            "${selected.size} de ${message.maxSelectable} elegidas",
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/** Si la tarea se puede marcar (prioridades): si lo está y si aún se puede tocar. */
private data class TaskSelection(val selected: Boolean, val enabled: Boolean)

/**
 * Una tarea dentro de la burbuja. En el modo "una a una" lleva debajo sus tres acciones; al elegir
 * prioridades se marca con una estrella tocando la fila.
 */
@Composable
private fun TaskRow(
    task: ChatTask,
    target: MoveTarget?,
    selection: TaskSelection?,
    onToggle: () -> Unit,
    onAction: (TaskAction) -> Unit
) {
    val rowModifier = if (selection != null) {
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .toggleable(value = selection.selected, enabled = selection.enabled, role = Role.Checkbox, onValueChange = { onToggle() })
    } else {
        Modifier
    }
    Column(modifier = rowModifier.padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.alpha(if (selection?.enabled == false) 0.4f else 1f)
        ) {
            Icon(
                when {
                    selection == null -> Icons.Outlined.RadioButtonUnchecked
                    selection.selected -> Icons.Rounded.Star
                    else -> Icons.Rounded.StarBorder
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (selection == null) 18.dp else 22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                task.detail?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (target != null) {
            // Las tres acciones en una sola fila y a todo el ancho de la burbuja: antes "Hecha" se
            // caía a otra línea y se mezclaba con la tarea siguiente
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaskActionChip(target.label, Icons.Outlined.Schedule, Modifier.weight(1f)) { onAction(TaskAction.MOVE_TO_TARGET) }
                TaskActionChip("Otro día", Icons.Outlined.CalendarMonth, Modifier.weight(1f)) { onAction(TaskAction.OTHER_DAY) }
                TaskActionChip("Hecha", Icons.Outlined.CheckCircle, Modifier.weight(1f)) { onAction(TaskAction.DONE) }
            }
        }
    }
}

@Composable
private fun TaskActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Las opciones de un mensaje, del lado del usuario: apiladas y del mismo ancho, la principal arriba
 * y rellena. En una fila se partían de cualquier manera con textos largos o letra grande.
 */
@Composable
private fun ReplyOptions(
    options: List<ChatOption>,
    isEnabled: (ChatReply) -> Boolean,
    onReply: (ChatReply) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val buttonModifier = Modifier
            .widthIn(max = 280.dp)
            .fillMaxWidth()
        options.forEachIndexed { index, option ->
            val label: @Composable () -> Unit = {
                Text(
                    option.label,
                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
            if (index == 0) {
                Button(
                    onClick = { onReply(option.reply) },
                    enabled = isEnabled(option.reply),
                    shape = RoundedCornerShape(14.dp),
                    modifier = buttonModifier
                ) { label() }
            } else {
                // Con el color principal: en gris parecían desactivados
                OutlinedButton(
                    onClick = { onReply(option.reply) },
                    enabled = isEnabled(option.reply),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = buttonModifier
                ) { label() }
            }
        }
    }
}

/** Selector de día para "Otro día"; solo deja elegir desde el día propuesto en adelante. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OtherDayPicker(firstSelectableDay: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // El DatePicker trabaja en milisegundos UTC a medianoche
    val firstMillis = firstSelectableDay.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = firstMillis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= firstMillis
            override fun isSelectableYear(year: Int) = year >= firstSelectableDay.year
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            }) { Text("Mover") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    ) {
        DatePicker(state = state)
    }
}

/** El chip de día del chat, como en WhatsApp: "Hoy", "Ayer", "Lunes" (esta semana) o "12 de octubre". */
internal fun chatDayLabel(day: LocalDate, today: LocalDate?): String = when {
    today == null -> day.format(DAY_MONTH)
    day == today -> "Hoy"
    day == today.minusDays(1) -> "Ayer"
    day.isAfter(today.minusDays(7)) && day.isBefore(today) -> day.format(WEEKDAY).replaceFirstChar { it.uppercase() }
    day.year == today.year -> day.format(DAY_MONTH)
    else -> day.format(DAY_MONTH_YEAR)
}

private val SPANISH = Locale.forLanguageTag("es-ES")
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", SPANISH)
private val DAY_MONTH = DateTimeFormatter.ofPattern("d 'de' MMMM", SPANISH)
private val DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", SPANISH)

@Composable
private fun DayChip(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Abre Syncro en Google Play para actualizar: en la app de la tienda si está, si no en el navegador.
 */
private fun Context.openInPlayStore() {
    val inStore = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
        .setPackage(PLAY_STORE_PACKAGE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(inStore)
    } catch (e: ActivityNotFoundException) {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private const val PLAY_STORE_PACKAGE = "com.android.vending"

/**
 * La caja de abajo, como en WhatsApp: escribir y enviar, o el micro para dictar. Con el teclado
 * abierto sube con él; si no, queda encima de la barra de navegación flotante. Con la caja vacía
 * se ve un ejemplo de lo que se puede decir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onVoice: (() -> Unit)?,
    focusRequester: androidx.compose.ui.focus.FocusRequester?
) {
    val keyboardOpen = WindowInsets.isImeVisible
    val example = remember { com.syncro.domain.model.COMMAND_EXAMPLES.random() }
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            // Con el teclado, la pantalla ya acaba encima de él (MainScaffold); sin él, la caja va sobre la barra flotante
            .padding(bottom = if (keyboardOpen) 0.dp else LocalFloatingNavSpace.current)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = { Text("Ej.: $example", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            shape = RoundedCornerShape(24.dp),
            maxLines = 4,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                imeAction = androidx.compose.ui.text.input.ImeAction.Send
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { if (text.isNotBlank()) onSend() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .weight(1f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        )
        Spacer(Modifier.width(8.dp))
        val canSend = text.isNotBlank()
        FilledIconButton(
            onClick = { if (canSend) onSend() else onVoice?.invoke() },
            enabled = canSend || onVoice != null,
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                if (canSend) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                contentDescription = if (canSend) "Enviar" else "Dictar"
            )
        }
    }
}

