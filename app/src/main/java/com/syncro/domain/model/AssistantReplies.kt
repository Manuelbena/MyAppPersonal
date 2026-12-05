package com.syncro.domain.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Lo que contesta el asistente a lo que se le escribe: la propuesta de una acción (que se confirma
 * con "Hacerlo") y las respuestas a las preguntas, ya en texto. Todo puro: recibe los datos.
 */

private val SPANISH = Locale("es", "ES")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

/** "hoy", "mañana", "ayer", "el jueves 1 de octubre", "el 3 de noviembre de 2025". */
fun spokenDay(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "hoy"
    today.plusDays(1) -> "mañana"
    today.minusDays(1) -> "ayer"
    else -> {
        val pattern = if (date.year == today.year) "EEEE d 'de' MMMM" else "EEEE d 'de' MMMM 'de' yyyy"
        "el " + date.format(DateTimeFormatter.ofPattern(pattern, SPANISH))
    }
}

private fun LocalTime.text() = format(TIME)

/** Lo que hay que pasar de día para "pasa lo del banco al jueves": tareas y eventos sin hacer que encajan. */
data class MoveTargets(val tasks: List<SyncroItem.Task>, val events: List<SyncroItem.Event>) {
    val isEmpty: Boolean get() = tasks.isEmpty() && events.isEmpty()
}

/** Si el título encaja con lo buscado: todas sus palabras (sin tildes ni mayúsculas) aparecen en él. */
fun titleMatches(title: String, query: String): Boolean {
    val haystack = normalizeForMatch(title)
    val words = normalizeForMatch(query).split(Regex("\\s+")).filter { it.length >= 2 }
    return words.isNotEmpty() && words.all { haystack.contains(it) }
}

// region Propuestas

/**
 * La pregunta con la que se propone [command] ("¿Creo el evento «Dentista» mañana de 17:00 a
 * 18:00?"), o null si no hay nada que hacer (mover algo que no existe): entonces [nothingToMove].
 */
fun proposalText(
    command: AssistantCommand.Action,
    today: LocalDate,
    targets: MoveTargets = MoveTargets(emptyList(), emptyList()),
    // La cuenta de ahorro de un gasto, si hay que decirla (la nombró o hay varias)
    accountName: String? = null
): String? =
    when (command) {
        is AssistantCommand.CreateTask ->
            "¿Apunto la tarea «${command.title}» para ${spokenDay(command.date, today)}?"
        is AssistantCommand.CreateEvent -> {
            val day = spokenDay(command.date, today)
            val until = if (command.endDate == command.date) command.end.text() else "${command.end.text()} del día siguiente"
            val reminder = defaultReminderFor(command.category, isAllDay = false)?.let { " Con aviso, como los de ${command.category}." }.orEmpty()
            "¿Creo el evento «${command.title}» $day de ${command.start.text()} a $until (${command.category})?$reminder"
        }
        is AssistantCommand.AddMovement -> {
            val what = if (command.type == MovementType.EXPENSE) "un gasto" else "un ingreso"
            val note = command.note?.let { " · $it" }.orEmpty()
            val account = accountName?.let { " · cuenta «$it»" }.orEmpty()
            "¿Apunto $what de ${euros(command.amountCents)} en ${command.category.label}$note$account, ${spokenDay(command.date, today)}?"
        }
        is AssistantCommand.Move -> if (targets.isEmpty) null else buildString {
            append("¿Paso a ${spokenDay(command.date, today)}?")
            targets.events.forEach { append("\n• ${it.title} (${spokenDay(it.date, today)}${if (it.isAllDay) "" else ", ${it.startTime.text()}"})") }
            targets.tasks.forEach { append("\n• ${it.title} (${spokenDay(it.date, today)})") }
        }
    }

fun nothingToMove(query: String): String = "No encuentro nada pendiente que se llame «$query». Prueba con otra palabra del título."

/** Lo que se dice al hacerlo. */
fun doneText(command: AssistantCommand.Action, today: LocalDate, moved: Int = 0, accountName: String? = null): String = when (command) {
    is AssistantCommand.CreateTask -> "✅ Apuntada «${command.title}» para ${spokenDay(command.date, today)}."
    is AssistantCommand.CreateEvent -> "✅ Creado «${command.title}», ${spokenDay(command.date, today)} a las ${command.start.text()}."
    is AssistantCommand.AddMovement ->
        "✅ Apuntado en Ahorros" + accountName?.let { " («$it»)" }.orEmpty() + ": ${euros(command.amountCents)} en ${command.category.label}."
    is AssistantCommand.Move -> "✅ " + (if (moved == 1) "Pasado" else "Pasadas $moved cosas") + " a ${spokenDay(command.date, today)}."
}

/** Un gasto o una pregunta de dinero con el módulo de Ahorros apagado. */
fun savingsOffText(): String =
    "Tienes Ahorros apagado, así que no apunto gastos ni miro el dinero 🙂. " +
        "Si quieres usarlo, enciéndelo en Ajustes > Qué usas."

