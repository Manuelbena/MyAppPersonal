package com.syncro.domain.model

/** Qué ha contestado un invitado a la invitación de Google Calendar. */
enum class GuestResponse { PENDING, ACCEPTED, DECLINED, MAYBE }

/**
 * Alguien con quien se comparte un evento (p. ej. la pareja). Viaja a Google como invitado
 * (`attendees`): Google le manda la invitación y el evento aparece en su calendario; si también usa
 * Syncro, le llega con la sincronización normal. Uno mismo nunca está en la lista.
 *
 * @param isOrganizer quien creó el evento, si no es uno mismo (un evento al que nos invitaron)
 */
data class EventGuest(
    val email: String,
    val name: String? = null,
    val response: GuestResponse = GuestResponse.PENDING,
    val isOrganizer: Boolean = false
) {
    /** El nombre si Google lo sabe; si no, la parte del correo antes de la @ ("laura.g"). */
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
}

/** Si el evento se comparte con alguien. */
val SyncroItem.Event.isShared: Boolean get() = guests.isNotEmpty()

/** Quien nos invitó, si el evento no es nuestro; null si lo creamos nosotros. */
val SyncroItem.Event.organizer: EventGuest? get() = guests.firstOrNull { it.isOrganizer }

/**
 * Solo quien creó el evento cambia los invitados: al mandar la lista entera a Google, uno invitado
 * se quitaría a sí mismo (no está en [SyncroItem.Event.guests]).
 */
val SyncroItem.Event.canEditGuests: Boolean get() = organizer == null

private val GUEST_EMAIL_REGEX = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")

/** El correo como se guarda y se compara: sin espacios y en minúsculas. */
fun normalizeGuestEmail(email: String): String = email.trim().lowercase()

fun isValidGuestEmail(email: String): Boolean = GUEST_EMAIL_REGEX.matches(normalizeGuestEmail(email))

/**
 * La lista nueva de invitados a partir de los correos del formulario: los que ya estaban conservan
 * su respuesta y su nombre; los nuevos quedan pendientes de contestar. Sin repetidos.
 */
fun mergeGuests(existing: List<EventGuest>, emails: List<String>): List<EventGuest> {
    val byEmail = existing.associateBy { normalizeGuestEmail(it.email) }
    return emails.map(::normalizeGuestEmail).filter { it.isNotEmpty() }.distinct()
        .map { byEmail[it] ?: EventGuest(email = it) }
}

/** Los correos con los que más se comparte, el más usado primero (sugerencias del formulario). */
fun frequentGuestEmails(guestLists: List<List<EventGuest>>, limit: Int = MAX_GUEST_SUGGESTIONS): List<String> =
    guestLists.flatMap { list -> list.filterNot { it.isOrganizer }.map { normalizeGuestEmail(it.email) }.distinct() }
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }
        .take(limit)
        .map { it.key }

const val MAX_GUEST_SUGGESTIONS = 4

class InvalidGuestEmailException(email: String) :
    IllegalArgumentException("«$email» no parece un correo válido")
