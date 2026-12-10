package com.syncro.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/*
 * Lo que el usuario escribe o dicta en el chat del asistente, entendido con reglas (sin IA, sin red,
 * en cualquier móvil): "mañana dentista a las 5", "gasté 12,50 en el súper", "pasa lo del banco al
 * jueves", "¿qué tengo mañana?", "¿cuánto gasté en ocio en octubre?", "¿cuándo fui al dentista?",
 * "¿qué apunté sobre el piso?". Lo que no entiende es [AssistantCommand.Unknown]: el chat lo dice y
 * enseña ejemplos. Detrás de [com.syncro.domain.repository.CommandInterpreter], para poder cambiar
 * estas reglas por un modelo en el móvil (Gemini Nano) sin tocar nada más.
 *
 * Las acciones (crear, apuntar, mover) nunca se hacen solas: el chat las propone y el usuario las
 * confirma. Las preguntas se contestan al momento (solo leen).
 */

sealed interface AssistantCommand {
    /** Crea, apunta o mueve algo: se propone con "Hacerlo / Cambiar / Cancelar". */
    sealed interface Action : AssistantCommand
    /** Solo pregunta: se contesta al momento. */
    sealed interface Question : AssistantCommand

    data class CreateTask(val title: String, val date: LocalDate) : Action
    data class CreateEvent(
        val title: String,
        val date: LocalDate,
        val start: LocalTime,
        val endDate: LocalDate,
        val end: LocalTime,
        val category: String
    ) : Action
    data class AddMovement(
        val type: MovementType,
        val amountCents: Long,
        val category: MovementCategory,
        val date: LocalDate,
        val note: String?
    ) : Action
    /** Pasar a [date] las tareas y eventos sin hacer cuyo título encaja con [query] ("banco"). */
    data class Move(val query: String, val date: LocalDate) : Action

    data class AskAgenda(val date: LocalDate) : Question
    /** Cuánto se gastó (o ingresó) de [from] a [to], en [category] o en total. */
    data class AskMoney(
        val type: MovementType,
        val category: MovementCategory?,
        val from: LocalDate,
        val to: LocalDate,
        val periodLabel: String
    ) : Question
    /** Cuándo fue la última vez ([past]) o cuándo es la próxima. */
    data class AskWhen(val query: String, val past: Boolean) : Question
    data class SearchNotes(val query: String) : Question

    data class Unknown(val text: String) : AssistantCommand
}

/** Frases de ejemplo, para cuando no se entiende algo (y para el hueco del chat). */
val COMMAND_EXAMPLES = listOf(
    "Mañana dentista a las 5",
    "Comprar pilas el viernes",
    "Gasté 12,50 en el súper",
    "Pasa lo del banco al jueves",
    "¿Qué tengo mañana?",
    "¿Cuánto gasté en ocio en octubre?",
    "¿Cuándo fui al dentista?",
    "¿Qué apunté sobre el piso?"
)

/** Color de cada categoría de evento (el mismo del formulario y de la sincronización con Google). */
val EVENT_CATEGORY_COLORS: Map<String, ArgbColor> = mapOf(
    "Personal" to ArgbColor(0xFF10B981),
    "Trabajo" to ArgbColor(0xFF6366F1),
    "Salud" to ArgbColor(0xFFFF5252),
    "Ocio" to ArgbColor(0xFFF59E0B),
    "Deporte" to ArgbColor(0xFFEC4899),
    "Compras" to ArgbColor(0xFF8B5CF6),
    "Recados" to ArgbColor(0xFF0EA5E9),
    "Otro" to ArgbColor(0xFF64748B)
)

/** La de un evento cuyo título no sugiere ninguna (como en el formulario). */
const val DEFAULT_EVENT_CATEGORY = "Personal"

/** Lo que dura un evento dicho solo con la hora de empezar. */
const val DEFAULT_EVENT_MINUTES = 60L

// region Intérprete

private val IC = setOf(RegexOption.IGNORE_CASE)
/**
 * Límite de palabra que entiende las tildes y la ñ ("gasté", "mañana") igual en el móvil y en los
 * tests. El \b de Java no cuenta "é" como letra, y "(?U)" lo arreglaría en el JVM pero el motor de
 * Android (ICU) no lo acepta y la app se cierra: por eso se cambia cada \b por esto.
 */
