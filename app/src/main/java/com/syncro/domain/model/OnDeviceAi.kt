package com.syncro.domain.model

import java.time.LocalDateTime

/*
 * IA en el propio móvil (Gemini Nano a través de Android AICore, solo en algunos móviles). Sirve para
 * entender lo que se escribe o dicta en el chat; nada sale del móvil. El modelo solo clasifica y
 * copia palabras (qué es, el título, las palabras de fecha y hora, el importe): las fechas, horas,
 * categorías e importes los calcula el mismo código que las reglas, así que no puede inventarse un
 * día. Si no está, falla o contesta algo raro, el chat usa las reglas de siempre.
 */

/** Si este móvil puede usar el modelo. */
enum class OnDeviceAiStatus {
    /** El móvil no lo tiene (o Android aún no lo ha preparado). */
    UNAVAILABLE,
    /** Se puede, pero hay que descargarlo. */
    DOWNLOADABLE,
    /** Descargándose. */
    DOWNLOADING,
    /** Listo para usar. */
    AVAILABLE
}

/** Cómo va la descarga del modelo. */
sealed interface OnDeviceAiDownload {
    data class Progress(val downloadedBytes: Long) : OnDeviceAiDownload
    data object Done : OnDeviceAiDownload
    data class Failed(val message: String) : OnDeviceAiDownload
}

/** Lo que se entendió y si lo entendió el modelo del móvil (para decirlo en el chat). */
data class Interpretation(val command: AssistantCommand, val byOnDeviceAi: Boolean = false)

/** Tipos que el modelo puede contestar: los mismos que entienden las reglas. */
private val AI_KINDS = listOf("tarea", "evento", "gasto", "ingreso", "mover", "agenda", "buscar_nota", "desconocido")

/**
 * Las instrucciones para el modelo: contestar con unas pocas líneas "CLAVE: valor" (más fiable en un
 * modelo pequeño que un JSON), copiando las palabras de fecha y hora tal como se dijeron.
 */
fun onDeviceAiPrompt(text: String, now: LocalDateTime): String = """
Eres el asistente de una app de agenda y gastos en español. Clasifica la frase del usuario y extrae sus datos.
Hoy es ${now.toLocalDate()} y son las ${"%02d:%02d".format(now.hour, now.minute)}.

Contesta SOLO con estas 5 líneas, sin nada más:
TIPO: uno de ${AI_KINDS.joinToString(", ")}
TITULO: lo que hay que hacer, el concepto del gasto o lo que se busca, corto y sin fecha ni hora ni importe
CUANDO: las palabras de fecha tal como las dijo (por ejemplo "mañana", "el jueves", "el 12 de marzo"), o vacío
HORA: las palabras de hora tal como las dijo (por ejemplo "a las 5", "de 9 a 11", "por la tarde"), o vacío
IMPORTE: el número de euros (por ejemplo 12,50), o vacío

Tipos:
- tarea: algo que hacer sin hora ("comprar pan", "llamar a mamá mañana")
- evento: algo con hora o cita ("dentista el jueves a las 5")
- gasto: dinero gastado ("me he gastado 20 en gasolina")
- ingreso: dinero recibido ("me han pagado 300")
- mover: cambiar de día algo que ya existe ("pasa lo del banco al viernes"); TITULO es lo que se mueve
- agenda: pregunta qué tiene un día ("qué tengo mañana")
- buscar_nota: busca algo en sus notas; TITULO es lo que busca
- desconocido: cualquier otra cosa

Ejemplo:
Frase: tengo que ir al médico pasado mañana a las diez y media
TIPO: evento
TITULO: Ir al médico
CUANDO: pasado mañana
HORA: a las diez y media
IMPORTE:

Frase: $text
""".trimIndent()

/**
 * Convierte la respuesta del modelo en un comando con las reglas de siempre para fechas, horas,
 * categorías e importes. Null si no se entiende o falta algo (entonces se usan las reglas).
 */
fun parseOnDeviceAiAnswer(answer: String, now: LocalDateTime): AssistantCommand? {
    val fields = answer.lineSequence()
        .mapNotNull { line ->
            val clean = line.replace("*", "").trim().trimStart('-', ' ')
            val colon = clean.indexOf(':').takeIf { it > 0 } ?: return@mapNotNull null
            normalizeForMatch(clean.substring(0, colon)).trim() to clean.substring(colon + 1).trim().trim('"', '\'', ' ')
        }
        .toMap()
    val kind = normalizeForMatch(fields["tipo"].orEmpty()).trim().replace(' ', '_')
    val title = fields["titulo"].orEmpty().trim('.', ' ').takeIf { it.isNotBlank() && !it.equals("vacío", ignoreCase = true) }
    val whenWords = listOf(fields["cuando"], fields["hora"])
        .mapNotNull { it?.takeIf { w -> w.isNotBlank() && !w.equals("vacío", ignoreCase = true) } }
        .joinToString(" ")
    val today = now.toLocalDate()
    val money = kind == "gasto" || kind == "ingreso"
    val (date, time) = whenFromWords(whenWords, today, past = money)

    return when (kind) {
        "tarea", "evento" -> {
            val name = title?.toSentenceCase() ?: return null
            val day = date ?: today
            if (time == null) return AssistantCommand.CreateTask(name, day)
            val start = day.atTime(time.first)
            val end = time.second?.let { day.atTime(it).let { e -> if (e.isAfter(start)) e else e.plusDays(1) } }
                ?: start.plusMinutes(DEFAULT_EVENT_MINUTES)
            AssistantCommand.CreateEvent(
                title = name,
                date = day,
                start = time.first,
                endDate = end.toLocalDate(),
                end = end.toLocalTime(),
                category = suggestEventCategory(name) ?: DEFAULT_EVENT_CATEGORY
            )
        }
        "gasto", "ingreso" -> {
            val amount = fields["importe"].orEmpty()
                .replace("€", "").replace(Regex("(?i)euros?"), "").trim()
                .let { Regex("""\d[\d.,]*""").find(it)?.value?.trimEnd('.', ',') }
                ?.let(::parseAmountCents)
                ?.takeIf { it > 0 } ?: return null
            val type = if (kind == "gasto") MovementType.EXPENSE else MovementType.INCOME
            val note = title?.toSentenceCase()
            AssistantCommand.AddMovement(type, amount, suggestMovementCategory(note.orEmpty(), type), date ?: today, note)
        }
        "mover" -> AssistantCommand.Move(title ?: return null, date ?: return null)
        "agenda" -> AssistantCommand.AskAgenda(date ?: today)
        "buscar_nota" -> AssistantCommand.SearchNotes(title ?: return null)
        else -> null
    }
}

