package com.syncro.presentation.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.EXERCISE_CATALOG
import com.syncro.domain.model.exerciseKey
import com.syncro.domain.model.exerciseSuggestions
import com.syncro.domain.model.toSentenceCase

/**
 * Elegir ejercicios para una rutina o un entreno: buscador con los que ya usó el usuario y los del
 * catálogo (con su músculo), varios a la vez, y "Añadir «…»" para uno que no está.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExercisePickerSheet(
    usedExercises: List<String>,
    onDismiss: () -> Unit,
    onAdd: (List<String>) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        ExercisePickerContent(usedExercises, onAdd)
    }
}

@Composable
internal fun ExercisePickerContent(usedExercises: List<String>, onAdd: (List<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    val muscles = remember { EXERCISE_CATALOG.associate { exerciseKey(it.name) to it.muscle.label } }
    val results = exerciseSuggestions(query, usedExercises)
    val typed = query.trim().toSentenceCase()
    val canAddTyped = typed.isNotBlank() && results.none { exerciseKey(it) == exerciseKey(typed) }

    fun toggle(name: String) {
        if (name in selected) selected.remove(name) else selected.add(name)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Text("Añadir ejercicios", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar o escribir uno nuevo") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            if (canAddTyped) {
                item(key = "typed") {
                    PickerRow(
                        name = "Añadir «$typed»",
                        detail = "Ejercicio nuevo",
                        selected = typed in selected,
                        icon = Icons.Rounded.Add,
                        onClick = { toggle(typed) }
                    )
                }
            }
            items(results, key = { exerciseKey(it) }) { name ->
                PickerRow(
                    name = name,
                    detail = muscles[exerciseKey(name)] ?: "Tuyo",
                    selected = name in selected,
                    onClick = { toggle(name) }
                )
            }
        }
        Button(
            onClick = { onAdd(selected.toList()) },
            enabled = selected.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .height(52.dp)
        ) {
            Text(
                if (selected.isEmpty()) "Elige uno o varios" else "Añadir (${selected.size})",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PickerRow(
    name: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Icon(
            when {
                selected -> Icons.Rounded.CheckCircle
                icon != null -> icon
                else -> Icons.Rounded.RadioButtonUnchecked
            },
            contentDescription = null,
            tint = if (selected) WorkoutAccent else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