private const val WORD_BOUNDARY = """(?:(?<![\p{L}\p{N}_])(?=[\p{L}\p{N}_])|(?<=[\p{L}\p{N}_])(?![\p{L}\p{N}_]))"""
internal fun rx(pattern: String) = Regex(pattern.replace("""\b""", WORD_BOUNDARY), IC)

/** Entiende [text] tal como lo escribió el usuario; [now] es cuándo lo dijo (para "mañana", "el jueves"…). */
fun parseCommand(text: String, now: LocalDateTime): AssistantCommand {
    val original = text.trim().trim('.', '!', '¡').trim()
    if (original.isBlank()) return AssistantCommand.Unknown(text)
    val today = now.toLocalDate()
    val plain = normalizeForMatch(original).replace(Regex("[¿?¡!]"), "").trim()

    parseQuestion(plain, today)?.let { return it }
    parseMove(original, today)?.let { return it }
    parseMoney(original, today)?.let { return it }
    // Una pregunta que no se entiende no se convierte en tarea
    if (original.endsWith("?") || original.startsWith("¿") || QUESTION_START.containsMatchIn(plain)) {
        return AssistantCommand.Unknown(original)
    }
    return parseCreate(original, today) ?: AssistantCommand.Unknown(original)
}

private val QUESTION_START = rx("""^(que|cuando|cuanto|cuanta|donde|como|quien|por que|cual)\b""")

// region Preguntas

private fun parseQuestion(plain: String, today: LocalDate): AssistantCommand.Question? {
    rx("""^(?:que|q)\s+(?:tengo|hay|me toca|tengo que hacer)\b(.*)$""").find(plain)?.let { match ->
        return AssistantCommand.AskAgenda(Scanner(match.groupValues[1]).takeDate(today, past = false) ?: today)
    }
    rx("""^(?:mi agenda|agenda|tengo algo)\b(.*)$""").find(plain)?.let { match ->
        return AssistantCommand.AskAgenda(Scanner(match.groupValues[1]).takeDate(today, past = false) ?: today)
    }

    if (rx("""\bcuant[oa]s?\b""").containsMatchIn(plain)) {
        val type = when {
            rx("""\b(cobr|ingres|gane|ganado|me han pagado|me pagaron)""").containsMatchIn(plain) -> MovementType.INCOME
            rx("""\b(gast|pague|pagado|llevo gastado|me he dejado|cuesta|costado)""").containsMatchIn(plain) -> MovementType.EXPENSE
            else -> null
        }
        if (type != null) {
            val (from, to, label) = moneyPeriod(plain, today)
            val category = suggestMovementCategory(plain, type).takeIf { it != MovementCategory.other(type) }
            return AssistantCommand.AskMoney(type, category, from, to, label)
        }
    }

    rx("""^cuando\s+(fui|fue|tuve|estuve|hice|era|pase|llame|vi)\b(.*)$""").find(plain)?.let { match ->
        val query = cleanQuery(match.groupValues[2])
        if (query.isNotBlank()) return AssistantCommand.AskWhen(query, past = true)
    }
    rx("""^cuando\s+(tengo|es|toca|voy|sera|hay|me toca|tengo que)\b(.*)$""").find(plain)?.let { match ->
        val query = cleanQuery(match.groupValues[2])
        if (query.isNotBlank()) return AssistantCommand.AskWhen(query, past = false)
    }

    val notes = rx("""\bque\s+(?:apunte|anote|tengo apuntado|tengo anotado|escribi)\s+(?:sobre|de|del|acerca de|en)\s+(.+)$""").find(plain)
        ?: rx("""^(?:busca|buscar|buscame)\s+(.+?)\s+en\s+(?:mis\s+|las\s+)?notas$""").find(plain)
        ?: rx("""^(?:mis\s+)?notas\s+(?:sobre|de|del)\s+(.+)$""").find(plain)
    notes?.let { match ->
        val query = cleanQuery(match.groupValues[1])
        if (query.isNotBlank()) return AssistantCommand.SearchNotes(query)
    }
    return null
}

private val MONTHS = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
)
private val MONTH_NAMES = MONTHS + "setiembre"
private fun monthNumber(name: String): Int = if (name.lowercase() == "setiembre") 9 else MONTHS.indexOf(normalizeForMatch(name)) + 1

