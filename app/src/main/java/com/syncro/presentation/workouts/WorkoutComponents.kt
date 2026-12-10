package com.syncro.presentation.workouts

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.MAX_REPS
import com.syncro.domain.model.REST_OPTIONS_SECONDS
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.formatKg
import com.syncro.domain.model.formatKm
import com.syncro.domain.model.isCardioExercise
import com.syncro.domain.model.parseKm
import com.syncro.domain.model.MAX_CARDIO_SECONDS
import com.syncro.domain.model.parseKg
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.Pink500

/** El color de la sección: el de la categoría Deporte. */
internal val WorkoutAccent = Pink500

/**
 * Un ejercicio con su tabla de series, como en las apps de gimnasio: SERIE · (ANTERIOR) · KG ·
 * REPS · (✓). En el entreno ([onToggleDone] no null) cada serie se marca hecha y se ve lo de la
 * última vez; en el editor de rutinas solo se escriben los kg y repeticiones previstos.
 */
@Composable
internal fun ExerciseCard(
    exercise: WorkoutExercise,
    previous: List<WorkoutSet>?,
    onChange: (WorkoutExercise) -> Unit,
    onRemove: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onToggleDone: ((setIndex: Int) -> Unit)? = null
) {
    val inSession = onToggleDone != null
    val cardio = isCardioExercise(exercise.name)
    var menu by remember { mutableStateOf(false) }
    var pickRest by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WorkoutAccent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones de ${exercise.name}")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Descanso: ${restText(exercise.restSeconds)}") }, onClick = { menu = false; pickRest = true })
                        onMoveUp?.let { DropdownMenuItem(text = { Text("Subir") }, onClick = { menu = false; it() }) }
                        onMoveDown?.let { DropdownMenuItem(text = { Text("Bajar") }, onClick = { menu = false; it() }) }
                        DropdownMenuItem(
                            text = { Text("Quitar ejercicio", color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onRemove() }
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { pickRest = true }
                    .padding(vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "Descanso ${restText(exercise.restSeconds)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))

            SetTableHeader(inSession, cardio)
            exercise.sets.forEachIndexed { index, set ->
                SetRow(
                    number = index + 1,
                    set = set,
                    previous = previous?.getOrNull(index),
                    inSession = inSession,
                    cardio = cardio,
                    onChange = { changed -> onChange(exercise.copy(sets = exercise.sets.toMutableList().also { it[index] = changed })) },
                    onRemove = { onChange(exercise.copy(sets = exercise.sets.toMutableList().also { it.removeAt(index) })) },
                    onToggleDone = { onToggleDone?.invoke(index) }
                )
            }
            TextButton(
                onClick = {
                    // La serie nueva copia la última (lo normal es repetir peso y repeticiones, o tiempo y km)
                    val last = exercise.sets.lastOrNull()
                    onChange(exercise.copy(sets = exercise.sets + (last?.copy(done = false) ?: WorkoutSet())))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Añadir serie", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (pickRest) {
        RestPickerDialog(
            current = exercise.restSeconds,
            onPick = {
                pickRest = false
                onChange(exercise.copy(restSeconds = it))
            },
            onDismiss = { pickRest = false }
        )
    }
}

private val NumberColumn = 36.dp
private val KgColumn = 72.dp
private val RepsColumn = 60.dp
private val CheckColumn = 44.dp

@Composable
private fun SetTableHeader(inSession: Boolean, cardio: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
    ) {
        HeaderText("SERIE", Modifier.width(NumberColumn))
        HeaderText(if (inSession) "ANTERIOR" else "", Modifier.weight(1f), TextAlign.Start)
        HeaderText(if (cardio) "MIN" else "KG", Modifier.width(KgColumn))
        HeaderText(if (cardio) "KM" else "REPS", Modifier.width(RepsColumn))
        Spacer(Modifier.width(CheckColumn))
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier, align: TextAlign = TextAlign.Center) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = modifier
    )
}

@Composable
private fun SetRow(
    number: Int,
    set: WorkoutSet,
    previous: WorkoutSet?,
    inSession: Boolean,
    cardio: Boolean,
    onChange: (WorkoutSet) -> Unit,
    onRemove: () -> Unit,
    onToggleDone: () -> Unit
) {
    val background by animateColorAsState(
        if (set.done) Emerald500.copy(alpha = 0.14f) else Color.Transparent,
        label = "setDone"
    )
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(vertical = 3.dp)
    ) {
        // El número de serie: tocarlo deja quitarla
        Box(Modifier.width(NumberColumn), contentAlignment = Alignment.Center) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { menu = true }
                    .semantics { contentDescription = "Serie $number" }
            ) {
                Text("$number", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Quitar serie $number", color = MaterialTheme.colorScheme.error) },
                    onClick = { menu = false; onRemove() }
                )
            }
        }
        Text(
            if (inSession) previous?.let(::setText) ?: "—" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (cardio) {
            MinutesCell(
                seconds = set.seconds,
                placeholder = previous?.seconds?.let { (it / 60).toString() } ?: "0",
                onChange = { onChange(set.copy(seconds = it)) },
                modifier = Modifier.width(KgColumn)
            )
            KmCell(
                meters = set.meters,
                placeholder = previous?.meters?.let(::formatKm) ?: "0",
                onChange = { onChange(set.copy(meters = it)) },
                modifier = Modifier.width(RepsColumn)
            )
        } else {
            KgCell(
                grams = set.weightGrams,
                placeholder = previous?.weightGrams?.let(::formatKg) ?: "0",
                onChange = { onChange(set.copy(weightGrams = it)) },
                modifier = Modifier.width(KgColumn)
            )
            RepsCell(
                reps = set.reps,
                placeholder = previous?.reps?.toString() ?: "0",
                onChange = { onChange(set.copy(reps = it)) },
                modifier = Modifier.width(RepsColumn)
            )
        }
        Box(Modifier.width(CheckColumn), contentAlignment = Alignment.Center) {
            if (inSession) {
                val label = if (set.done) "Serie $number hecha" else "Marcar serie $number"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (set.done) Emerald500 else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onToggleDone)
                        .semantics { contentDescription = label }
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (set.done) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Close, contentDescription = "Quitar serie $number", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Casilla de kg. El texto es local: "62," aún no es un peso, pero no se borra mientras se escribe;
 * solo se pisa cuando el valor cambia desde fuera (otro número que no sale de este texto).
 */
@Composable
private fun KgCell(grams: Int?, placeholder: String, onChange: (Int?) -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf(grams?.let(::formatKg).orEmpty()) }
    LaunchedEffect(grams) {
        if (parseKg(text) != grams) text = grams?.let(::formatKg).orEmpty()
    }
    NumberField(
        value = text,
        placeholder = placeholder,
        keyboardType = KeyboardType.Decimal,
        onValueChange = { typed ->
            if (typed.length <= 8 && typed.all { it.isDigit() || it == ',' || it == '.' }) {
                text = typed
                onChange(parseKg(typed))
            }
        },
        modifier = modifier
    )
}

/** Minutos de una serie de cardio (se guardan en segundos). */
@Composable
private fun MinutesCell(seconds: Int?, placeholder: String, onChange: (Int?) -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf(seconds?.let { (it / 60).toString() }.orEmpty()) }
    LaunchedEffect(seconds) {
        if (text.toIntOrNull()?.times(60) != seconds) text = seconds?.let { (it / 60).toString() }.orEmpty()
    }
    NumberField(
        value = text,
        placeholder = placeholder,
        keyboardType = KeyboardType.Number,
        onValueChange = { typed ->
            if (typed.length <= 3 && typed.all { it.isDigit() }) {
                text = typed
                onChange(typed.toIntOrNull()?.times(60)?.coerceAtMost(MAX_CARDIO_SECONDS))
            }
        },
        modifier = modifier
    )
}

