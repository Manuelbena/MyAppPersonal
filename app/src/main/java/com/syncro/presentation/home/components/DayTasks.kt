package com.syncro.presentation.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.runtime.key
import com.syncro.presentation.components.SwipeAction
import com.syncro.presentation.components.SwipeActions
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.model.isSelfCare
import com.syncro.presentation.components.SubtaskProgress
import com.syncro.presentation.components.toDisplayTime
import com.syncro.presentation.theme.Emerald500

/**
 * Las tareas del día, sin tarjeta: una cabecera con cuántas van, la racha y una barra fina de
 * progreso; debajo, las pendientes como filas cómodas de tocar (el círculo la marca, el resto de la
 * fila abre su detalle). Las hechas no estorban: se recogen en "Hechas (n)", que se despliega para
 * verlas o desmarcarlas. Las tareas solo tienen día: la hora se muestra solo en las antiguas que la tenían.
 */
@Composable
fun DayTasks(
    tasks: List<SyncroItem.Task>,
    onToggle: (SyncroItem.Task) -> Unit,
    onClick: (SyncroItem.Task) -> Unit,
    modifier: Modifier = Modifier,
    // Días seguidos con todo hecho; se enseña desde 2 (uno solo aún no es racha)
    streak: Int = 0,
    // "＋ Añadir tarea" al final: se escribe el título y se guarda con Intro. Null = sin esa fila
    onAddTask: ((String) -> Unit)? = null,
    // Deslizar a la derecha la borra (a la izquierda la marca); null = sin deslizar
    onDelete: ((SyncroItem.Task) -> Unit)? = null
) {
    if (tasks.isEmpty() && onAddTask == null) return
    val accent = Emerald500
    val pending = tasks.filterNot { it.isCompleted }
    val done = tasks.filter { it.isCompleted }
    var showDone by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth().animateContentSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                "Tareas",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    tasks.isEmpty() -> "Ninguna por ahora"
                    pending.isEmpty() -> "¡Todo hecho! 🎉"
                    else -> "${done.size} de ${tasks.size}"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = if (tasks.isNotEmpty() && pending.isEmpty()) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (streak >= MIN_STREAK_SHOWN) {
                Text(
                    "🔥 $streak días",
                    modifier = Modifier.semantics { contentDescription = "Racha de $streak días con todo hecho" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (tasks.isNotEmpty()) {
            SubtaskProgress(
                done = done.size,
                total = tasks.size,
                color = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }

        // Los hábitos de cuidado (agua, estirar, creatina…) van aparte, en "Cuidarme"
        val (selfCare, others) = pending.partition { it.isSelfCare }
        others.forEachIndexed { index, task ->
            if (index > 0) TaskDivider()
            SwipeableTaskRow(task, accent, onToggle, onClick, onDelete)
        }

        // Justo después de las pendientes: donde iría la tarea nueva
        if (onAddTask != null) {
            if (others.isNotEmpty()) TaskDivider()
            AddTaskRow(accent, onAddTask)
        }

        if (selfCare.isNotEmpty()) {
            val allSelfCare = tasks.filter { it.isSelfCare }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 2.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    "🌿 Cuidarme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${allSelfCare.count { it.isCompleted }} de ${allSelfCare.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            selfCare.forEachIndexed { index, task ->
                if (index > 0) TaskDivider()
                SwipeableTaskRow(task, accent, onToggle, onClick, onDelete)
            }
        }

        if (done.isNotEmpty()) {
            if (pending.isNotEmpty()) TaskDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { showDone = !showDone }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Hechas (${done.size})",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    if (showDone) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (showDone) "Ocultar las hechas" else "Ver las hechas",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                visible = showDone,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    done.forEach { task -> SwipeableTaskRow(task, accent, onToggle, onClick, onDelete) }
                }
            }
        }
    }
}