/** El periodo de una pregunta de dinero: un mes por su nombre, este mes, el pasado, la semana… (por defecto, este mes). */
private fun moneyPeriod(plain: String, today: LocalDate): Triple<LocalDate, LocalDate, String> {
    rx("""\b(${MONTH_NAMES.joinToString("|")})(?:\s+de\s+(\d{4}))?\b""").find(plain)?.let { match ->
        val month = monthNumber(match.groupValues[1])
        // Sin año, el último que ya empezó: en enero, "diciembre" es el del año pasado
        val year = match.groupValues[2].toIntOrNull() ?: if (month > today.monthValue) today.year - 1 else today.year
        val ym = YearMonth.of(year, month)
        return Triple(ym.atDay(1), ym.atEndOfMonth(), "en ${MONTHS[month - 1]}" + if (year != today.year) " de $year" else "")
    }
    return when {
        rx("""\bmes pasado\b""").containsMatchIn(plain) -> YearMonth.from(today).minusMonths(1).let { Triple(it.atDay(1), it.atEndOfMonth(), "el mes pasado") }
        rx("""\bsemana pasada\b""").containsMatchIn(plain) -> {
            val monday = weekStartOf(today).minusWeeks(1)
            Triple(monday, monday.plusDays(6), "la semana pasada")
        }
        rx("""\b(esta semana|en la semana)\b""").containsMatchIn(plain) -> Triple(weekStartOf(today), today, "esta semana")
        rx("""\b(este ano|en el ano|este año)\b""").containsMatchIn(plain) -> Triple(today.withDayOfYear(1), today, "este año")
        rx("""\bayer\b""").containsMatchIn(plain) -> today.minusDays(1).let { Triple(it, it, "ayer") }
        rx("""\bhoy\b""").containsMatchIn(plain) -> Triple(today, today, "hoy")
        else -> YearMonth.from(today).let { Triple(it.atDay(1), today, "este mes") }
    }
}

/** La parte que se busca ("al dentista" → "dentista"): sin artículos ni preposiciones sueltas. */
private fun cleanQuery(text: String): String =
    text.split(Regex("\\s+"))
        .filter { it.isNotBlank() && it.lowercase() !in STOP_WORDS }
        .joinToString(" ")
        .trim()

private val STOP_WORDS = setOf(
    "a", "al", "el", "la", "los", "las", "lo", "de", "del", "un", "una", "con", "en", "mi", "mis", "por", "para",
    "que", "ultima", "ultimo", "vez", "proxima", "proximo", "sobre", "tengo", "hay", "algo"
)

// endregion

// region Mover

private val MOVE = rx("""^(?:pasa|pasame|pásame|mueve|muéveme|mueveme|cambia|aplaza|retrasa|lleva|deja|adelanta)\s+(.+?)\s+(?:al|a|para|hasta)\s+(.+)$""")

private fun parseMove(original: String, today: LocalDate): AssistantCommand.Move? {
    val match = MOVE.find(original) ?: return null
    val date = Scanner(match.groupValues[2]).takeDate(today, past = false) ?: return null
    val query = cleanQuery(
        normalizeForMatch(match.groupValues[1])
            .replace(rx("""\b(?:la tarea|el evento|lo|la|el)\s+de\b"""), " ")
            .replace(rx("""\b(?:la tarea|el evento)\b"""), " ")
    )
    return if (query.isBlank()) null else AssistantCommand.Move(query, date)
}

// endregion

// region Dinero

private const val AMOUNT = """(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d{1,6}(?:[.,]\d{1,2})?)"""
private val EXPENSE_VERB = rx("""\b(?:me\s+he\s+gastado|he\s+gastado|gast[ée]|me\s+gast[ée]|he\s+pagado|pagu[ée]|me\s+ha\s+costado|me\s+cost[óo])\b""")
private val INCOME_VERB = rx("""\b(?:he\s+cobrado|cobr[ée]|me\s+han\s+pagado|me\s+pagaron|me\s+han\s+ingresado|me\s+ingresaron|ingres[ée]|he\s+ingresado|he\s+ganado|gan[ée])\b""")
private val AMOUNT_WITH_UNIT = rx("""$AMOUNT\s*(?:€|euros?|eur\b|pavos\b)""")
private val AMOUNT_ALONE = rx("""(?<![\d:/])$AMOUNT(?![\d:/])""")