/** Km de una serie de cardio, con coma como los kg ("5,2"). */
@Composable
private fun KmCell(meters: Int?, placeholder: String, onChange: (Int?) -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf(meters?.let(::formatKm).orEmpty()) }
    LaunchedEffect(meters) {
        if (parseKm(text) != meters) text = meters?.let(::formatKm).orEmpty()
    }
    NumberField(
        value = text,
        placeholder = placeholder,
        keyboardType = KeyboardType.Decimal,
        onValueChange = { typed ->
            if (typed.length <= 7 && typed.all { it.isDigit() || it == ',' || it == '.' }) {
                text = typed
                onChange(parseKm(typed))
            }
        },
        modifier = modifier
    )
}

@Composable
private fun RepsCell(reps: Int?, placeholder: String, onChange: (Int?) -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf(reps?.toString().orEmpty()) }
    LaunchedEffect(reps) {
        if (text.toIntOrNull() != reps) text = reps?.toString().orEmpty()
    }
    NumberField(
        value = text,
        placeholder = placeholder,
        keyboardType = KeyboardType.Number,
        onValueChange = { typed ->
            if (typed.length <= 3 && typed.all { it.isDigit() }) {
                text = typed
                onChange(typed.toIntOrNull()?.coerceAtMost(MAX_REPS))
            }
        },
        modifier = modifier
    )
}

@Composable
private fun NumberField(
    value: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    modifier: Modifier
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(WorkoutAccent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(vertical = 8.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center
                    )
                }
                inner()
            }
        }
    )
}

@Composable
private fun RestPickerDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Descanso entre series") },
        text = {
            Column {
                REST_OPTIONS_SECONDS.forEach { seconds ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPick(seconds) }
                    ) {
                        RadioButton(selected = seconds == current, onClick = { onPick(seconds) })
                        Text(restText(seconds))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