/** Una tarea: el círculo (zona táctil grande) la marca o desmarca; el resto de la fila abre su detalle. */
@Composable
private fun TaskRow(
    task: SyncroItem.Task,
    accent: androidx.compose.ui.graphics.Color,
    onToggle: (SyncroItem.Task) -> Unit,
    onClick: (SyncroItem.Task) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(task) }
            .heightIn(min = 56.dp)
            .padding(start = 12.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { onToggle(task) }, modifier = Modifier.size(48.dp)) {
            Icon(
                if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (task.isCompleted) "Marcar como pendiente" else "Marcar como hecha",
                tint = if (task.isCompleted) accent else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!task.description.isNullOrBlank()) {
                Text(
                    task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!task.isAllDay) {
            Text(
                task.time.toDisplayTime(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * "＋ Añadir tarea": al tocarla se convierte en un campo con el teclado abierto. Intro guarda y deja
 * el campo listo para otra (así se apuntan varias seguidas); vacío y al perder el foco vuelve a
 * ser la fila. Para la nota o el día, la hoja de tarea nueva del "+".
 */
@Composable
private fun AddTaskRow(accent: androidx.compose.ui.graphics.Color, onAdd: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    // Al aparecer, el campo aún no tiene el foco: solo se cierra si lo pierde después de tenerlo
    var hadFocus by remember { mutableStateOf(false) }
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!editing) Modifier.clickable(role = Role.Button, onClickLabel = "Añadir tarea") { editing = true } else Modifier)
            .heightIn(min = 56.dp)
            .padding(start = 12.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(4.dp))
        if (!editing) {
            Text("Añadir tarea", style = MaterialTheme.typography.bodyLarge, color = accent)
        } else {
            val save = {
                val title = text.trim()
                if (title.isNotEmpty()) {
                    onAdd(title)
                    text = ""
                } else {
                    editing = false
                }
            }
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        if (it.isFocused) hadFocus = true
                        else if (hadFocus && text.isBlank()) { editing = false; hadFocus = false }
                    },
                decorationBox = { field ->
                    if (text.isEmpty()) {
                        Text("¿Qué tienes que hacer?", style = textStyle, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                    field()
                }
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
        }
    }
}

/** Línea fina alineada con el texto de las tareas (después del círculo). */
@Composable
private fun TaskDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp, end = 24.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
    )
}

/** Una racha de un día no dice nada: se enseña a partir de dos. */
private const val MIN_STREAK_SHOWN = 2

/**
 * Una tarea con los atajos de deslizar: a la derecha se borra (con "Deshacer" en Inicio) y a la
 * izquierda se marca hecha o pendiente. Sin [onDelete], la fila de siempre.
 */
@Composable
private fun SwipeableTaskRow(
    task: SyncroItem.Task,
    accent: androidx.compose.ui.graphics.Color,
    onToggle: (SyncroItem.Task) -> Unit,
    onClick: (SyncroItem.Task) -> Unit,
    onDelete: ((SyncroItem.Task) -> Unit)?
) {
    if (onDelete == null) {
        TaskRow(task, accent, onToggle, onClick)
        return
    }
    key(task.id) {
        SwipeActions(
            onSwipeRight = SwipeAction(Icons.Rounded.Delete, "Eliminar", MaterialTheme.colorScheme.error, removesItem = true) { onDelete(task) },
            onSwipeLeft = SwipeAction(
                if (task.isCompleted) Icons.Rounded.RestartAlt else Icons.Rounded.CheckCircle,
                if (task.isCompleted) "Pendiente" else "Hecha",
                accent,
                removesItem = false
            ) { onToggle(task) },
            shape = androidx.compose.ui.graphics.RectangleShape
        ) {
            // Fondo propio: si no, al deslizar se vería a través lo que asoma debajo
            Box(Modifier.background(MaterialTheme.colorScheme.background)) {
                TaskRow(task, accent, onToggle, onClick)
            }
        }
    }
}