private fun parseMoney(original: String, today: LocalDate): AssistantCommand.AddMovement? {
    val type = when {
        EXPENSE_VERB.containsMatchIn(original) -> MovementType.EXPENSE
        INCOME_VERB.containsMatchIn(original) -> MovementType.INCOME
        // Con euros y sin "recuérdame / tengo que…" es un gasto aunque falte el verbo: el dictado a
        // veces lo destroza ("Gasté en el súper 50 €" → "Gasteine Super 50 €")
        !CREATE_VERB.containsMatchIn(original) && AMOUNT_WITH_UNIT.containsMatchIn(original) -> MovementType.EXPENSE
        else -> return null
    }
    val scanner = Scanner(original)
    scanner.take(EXPENSE_VERB)
    scanner.take(INCOME_VERB)
    val amount = scanner.take(AMOUNT_WITH_UNIT) ?: scanner.take(AMOUNT_ALONE) ?: return null
    val cents = parseAmountCents(amount.groupValues[1]) ?: return null
    if (cents !in 1..MAX_AMOUNT_CENTS) return null
    val date = scanner.takeDate(today, past = true) ?: today
    val note = scanner.rest()
        .replace(rx("""^(?:en|de|por|para|del|en el|en la)\s+"""), "")
        .trim()
        .takeIf { it.isNotBlank() }
        ?.toSentenceCase()
    return AssistantCommand.AddMovement(type, cents, suggestMovementCategory(note.orEmpty(), type), date, note)
}

/** "12,50" / "12.50" / "1.200" / "1.200,50" → céntimos. */
internal fun parseAmountCents(text: String): Long? {
    val clean = when {
        Regex("""\d{1,3}(\.\d{3})+(,\d{1,2})?""").matches(text) -> text.replace(".", "").replace(',', '.')
        else -> text.replace(',', '.')
    }
    val parts = clean.split('.')
    val euros = parts[0].toLongOrNull() ?: return null
    val cents = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0
    return euros * 100 + cents
}

// endregion

// region Crear

private val CREATE_VERB = rx("""^(?:recu[ée]rdame|recordarme|recuerda|ap[úu]ntame|apunta|anota|a[ñn]ade|crea|ponme|pon|tengo\s+que|hay\s+que|necesito|no\s+olvidar|no\s+te\s+olvides\s+de|no\s+olvides)\s+(?:que\s+)?""")

private fun parseCreate(original: String, today: LocalDate): AssistantCommand.Action? {
    val scanner = Scanner(original)
    scanner.take(CREATE_VERB)
    val time = scanner.takeTime()
    val date = scanner.takeDate(today, past = false)
    val title = scanner.rest().toSentenceCase()
    if (title.isBlank()) return null
    if (time == null) return AssistantCommand.CreateTask(title, date ?: today)

    val day = date ?: today
    val start = day.atTime(time.first)
    val end = time.second?.let { endTime -> day.atTime(endTime).let { if (it.isAfter(start)) it else it.plusDays(1) } }
        ?: start.plusMinutes(DEFAULT_EVENT_MINUTES)
    return AssistantCommand.CreateEvent(
        title = title,
        date = day,
        start = time.first,
        endDate = end.toLocalDate(),
        end = end.toLocalTime(),
        category = suggestEventCategory(title) ?: DEFAULT_EVENT_CATEGORY
    )
}

// endregion

// region Fechas y horas

/** Va quitando del texto lo que entiende (horas, fechas, importes); lo que queda es el título o el concepto. */
private class Scanner(private var text: String) {
    fun take(regex: Regex): MatchResult? {
        val match = regex.find(text) ?: return null
        text = text.removeRange(match.range).let { it.substring(0, match.range.first) + " " + it.substring(match.range.first) }
        return match
    }

    /** Lo que queda, sin espacios de más ni preposiciones colgando ("Dentista a" → "Dentista"). */
    fun rest(): String {
        var words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        while (words.isNotEmpty() && words.last().lowercase().trim(',', '.') in EDGE_WORDS) words = words.dropLast(1)
        while (words.isNotEmpty() && words.first().lowercase().trim(',', '.') in EDGE_WORDS) words = words.drop(1)
        return words.joinToString(" ").trim(',', '.', ' ')
    }

