package com.syncro.presentation.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.isCardioExercise
import com.syncro.presentation.components.SyncroIconButton
import java.util.UUID

/**
 * Crear o cambiar una rutina: nombre ("Empuje") y sus ejercicios, cada uno con sus series y los kg
 * y repeticiones previstos (los kg se pueden dejar vacíos: al entrenar se ve lo de la última vez).
 */
@Composable
internal fun RoutineEditorContent(
    initial: WorkoutRoutine,
    isNew: Boolean,
    usedExercises: List<String>,
    onBack: () -> Unit,
    onSave: (WorkoutRoutine) -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var name by remember { mutableStateOf(initial.name) }
    val exercises = remember { mutableStateListOf<WorkoutExercise>().apply { addAll(initial.exercises) } }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            SyncroIconButton(icon = Icons.AutoMirrored.Outlined.ArrowBack, onClick = onBack, contentDescription = "Volver")
            Spacer(Modifier.width(12.dp))
            Text(
                if (isNew) "Nueva rutina" else "Editar rutina",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { onSave(initial.copy(name = name, exercises = exercises.toList())) },
                colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Guardar", fontWeight = FontWeight.Bold) }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            item(key = "name") {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la rutina") },
                    placeholder = { Text("Empuje, Pierna, Torso…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            itemsIndexed(exercises, key = { _, e -> e.id }) { index, exercise ->
                ExerciseCard(
                    exercise = exercise,
                    previous = null,
                    onChange = { exercises[index] = it },
                    onRemove = { exercises.removeAt(index) },
                    onMoveUp = if (index > 0) ({ exercises.add(index - 1, exercises.removeAt(index)) }) else null,
                    onMoveDown = if (index < exercises.lastIndex) ({ exercises.add(index + 1, exercises.removeAt(index)) }) else null
                )
            }
            item(key = "footer") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 32.dp)
                ) {
                    if (exercises.isEmpty()) {
                        Text(
                            "Añade los ejercicios de esta rutina. En cada uno pones cuántas series, los kg y las repeticiones.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { picking = true },
                        colors = ButtonDefaults.buttonColors(containerColor = WorkoutAccent.copy(alpha = 0.14f), contentColor = WorkoutAccent),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Añadir ejercicio", fontWeight = FontWeight.Bold)
                    }
                    if (onDelete != null) {
                        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Eliminar rutina", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (picking) {
        ExercisePickerSheet(
            usedExercises = usedExercises,
            onDismiss = { picking = false },
            onAdd = { names ->
                picking = false
                exercises.addAll(names.map(::newRoutineExercise))
            }
        )
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar «${initial.name}»?") },
            text = { Text("Los entrenos que hiciste con ella siguen en el historial.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
        )
    }
}

/**
 * Un ejercicio nuevo en una rutina: 3 series de 10, sin kg (se ponen al entrenar o aquí). El cardio
 * (cinta, bici…) empieza con una sola serie vacía, de tiempo y km.
 */
internal fun newRoutineExercise(name: String) = WorkoutExercise(
    id = UUID.randomUUID().toString(),
    name = name,
    sets = if (isCardioExercise(name)) listOf(WorkoutSet()) else List(3) { WorkoutSet(reps = 10) }
)
