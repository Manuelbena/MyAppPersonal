package com.syncro.presentation.savings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.SavingsTargetProgress
import com.syncro.domain.model.TARGET_EMOJIS
import com.syncro.domain.model.emoji
import com.syncro.domain.model.label
import com.syncro.domain.model.parseEuroCents
import com.syncro.presentation.components.DeleteItemButton
import com.syncro.presentation.components.GradientSheetInsets
import com.syncro.presentation.components.SheetDragHandle
import com.syncro.presentation.components.SubtaskProgress
import com.syncro.presentation.event.transparentTextFieldColors

/*
 * Objetivos de ahorro en Ahorros: "💻 PC nuevo · 420 de 1.200 €" con su barra. Lo apartado se suma
 * de los movimientos de "Ahorro e inversión" que se apuntan para cada objetivo.
 */

/**
 * La tarjeta de objetivos: uno por fila con su barra (tocarlo lo cambia o lo borra) y "Nuevo
 * objetivo". Sin ninguno, una línea que explica para qué sirve.
 */
@Composable
fun SavingsTargetsCard(
    targets: List<SavingsTargetProgress>,
    onOpen: (SavingsTarget) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MovementCategory.SAVINGS.color
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.10f), Color.Transparent)))
                .padding(vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "🎯 Objetivos de ahorro",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onCreate) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nuevo", fontWeight = FontWeight.SemiBold)
                }
            }
            if (targets.isEmpty()) {
                Text(
                    "¿Ahorras para algo? Crea un objetivo y, al apuntar un gasto de " +
                        "${MovementCategory.SAVINGS.emoji} ${MovementCategory.SAVINGS.label}, elige para cuál es.",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            targets.forEach { progress -> TargetRow(progress, accent, onClick = { onOpen(progress.target) }) }
        }
    }
}

@Composable
private fun TargetRow(progress: SavingsTargetProgress, accent: Color, onClick: () -> Unit) {
    val target = progress.target
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${target.emoji} ${target.name}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (progress.reached) "¡Conseguido! 🎉" else "${progress.percent} %",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        SubtaskProgress(
            done = progress.percent,
            total = 100,
            color = accent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
        )
        Text(
            if (progress.reached) {
                "${formatEuros(progress.savedCents)} de ${formatEuros(target.targetCents)}"
            } else {
                "${formatEuros(progress.savedCents)} de ${formatEuros(target.targetCents)} · faltan ${formatEuros(progress.remainingCents)}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Crear (sin [existing]) o cambiar un objetivo: emoji, nombre y meta. Al cambiarlo, también se puede borrar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsTargetSheet(
    existing: SavingsTarget?,
    onDismiss: () -> Unit,
    onSave: (name: String, targetCents: Long, emoji: String) -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        contentWindowInsets = { GradientSheetInsets },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        SavingsTargetContent(existing, onSave, onDelete)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavingsTargetContent(
    existing: SavingsTarget?,
    onSave: (name: String, targetCents: Long, emoji: String) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var amountText by remember { mutableStateOf(existing?.targetCents?.toAmountInput().orEmpty()) }
    var emoji by remember { mutableStateOf(existing?.emoji ?: TARGET_EMOJIS.first()) }
    val targetCents = parseEuroCents(amountText)
    val accent = MovementCategory.SAVINGS.color
    val canSave = name.isNotBlank() && targetCents != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.18f), Color.Transparent)))
                .padding(horizontal = 24.dp)
        ) {
            SheetDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (existing == null) "Nuevo objetivo" else "Editar objetivo",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = { if (canSave) onSave(name, targetCents!!, emoji) },
                    enabled = canSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            }
            TextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("¿Para qué ahorras? Ej: PC nuevo") },
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                colors = transparentTextFieldColors(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TextField(
                value = amountText,
                onValueChange = { if (AMOUNT_INPUT.matches(it)) amountText = it },
                label = { Text("Meta") },
                placeholder = { Text("1.200") },
                suffix = { Text("€") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TARGET_EMOJIS.forEach { option ->
                    val selected = option == emoji
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .clickable(role = Role.RadioButton, onClickLabel = "Elegir $option") { emoji = option },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(option, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (existing != null) {
                Spacer(Modifier.height(8.dp))
                DeleteItemButton(
                    label = "Borrar objetivo",
                    confirmTitle = "¿Borrar «${existing.name}»?",
                    warning = "Lo que has apartado para él sigue contando como ahorro, solo que sin objetivo.",
                    onDelete = onDelete,
                    feminine = false
                )
            }
        }
    }
}