    /**
     * Una fecha dicha con palabras. [past] para lo que ya pasó (un gasto de "el lunes" es el lunes
     * pasado); si no, la próxima ("el jueves" dicho un jueves es el de la semana que viene).
     */
    fun takeDate(today: LocalDate, past: Boolean): LocalDate? {
        take(rx("""\bpasado\s+ma[ñn]ana\b"""))?.let { return today.plusDays(2) }
        take(rx("""\b(?:para\s+|el\s+d[íi]a\s+de\s+)?ma[ñn]ana\b"""))?.let { return today.plusDays(1) }
        take(rx("""\b(?:para\s+)?hoy\b"""))?.let { return today }
        take(rx("""\banteayer\b"""))?.let { return today.minusDays(2) }
        take(rx("""\bayer\b"""))?.let { return today.minusDays(1) }

        take(rx("""\b(?:la\s+)?(?:semana\s+que\s+viene|pr[óo]xima\s+semana)\b"""))?.let {
            return today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        }
        take(rx("""\b(?:este\s+|el\s+)?(?:fin\s+de\s+semana|finde)\b"""))?.let {
            return if (today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY) today
            else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        }
        take(rx("""\b(?:dentro\s+de|en)\s+(\d+|un|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez)\s+(d[íi]as?|semanas?)\b"""))?.let { match ->
            val n = NUMBER_WORDS[match.groupValues[1].lowercase()] ?: match.groupValues[1].toLong()
            return if (match.groupValues[2].lowercase().startsWith("s")) today.plusWeeks(n) else today.plusDays(n)
        }

        take(rx("""\b(?:el\s+|este\s+|esta\s+|el\s+pr[óo]ximo\s+|el\s+siguiente\s+|el\s+pasado\s+)?(lunes|martes|mi[ée]rcoles|jueves|viernes|s[áa]bado|domingo)(\s+que\s+viene|\s+pr[óo]ximo|\s+pasado)?\b"""))?.let { match ->
            val day = WEEKDAYS.getValue(normalizeForMatch(match.groupValues[1]))
            val saidPast = match.value.lowercase().contains("pasado")
            return if (past || saidPast) today.with(TemporalAdjusters.previous(day))
            else today.with(TemporalAdjusters.next(day))
        }

        take(rx("""\b(?:el\s+)?(?:d[íi]a\s+)?(\d{1,2})\s+de\s+(${MONTH_NAMES.joinToString("|")})(?:\s+de\s+(\d{4}))?\b"""))?.let { match ->
            val month = monthNumber(match.groupValues[1 + 1])
            val explicitYear = match.groupValues[3].toIntOrNull()
            return dayOf(match.groupValues[1].toInt(), month, explicitYear, today, past)
        }
        take(rx("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b"""))?.let { match ->
            val year = match.groupValues[3].toIntOrNull()?.let { if (it < 100) 2000 + it else it }
            return dayOf(match.groupValues[1].toInt(), match.groupValues[2].toInt(), year, today, past)
        }
        take(rx("""\b(?:para\s+)?el\s+(?:d[íi]a\s+)?(\d{1,2})\b(?!\s*(?:€|euros?|:|h\b))"""))?.let { match ->
            val day = match.groupValues[1].toInt()
            if (day !in 1..31) return null
            // El de este mes si aún no ha pasado (o si ya pasó, para algo pasado); si no, el del mes siguiente
            val thisMonth = YearMonth.from(today)
            val candidate = thisMonth.atDay(minOf(day, thisMonth.lengthOfMonth()))
            return when {
                past -> if (candidate.isAfter(today)) thisMonth.minusMonths(1).let { it.atDay(minOf(day, it.lengthOfMonth())) } else candidate
                candidate.isBefore(today) -> thisMonth.plusMonths(1).let { it.atDay(minOf(day, it.lengthOfMonth())) }
                else -> candidate
            }
        }
        return null
    }

