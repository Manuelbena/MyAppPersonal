package com.syncro.presentation.event

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.EventGuest
import com.syncro.domain.model.GuestResponse
import com.syncro.domain.model.isValidGuestEmail
import com.syncro.domain.model.normalizeGuestEmail
import com.syncro.presentation.components.InfoDivider
import com.syncro.presentation.theme.Amber500
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.Slate500

/**
 * "Compartir con": los invitados del evento en el formulario. Se escribe un correo (Intro lo
 * añade) o se toca una sugerencia (a quien más se invita). Si el evento no es nuestro, la lista es
 * solo de lectura: los invitados los cambia quien lo organiza.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GuestsPicker(
    guests: List<EventGuest>,
    suggestions: List<String>,
    editable: Boolean,
    accent: Color,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    fun add() {
        if (input.isBlank()) return
        if (!isValidGuestEmail(input)) {
            showError = true
            return
        }
        onAdd(normalizeGuestEmail(input))
        input = ""
        showError = false
    }

    Column {
        guests.forEachIndexed { index, guest ->
            if (index > 0) InfoDivider()
            GuestRow(guest, accent, onRemove = if (editable && !guest.isOrganizer) ({ onRemove(guest.email) }) else null)
        }
        if (editable) {
            if (guests.isNotEmpty()) InfoDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = {
                        input = it
                        showError = false
                    },
                    placeholder = {
                        Text("Correo de Google de quien quieras", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) ({ Text("Eso no parece un correo") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    colors = transparentTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                if (input.isNotBlank()) {
                    FilledTonalIconButton(
                        onClick = { add() },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = accent.copy(alpha = 0.15f),
                            contentColor = accent
                        )
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Invitar")
                    }
                }
            }
        }
    }

    val pending = suggestions.filter { email -> guests.none { it.email == email } }
    if (editable && pending.isNotEmpty()) {
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pending.forEach { email ->
                SuggestionChip(
                    onClick = { onAdd(email) },
                    label = { Text(email, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = SuggestionChipDefaults.suggestionChipColors(iconContentColor = accent),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(50)
                )
            }
        }
    }
}

/** Un invitado: inicial, nombre (o correo), qué ha contestado y, si se puede, quitarlo. */
@Composable
internal fun GuestRow(guest: EventGuest, accent: Color, onRemove: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = if (onRemove == null) 16.dp else 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                guest.displayName.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                guest.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                guestStatusText(guest),
                style = MaterialTheme.typography.bodySmall,
                color = guest.statusColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Quitar a ${guest.displayName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** "Organiza · laura@gmail.com", "Va · …", "No va · …", "Quizá · …", "Sin contestar · …". */
internal fun guestStatusText(guest: EventGuest): String {
    val status = when {
        guest.isOrganizer -> "Organiza"
        else -> when (guest.response) {
            GuestResponse.ACCEPTED -> "Va"
            GuestResponse.DECLINED -> "No va"
            GuestResponse.MAYBE -> "Quizá"
            GuestResponse.PENDING -> "Sin contestar"
        }
    }
    return "$status · ${guest.email}"
}

@Composable
private fun EventGuest.statusColor(): Color = when {
    isOrganizer -> MaterialTheme.colorScheme.onSurfaceVariant
    response == GuestResponse.ACCEPTED -> Emerald500
    response == GuestResponse.DECLINED -> MaterialTheme.colorScheme.error
    response == GuestResponse.MAYBE -> Amber500
    else -> Slate500
}

/** "Con Laura", "Con Laura y Pablo", "Con Laura y 2 más": el resumen de con quién se comparte. */
internal fun sharedWithText(guests: List<EventGuest>): String {
    val names = guests.map { it.displayName }
    return when (names.size) {
        0 -> ""
        1 -> "Con ${names[0]}"
        2 -> "Con ${names[0]} y ${names[1]}"
        else -> "Con ${names[0]} y ${names.size - 1} más"
    }
}
