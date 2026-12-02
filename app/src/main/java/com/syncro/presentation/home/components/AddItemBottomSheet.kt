package com.syncro.presentation.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FitnessCenter
import com.syncro.presentation.theme.Pink500
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncro.presentation.theme.Cyan400
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.Amber500

@Composable
fun AddItemBottomSheet(
    onDismiss: () -> Unit,
    onQuickTaskClick: () -> Unit,
    onDetailedEventClick: () -> Unit,
    onNoteClick: () -> Unit,
    // Empezar un entreno (rutina con series, kg y repeticiones); null = no se ofrece
    onWorkoutClick: (() -> Unit)? = null
) {
    AddOptionsSheet(title = "Crear nuevo", onDismiss = onDismiss) {
        AddOptionItem(
            title = "Tarea rápida",
            description = "Solo un título y el día. Ej: Tirar la basura.",
            icon = Icons.Outlined.FlashOn,
            iconColor = Cyan400,
            onClick = onQuickTaskClick
        )

        Spacer(modifier = Modifier.height(16.dp))

        AddOptionItem(
            title = "Evento detallado",
            description = "Añade duración, categoría, prioridad y subtareas.",
            icon = Icons.Outlined.CalendarMonth,
            iconColor = Emerald500,
            onClick = onDetailedEventClick
        )

        Spacer(modifier = Modifier.height(16.dp))

        AddOptionItem(
            title = "Nota personal",
            description = "Guarda ideas, libros o pensamientos en tu libreta.",
            icon = Icons.Outlined.EditNote,
            iconColor = Amber500,
            onClick = onNoteClick
        )

        onWorkoutClick?.let { onClick ->
            Spacer(modifier = Modifier.height(16.dp))

            AddOptionItem(
                title = "Entreno",
                description = "Empieza una rutina y apunta cada serie: kg y repeticiones.",
                icon = Icons.Outlined.FitnessCenter,
                iconColor = Pink500,
                onClick = onClick
            )
        }
    }
}

/**
 * Hoja que sale al tocar el "+": un título y la lista de cosas que se pueden crear
 * ([AddOptionItem]). La usan Inicio, Calendario y Ahorros.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOptionsSheet(
    title: String,
    onDismiss: () -> Unit,
    options: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
        },
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cerrar",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            options()
        }
    }
}

@Composable
fun AddOptionItem(
    title: String,
    description: String,
    icon: ImageVector,
    iconColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, 
            MaterialTheme.colorScheme.outline.copy(alpha = 0.05f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}