    /** La hora de empezar y, si se dijo ("de 5 a 7"), la de terminar. */
    fun takeTime(): Pair<LocalTime, LocalTime?>? {
        take(rx("""\bde\s+$TIME\s+a\s+$TIME"""))?.let { match ->
            val g = match.groupValues
            val endPeriod = g[8].ifBlank { g[4] }
            val start = clockTime(g[1], g[2], g[3], g[4].ifBlank { endPeriod }) ?: return null
            val end = clockTime(g[5], g[6], g[7], endPeriod) ?: return null
            return start to end
        }
        take(rx("""\b(?:a|sobre|hacia|para|desde)\s+(?:las?|eso\s+de\s+las?)\s+$TIME"""))?.let { match ->
            val g = match.groupValues
            return clockTime(g[1], g[2], g[3], g[4])?.let { it to null }
        }
        take(rx("""\b(\d{1,2}):(\d{2})\b"""))?.let { match ->
            return clockTime(match.groupValues[1], match.groupValues[2], "", "", assumeAfternoon = false)?.let { it to null }
        }
        take(rx("""\bal\s+mediod[íi]a\b"""))?.let { return LocalTime.NOON to null }
        // Solo el momento del día: una hora típica
        take(rx("""\b(?:por\s+la|a\s+la|de)\s+(ma[ñn]ana|tarde|noche)\b"""))?.let { match ->
            return when (normalizeForMatch(match.groupValues[1])) {
                "manana" -> LocalTime.of(10, 0)
                "tarde" -> LocalTime.of(17, 0)
                else -> LocalTime.of(21, 0)
            } to null
        }
        return null
    }

    private companion object {
        val EDGE_WORDS = setOf("a", "al", "el", "la", "de", "del", "en", "para", "por", "y", "que", "las", "los", "con")
    }
}

/** Una hora: el número, los minutos y "y media / y cuarto / menos cuarto" y "de la tarde / pm…". */
private const val TIME = """(\d{1,2})(?:[:.h](\d{2}))?(\s+y\s+media|\s+y\s+cuarto|\s+menos\s+cuarto)?(\s*h\b|\s*am\b|\s*pm\b|\s+de\s+la\s+(?:ma[ñn]ana|tarde|noche|madrugada)|\s+del\s+mediod[íi]a)?"""

/**
 * La hora que se quiso decir. Sin "de la tarde" ni "am", de 1 a 7 se entiende por la tarde ("a las
 * 5" = 17:00): casi nadie queda a las 5 de la madrugada.
 */
private fun clockTime(hours: String, minutes: String, fraction: String, period: String, assumeAfternoon: Boolean = true): LocalTime? {
    var h = hours.toIntOrNull() ?: return null
    var m = minutes.toIntOrNull() ?: 0
    val frac = fraction.trim().lowercase()
    when {
        frac.endsWith("media") -> m = 30
        frac.endsWith("y cuarto") -> m = 15
        frac.startsWith("menos") -> { h -= 1; m = 45 }
    }
    val p = normalizeForMatch(period.trim())
    when {
        p == "pm" || p.endsWith("tarde") || p.endsWith("noche") || p.endsWith("mediodia") ->
            if (h in 1..11) h += 12 else if (h == 12 && p.endsWith("noche")) h = 0
        p == "am" || p.endsWith("manana") || p.endsWith("madrugada") -> if (h == 12) h = 0
        p == "h" -> Unit
        assumeAfternoon && h in 1..7 -> h += 12
    }
    if (h == 24) h = 0
    if (h !in 0..23 || m !in 0..59) return null
    return LocalTime.of(h, m)
}

private fun dayOf(day: Int, month: Int, year: Int?, today: LocalDate, past: Boolean): LocalDate? {
    if (month !in 1..12) return null
    fun at(y: Int) = YearMonth.of(y, month).let { if (day in 1..it.lengthOfMonth()) it.atDay(day) else null }
    if (year != null) return at(year)
    val thisYear = at(today.year) ?: return null
    return when {
        past && thisYear.isAfter(today) -> at(today.year - 1)
        !past && thisYear.isBefore(today) -> at(today.year + 1)
        else -> thisYear
    }
}

private val WEEKDAYS = mapOf(
    "lunes" to DayOfWeek.MONDAY, "martes" to DayOfWeek.TUESDAY, "miercoles" to DayOfWeek.WEDNESDAY,
    "jueves" to DayOfWeek.THURSDAY, "viernes" to DayOfWeek.FRIDAY, "sabado" to DayOfWeek.SATURDAY,
    "domingo" to DayOfWeek.SUNDAY
)

private val NUMBER_WORDS = mapOf(
    "un" to 1L, "una" to 1L, "dos" to 2L, "tres" to 3L, "cuatro" to 4L, "cinco" to 5L, "seis" to 6L,
    "siete" to 7L, "ocho" to 8L, "nueve" to 9L, "diez" to 10L
)

// endregion

// endregion