/** Si no se entiende: qué se puede decir. */
fun notUnderstoodText(): String =
    "No lo he entendido 🤔. Puedo apuntar tareas, eventos y gastos, mover cosas de día y contestarte. Prueba con:\n" +
        COMMAND_EXAMPLES.take(6).joinToString("\n") { "• $it" }

// endregion

// region Respuestas

/** "Mañana tienes 2 eventos y 1 tarea:" con la lista en orden del día. */
fun agendaAnswer(date: LocalDate, today: LocalDate, events: List<SyncroItem.Event>, tasks: List<SyncroItem.Task>): String {
    val dayEvents = events.filter { it.occursOn(date) }
    val dayTasks = tasks.filter { it.date == date }
    val day = spokenDay(date, today).replaceFirstChar { it.titlecase(SPANISH) }
    if (dayEvents.isEmpty() && dayTasks.isEmpty()) return "$day no tienes nada apuntado 🙌"
    val counts = listOfNotNull(
        dayEvents.size.takeIf { it > 0 }?.let { if (it == 1) "1 evento" else "$it eventos" },
        dayTasks.size.takeIf { it > 0 }?.let { if (it == 1) "1 tarea" else "$it tareas" }
    ).joinToString(" y ")
    return buildString {
        append("$day tienes $counts:")
        (dayEvents + dayTasks).sortedForDay(date).forEach { item ->
            when (item) {
                is SyncroItem.Event -> {
                    val time = when {
                        item.isAllDay -> "Todo el día"
                        item.date.isBefore(date) -> "Hasta las ${item.endTime.text()}"
                        else -> item.startTime.text()
                    }
                    append("\n• $time · ${item.title}${if (item.isCompleted) " ✅" else ""}")
                }
                is SyncroItem.Task -> append("\n• ${if (item.isCompleted) "✅" else "☐"} ${item.title}")
                is SyncroItem.Note -> Unit
            }
        }
    }
}

/** Un ingreso o gasto en una fecha (los mensuales, una vez por mes). */
data class MoneyLine(val movement: Movement, val date: LocalDate)

/**
 * Los movimientos de [type] de [from] a [to] (sin pasar de [today]: lo previsto aún no se ha
 * gastado), de [category] o de todas; "cuánto gasté" no cuenta lo apartado para ahorrar.
 */
fun moneyLines(movements: List<Movement>, type: MovementType, category: MovementCategory?, from: LocalDate, to: LocalDate, today: LocalDate): List<MoneyLine> {
    val end = minOf(to, today)
    if (end.isBefore(from)) return emptyList()
    val months = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }.takeWhile { !it.isAfter(YearMonth.from(end)) }.toList()
    return movements
        .filter { it.type == type && (if (category != null) it.category == category else !it.category.isSaving) }
        .flatMap { movement -> months.mapNotNull { movement.dateIn(it) }.filter { it in from..end }.map { MoneyLine(movement, it) } }
        .sortedByDescending { it.date }
}

fun moneyAnswer(question: AssistantCommand.AskMoney, lines: List<MoneyLine>): String {
    val verb = if (question.type == MovementType.EXPENSE) "gastado" else "ingresado"
    val what = question.category?.let { " en ${it.label.lowercase(SPANISH)}" }.orEmpty()
    if (lines.isEmpty()) return "No tienes nada $verb$what ${question.periodLabel}."
    val total = lines.sumOf { it.movement.amountCents }
    val count = if (question.type == MovementType.EXPENSE) {
        if (lines.size == 1) "1 gasto" else "${lines.size} gastos"
    } else {
        if (lines.size == 1) "1 ingreso" else "${lines.size} ingresos"
    }
    return buildString {
        append("Has $verb ${euros(total)}$what ${question.periodLabel} ($count).")
        lines.sortedByDescending { it.movement.amountCents }.take(MAX_LISTED).forEach { line ->
            val label = line.movement.note ?: line.movement.category.label
            append("\n• ${euros(line.movement.amountCents)} · $label (${line.date.format(DateTimeFormatter.ofPattern("d MMM", SPANISH)).replace(".", "")})")
        }
    }
}

/** "¿Cuándo fui al dentista?": la última vez (o la próxima) en eventos y tareas. */
fun whenAnswer(question: AssistantCommand.AskWhen, today: LocalDate, events: List<SyncroItem.Event>, tasks: List<SyncroItem.Task>): String {
    data class Hit(val title: String, val at: LocalDateTime, val time: LocalTime?)
    val hits = events.filter { titleMatches(it.title, question.query) }.map { Hit(it.title, it.date.atTime(it.startTime), it.startTime.takeUnless { _ -> it.isAllDay }) } +
        tasks.filter { titleMatches(it.title, question.query) }.map { Hit(it.title, it.date.atTime(it.time), it.time.takeUnless { _ -> it.isAllDay }) }
    val hit = if (question.past) hits.filter { !it.at.toLocalDate().isAfter(today) }.maxByOrNull { it.at }
    else hits.filter { !it.at.toLocalDate().isBefore(today) }.minByOrNull { it.at }
    if (hit == null) {
        return if (question.past) "No encuentro «${question.query}» en lo que tienes del último año."
        else "No tienes «${question.query}» apuntado para los próximos meses."
    }
    val day = spokenDay(hit.at.toLocalDate(), today)
    val time = hit.time?.let { " a las ${it.text()}" }.orEmpty()
    return if (question.past) "La última vez fue $day$time: «${hit.title}»." else "Lo tienes $day$time: «${hit.title}»."
}

