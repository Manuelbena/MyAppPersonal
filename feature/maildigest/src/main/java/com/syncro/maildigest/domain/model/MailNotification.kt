package com.syncro.maildigest.domain.model

import java.security.MessageDigest
import java.time.Instant

/**
 * Lo que interesa de un aviso de Android, sin Android: el servicio lo copia de la
 * StatusBarNotification y así el parseo se prueba con JUnit puro.
 */
data class NotificationSnapshot(
    /** StatusBarNotification.key: único mientras el aviso está en la barra. */
    val key: String,
    val packageName: String,
    val postedAt: Instant,
    /** EXTRA_TITLE: en un correo suelto, el remitente; en el resumen de grupo, "3 mensajes nuevos" o la cuenta. */
    val title: String?,
    /** EXTRA_TEXT: el asunto (Gmail) o asunto + fragmento. */
    val text: String?,
    /** EXTRA_BIG_TEXT: al desplegarlo, asunto y fragmento. */
    val bigText: String?,
    /** EXTRA_TEXT_LINES (InboxStyle): un correo por línea. */
    val lines: List<NotificationLine> = emptyList(),
    /** El aviso que agrupa a los demás (FLAG_GROUP_SUMMARY). */
    val isGroupSummary: Boolean = false,
    /** Avisos en curso, como "Sincronizando" o "Enviando…" (FLAG_ONGOING_EVENT): no son correos. */
    val isOngoing: Boolean = false
)

/**
 * Una línea de un aviso InboxStyle. Gmail pone el remitente en negrita al principio: el servicio lo
 * saca del texto con formato en [lead] y el resto queda en [text]. Si no hay negrita, [lead] es null.
 */
data class NotificationLine(val lead: String?, val text: String)

/**
 * Convierte un aviso en los correos que cuenta. Vacío si no es de una app de correo activada, si es
 * un aviso en curso o si es el resumen de un grupo cuyos correos ya están como avisos sueltos
 * ([hasActiveChildren]): leerlo otra vez los duplicaría.
 */
fun parseMailNotification(
    snapshot: NotificationSnapshot,
    enabledApps: Set<MailApp>,
    hasActiveChildren: Boolean
): List<MailItem> {
    val app = MailApp.fromPackage(snapshot.packageName)?.takeIf { it in enabledApps } ?: return emptyList()
    if (snapshot.isOngoing) return emptyList()
    if (snapshot.isGroupSummary && hasActiveChildren) return emptyList()

    // InboxStyle: varios correos en un aviso, uno por línea
    if (snapshot.lines.isNotEmpty()) {
        return snapshot.lines.mapNotNull { line -> parseLine(line) }
            .map { (sender, subject) -> mailItem(snapshot, app, sender, subject, snippet = null) }
            .distinctBy { it.id }
    }

    // Un resumen de grupo sin líneas ("3 mensajes nuevos") no dice qué correos son
    if (snapshot.isGroupSummary) return emptyList()
    val sender = snapshot.title.clean() ?: return emptyList()
    val text = snapshot.text.clean()
    val big = snapshot.bigText.clean()
    val subject = text ?: big?.lineSequence()?.first()?.clean() ?: return emptyList()
    // El texto desplegado suele repetir el asunto delante del fragmento
    val snippet = big
        ?.removePrefix(subject)
        .clean()
        ?.takeIf { it != subject }
    return listOf(mailItem(snapshot, app, sender, subject, snippet))
}

/** Remitente y asunto de una línea InboxStyle: la negrita, o lo que va antes de dos espacios o ": ". */
private fun parseLine(line: NotificationLine): Pair<String, String>? {
    val lead = line.lead.clean()
    if (lead != null) {
        val rest = line.text.removePrefix(line.lead.orEmpty()).clean() ?: return null
        return lead to rest
    }
    // Sin normalizar los espacios: "  " es justo uno de los separadores
    val text = line.text.trim().takeIf { it.isNotEmpty() } ?: return null
    LINE_SEPARATORS.forEach { separator ->
        val at = text.indexOf(separator)
        if (at > 0) {
            val sender = text.substring(0, at).clean()
            val subject = text.substring(at + separator.length).clean()
            if (sender != null && subject != null) return sender to subject
        }
    }
    // Sin forma de separarlo: el correo existe aunque no se sepa de quién
    return UNKNOWN_SENDER to text.clean()!!
}

private fun mailItem(snapshot: NotificationSnapshot, app: MailApp, sender: String, subject: String, snippet: String?) =
    MailItem(
        id = mailItemId(snapshot.key, sender, subject, snippet),
        sender = sender,
        subject = subject,
        snippet = snippet,
        receivedAt = snapshot.postedAt,
        app = app
    )

/**
 * Id estable: clave del aviso + contenido. Gmail actualiza el mismo aviso (misma clave) al llegar
 * correos nuevos; con el contenido en el id, cada correo se guarda una sola vez.
 */
fun mailItemId(notificationKey: String, sender: String, subject: String, snippet: String?): String {
    val bytes = MessageDigest.getInstance("SHA-256")
        .digest(listOf(notificationKey, sender, subject, snippet.orEmpty()).joinToString("\u0000").toByteArray())
    return bytes.take(16).joinToString("") { "%02x".format(it) }
}

private fun String?.clean(): String? = this?.replace(WHITESPACE, " ")?.trim()?.takeIf { it.isNotEmpty() }

private val WHITESPACE = Regex("""\s+""")
private val LINE_SEPARATORS = listOf("  ", ": ", " – ", " - ")
const val UNKNOWN_SENDER = "Remitente desconocido"