/**
 * Una tarea dicha en voz alta desde "Añadir tarea" ("comprar pilas el viernes", "recuérdame llamar
 * al seguro mañana"): el título sin "recuérdame / tengo que…" ni el día, y el día dicho o, si no
 * se dijo ninguno, [fallback] (el que se está mirando). Las tareas solo tienen día: una hora dicha
 * se queda en el título ("Llamar a mamá a las 5"). Null si no queda título.
 */
fun spokenTask(text: String, today: LocalDate, fallback: LocalDate): Pair<String, LocalDate>? {
    val scanner = Scanner(text.trim().trim('.', '!', '¡'))
    scanner.take(CREATE_VERB)
    val date = scanner.takeDate(today, past = false) ?: fallback
    val title = scanner.rest().toSentenceCase()
    return if (title.isBlank()) null else title to date
}

/** Lo que se crea al hablarle al micro de Inicio: un evento si se dijo hora o lugar, si no una tarea. */
sealed interface SpokenItem {
    val title: String
    val date: LocalDate

    data class Task(override val title: String, override val date: LocalDate) : SpokenItem

    /** Sin hora dicha (solo el lugar) es de todo el día: 00:00–00:00 ese día. */
    data class Event(
        override val title: String,
        override val date: LocalDate,
        val start: LocalTime,
        val endDate: LocalDate,
        val end: LocalTime,
        val location: String?,
        val category: String
    ) : SpokenItem {
        val isAllDay: Boolean get() = start == LocalTime.MIDNIGHT && end == LocalTime.MIDNIGHT
    }
}

/**
 * El lugar dicho al final ("…en el gimnasio", "…en casa de Ana", "…en Mercadona"). Sin
 * IGNORE_CASE: "en" seguido de una mayúscula es un sitio ("en Mercadona"), no "en serio".
 */
private val PLACE = Regex("""(?:^|\s)(?:[Ee]n|[Aa]l)\s+((?:[Cc]asa\s+de|[Ee]l|[Ll]a|[Ll]os|[Ll]as)\s+.+|\p{Lu}.*)$""")

/**
 * Lo que se dijo al micro de Inicio: con hora ("dentista mañana a las 5") o con lugar ("cena el
 * viernes en casa de Ana") es un evento, con la categoría que diga el título y su aviso; con solo
 * un título ("comprar pilas el viernes") es una tarea. Sin día dicho, va a [fallback] (el día que
 * se mira). Null si no queda título.
 */
fun spokenItem(text: String, today: LocalDate, fallback: LocalDate): SpokenItem? {
    val scanner = Scanner(text.trim().trim('.', '!', '¡'))
    scanner.take(CREATE_VERB)
    val time = scanner.takeTime()
    val date = scanner.takeDate(today, past = false) ?: fallback
    val place = scanner.take(PLACE)?.groupValues?.get(1)?.trim()?.trim(',', '.')?.takeIf { it.isNotBlank() }
    val title = scanner.rest().toSentenceCase()
    if (title.isBlank()) return null
    if (time == null && place == null) return SpokenItem.Task(title, date)

    val category = suggestEventCategory(title) ?: place?.let(::suggestEventCategory) ?: DEFAULT_EVENT_CATEGORY
    val location = place?.toSentenceCase()
    if (time == null) {
        return SpokenItem.Event(title, date, LocalTime.MIDNIGHT, date, LocalTime.MIDNIGHT, location, category)
    }
    val start = date.atTime(time.first)
    val end = time.second?.let { endTime -> date.atTime(endTime).let { if (it.isAfter(start)) it else it.plusDays(1) } }
        ?: start.plusMinutes(DEFAULT_EVENT_MINUTES)
    return SpokenItem.Event(title, date, time.first, end.toLocalDate(), end.toLocalTime(), location, category)
}

/**
 * La fecha y la hora de unas palabras sueltas ("el jueves", "a las 5", "de 9 a 11"), con las mismas
 * reglas que el resto del chat. Lo usa el modelo del móvil, que copia las palabras y deja aquí las
 * cuentas (un modelo pequeño se equivoca contando días).
 */
internal fun whenFromWords(words: String, today: LocalDate, past: Boolean): Pair<LocalDate?, Pair<LocalTime, LocalTime?>?> {
    val scanner = Scanner(words)
    val time = scanner.takeTime()
    val date = scanner.takeDate(today, past)
    return date to time
}
