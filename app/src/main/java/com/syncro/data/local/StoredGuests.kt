package com.syncro.data.local

import com.syncro.domain.model.EventGuest
import com.syncro.domain.model.GuestResponse

/*
 * Los invitados de un evento como texto en Room: uno por registro (U+001E), y en cada uno correo,
 * nombre, respuesta y si organiza, separados por U+001F (caracteres que no aparecen en un nombre
 * ni en un correo). Vacío = sin invitados. Solo aquí se convierte, como StoredTime.
 */

private const val GUEST_SEPARATOR = '\u001E'
private const val FIELD_SEPARATOR = '\u001F'

fun encodeGuests(guests: List<EventGuest>): String =
    guests.joinToString(GUEST_SEPARATOR.toString()) { guest ->
        listOf(
            guest.email,
            guest.name.orEmpty(),
            guest.response.name,
            if (guest.isOrganizer) "1" else "0"
        ).joinToString(FIELD_SEPARATOR.toString()) { it.filterNot { c -> c == GUEST_SEPARATOR || c == FIELD_SEPARATOR } }
    }

/** Un invitado sin correo se descarta; una respuesta desconocida se lee como pendiente. */
fun decodeGuests(text: String): List<EventGuest> =
    if (text.isEmpty()) emptyList()
    else text.split(GUEST_SEPARATOR).mapNotNull { record ->
        val fields = record.split(FIELD_SEPARATOR)
        val email = fields.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        EventGuest(
            email = email,
            name = fields.getOrNull(1)?.takeIf { it.isNotEmpty() },
            response = GuestResponse.entries.firstOrNull { it.name == fields.getOrNull(2) } ?: GuestResponse.PENDING,
            isOrganizer = fields.getOrNull(3) == "1"
        )
    }