/** "¿Qué apunté sobre el piso?": las notas que lo nombran, con un trozo de cada una. */
fun notesAnswer(query: String, notes: List<SyncroItem.Note>): String {
    val found = notes.filter { titleMatches(it.title + " " + it.content, query) }.sortedByDescending { it.createdAt }
    if (found.isEmpty()) return "No tienes notas sobre «$query»."
    return buildString {
        append(if (found.size == 1) "Tienes 1 nota sobre «$query»:" else "Tienes ${found.size} notas sobre «$query»:")
        found.take(MAX_LISTED).forEach { note ->
            val snippet = snippetAround(note.content, query)
            append("\n• ${note.title.ifBlank { "Sin título" }}${if (snippet.isNotBlank()) ": «$snippet»" else ""}")
        }
    }
}

/** Un trozo corto del texto alrededor de la primera palabra buscada. */
internal fun snippetAround(text: String, query: String, length: Int = 80): String {
    val flat = text.replace(Regex("\\s+"), " ").trim()
    if (flat.length <= length) return flat
    val word = normalizeForMatch(query).split(" ").firstOrNull { it.length >= 2 }.orEmpty()
    val at = normalizeForMatch(flat).indexOf(word).coerceAtLeast(0)
    val start = (at - length / 3).coerceAtLeast(0)
    val end = (start + length).coerceAtMost(flat.length)
    return (if (start > 0) "…" else "") + flat.substring(start, end).trim() + (if (end < flat.length) "…" else "")
}

private const val MAX_LISTED = 5

// endregion

// region Deshacer

/** Cómo se deshace lo que hizo el chat (se guarda con el mensaje, como texto). */
sealed interface CommandUndo {
    data class DeleteTask(val id: String) : CommandUndo
    data class DeleteEvent(val id: String) : CommandUndo
    data class DeleteMovement(val id: String) : CommandUndo
    /** Cada tarea a su día y cada evento a su día y hora de antes. */
    data class MoveBack(val tasks: Map<String, LocalDate>, val events: Map<String, LocalDateTime>) : CommandUndo
}

fun CommandUndo.encode(): String = when (this) {
    is CommandUndo.DeleteTask -> "task:$id"
    is CommandUndo.DeleteEvent -> "event:$id"
    is CommandUndo.DeleteMovement -> "movement:$id"
    is CommandUndo.MoveBack -> "move:" + (tasks.map { "t=${it.key}@${it.value}" } + events.map { "e=${it.key}@${it.value}" }).joinToString(";")
}

/** Lo contrario de [encode]; null si no se entiende (no se ofrece deshacer). */
fun decodeCommandUndo(text: String): CommandUndo? = runCatching {
    val (kind, value) = text.split(":", limit = 2)
    when (kind) {
        "task" -> CommandUndo.DeleteTask(value)
        "event" -> CommandUndo.DeleteEvent(value)
        "movement" -> CommandUndo.DeleteMovement(value)
        "move" -> {
            val parts = value.split(";").filter { it.isNotBlank() }.map { part ->
                val (who, at) = part.split("@", limit = 2)
                who to at
            }
            CommandUndo.MoveBack(
                tasks = parts.filter { it.first.startsWith("t=") }.associate { it.first.removePrefix("t=") to LocalDate.parse(it.second) },
                events = parts.filter { it.first.startsWith("e=") }.associate { it.first.removePrefix("e=") to LocalDateTime.parse(it.second) }
            )
        }
        else -> null
    }
}.getOrNull()

// endregion

// region Cuenta de un gasto dicho con palabras

/**
 * La cuenta de ahorro que nombra la nota de un gasto ("Súper en la conjunta", "cuenta viajes",
 * "de la principal") y la nota sin ese trozo; null si no nombra ninguna. Sin tildes ni mayúsculas,
 * por palabras enteras; con nombres que se pisan gana el más largo ("Viajes Italia" antes que "Viajes").
 */
fun accountMentionedIn(note: String?, accounts: List<SavingsAccount>): Pair<SavingsAccount, String?>? {
    if (note.isNullOrBlank()) return null
    val plain = normalizeForMatch(note)
    accounts.sortedByDescending { it.name.length }.forEach { account ->
        val name = Regex.escape(normalizeForMatch(account.name.trim()))
        if (name.isBlank()) return@forEach
        val match = rx("""(?:\b(?:en|de|desde|a|para|con)\s+)?(?:(?:la|el|mi)\s+)?(?:cuenta\s+)?(?:de\s+)?\b$name\b""").find(plain)
            ?: return@forEach
        // normalizeForMatch deja la misma longitud (cada letra con tilde es una sola): las posiciones valen en la nota
        val rest = (note.substring(0, match.range.first) + " " + note.substring(match.range.last + 1))
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.')
        return account to rest.ifBlank { null }?.toSentenceCase()
    }
    return null
}

// endregion
