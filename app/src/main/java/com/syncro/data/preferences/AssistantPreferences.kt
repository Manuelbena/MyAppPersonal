package com.syncro.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.syncro.domain.model.BackupAnswer
import com.syncro.domain.model.DigestAnswer
import com.syncro.domain.model.HabitAnswer
import com.syncro.domain.model.LeftoverChoice
import com.syncro.domain.model.LeftoverOutcome
import com.syncro.domain.model.MoveTarget
import com.syncro.domain.model.PaydayAnswer
import com.syncro.domain.model.StuckAnswer
import com.syncro.domain.model.StuckChoice
import com.syncro.domain.model.CommandExchange
import com.syncro.domain.model.ExchangeStatus
import com.syncro.domain.model.FollowUpAnswer
import com.syncro.domain.model.LeakAnswer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

// Mismo nombre de archivo que cuando solo guardaba lo de las notificaciones, para no perder datos
private val Context.assistantDataStore: DataStore<Preferences> by preferencesDataStore(name = "notification_prefs")

/**
 * Estado del chat del asistente: qué contestó el usuario a los avisos diarios y el día de nómina, qué decidió en cada
 * repaso de tareas pendientes y qué mensajes ya ha visto o ha borrado.
 */
@Singleton
class AssistantPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val DIGEST_ANSWER = stringPreferencesKey("digest_answer")
    private val READ_MESSAGE_IDS = stringSetPreferencesKey("assistant_read_message_ids")
    private val CLEARED_MESSAGE_IDS = stringSetPreferencesKey("assistant_cleared_message_ids")
    private val DISMISSED_UPDATE_VERSION = intPreferencesKey("dismissed_update_version")
    private val LAST_BACKUP_DATE = stringPreferencesKey("last_backup_date")
    private val BACKUP_ANSWERS = stringSetPreferencesKey("backup_answers")

    val digestAnswer: Flow<DigestAnswer?> = context.assistantDataStore.data
        .map { prefs -> prefs[DIGEST_ANSWER]?.let { name -> DigestAnswer.entries.firstOrNull { it.name == name } } }

    val readMessageIds: Flow<Set<String>> = context.assistantDataStore.data
        .map { it[READ_MESSAGE_IDS] ?: emptySet() }

    val clearedMessageIds: Flow<Set<String>> = context.assistantDataStore.data
        .map { it[CLEARED_MESSAGE_IDS] ?: emptySet() }

    /** Una clave por repaso ("leftovers_2026-09-28"); se ignoran las que no se puedan leer. */
    val leftoverOutcomes: Flow<List<LeftoverOutcome>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(OUTCOME_PREFIX)) return@mapNotNull null
            decodeOutcome(key.name.removePrefix(OUTCOME_PREFIX), value as? String ?: return@mapNotNull null)
        }
    }

    /** Lo contestado cada día de nómina; una clave por día ("payday_2026-10-28"). */
    val paydayAnswers: Flow<Map<LocalDate, PaydayAnswer>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(PAYDAY_PREFIX)) return@mapNotNull null
            runCatching {
                LocalDate.parse(key.name.removePrefix(PAYDAY_PREFIX)) to PaydayAnswer.valueOf(value as String)
            }.getOrNull()
        }.toMap()
    }

    suspend fun savePaydayAnswer(date: LocalDate, answer: PaydayAnswer) {
        context.assistantDataStore.edit { it[stringPreferencesKey("$PAYDAY_PREFIX$date")] = answer.name }
    }

    /** Lo contestado a cada hábito propuesto (clave `habit_<key>`, valor `SI|NO;fecha;día;título`). */
    val habitAnswers: Flow<List<HabitAnswer>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(HABIT_PREFIX)) return@mapNotNull null
            runCatching {
                val (accepted, date, weekday, title) = (value as String).split(";", limit = 4)
                HabitAnswer(key.name.removePrefix(HABIT_PREFIX), title, DayOfWeek.valueOf(weekday), LocalDate.parse(date), accepted == "SI")
            }.getOrNull()
        }
    }

    suspend fun saveHabitAnswer(answer: HabitAnswer) {
        val value = listOf(if (answer.accepted) "SI" else "NO", answer.date, answer.weekday.name, answer.title).joinToString(";")
        context.assistantDataStore.edit { it[stringPreferencesKey("$HABIT_PREFIX${answer.key}")] = value }
    }

    /**
     * Lo escrito o dictado en el chat y lo contestado (clave `cmd_<id>`). Los campos van separados
     * por un carácter que no se teclea (US, 0x1F): el texto del usuario puede llevar ";" o saltos de línea.
     */
    val commandExchanges: Flow<List<CommandExchange>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(COMMAND_PREFIX)) return@mapNotNull null
            runCatching {
                val fields = (value as String).split(FIELD_SEPARATOR)
                CommandExchange(
                    id = key.name.removePrefix(COMMAND_PREFIX),
                    at = LocalDateTime.parse(fields[0]),
                    status = ExchangeStatus.valueOf(fields[1]),
                    text = fields[2],
                    reply = fields[3],
                    result = fields.getOrNull(4)?.ifEmpty { null },
                    undo = fields.getOrNull(5)?.ifEmpty { null }
                )
            }.getOrNull()
        }.sortedBy { it.at }
    }

    /** Crea o cambia una (mismo id). Las de hace más de [COMMANDS_KEEP_DAYS] días se olvidan. */
    suspend fun saveCommandExchange(exchange: CommandExchange) {
        val value = listOf(
            exchange.at.toString(), exchange.status.name, exchange.text, exchange.reply, exchange.result.orEmpty(), exchange.undo.orEmpty()
        ).joinToString(FIELD_SEPARATOR) { it.replace(FIELD_SEPARATOR, " ") }
        context.assistantDataStore.edit { prefs ->
            val oldest = exchange.at.minusDays(COMMANDS_KEEP_DAYS)
            prefs.asMap().forEach { (key, stored) ->
                if (key.name.startsWith(COMMAND_PREFIX)) {
                    val at = runCatching { LocalDateTime.parse((stored as String).substringBefore(FIELD_SEPARATOR)) }.getOrNull()
                    if (at == null || at.isBefore(oldest)) prefs.remove(key)
                }
            }
            prefs[stringPreferencesKey("$COMMAND_PREFIX${exchange.id}")] = value
        }
    }

    /** Lo contestado sobre cada cargo fijo (clave `leak_<clave>`, valor `SI|NO;fecha;concepto`). */
    val leakAnswers: Flow<List<LeakAnswer>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(LEAK_PREFIX)) return@mapNotNull null
            runCatching {
                val (keep, date, label) = (value as String).split(";", limit = 3)
                LeakAnswer(key.name.removePrefix(LEAK_PREFIX), label, keep == "SI", LocalDate.parse(date))
            }.getOrNull()
        }
    }

    suspend fun saveLeakAnswer(answer: LeakAnswer) {
        val value = listOf(if (answer.keep) "SI" else "NO", answer.date, answer.label).joinToString(";")
        context.assistantDataStore.edit { it[stringPreferencesKey("$LEAK_PREFIX${answer.key}")] = value }
    }

    /** Lo contestado a la replanificación de cada semana (clave `replan_<lunes>`, true = movidas). */
    val replanAnswers: Flow<Map<LocalDate, Boolean>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(REPLAN_PREFIX)) return@mapNotNull null
            runCatching { LocalDate.parse(key.name.removePrefix(REPLAN_PREFIX)) to (value == "MOVE") }.getOrNull()
        }.toMap()
    }

    suspend fun saveReplanAnswer(weekStart: LocalDate, moved: Boolean) {
        context.assistantDataStore.edit { it[stringPreferencesKey("$REPLAN_PREFIX$weekStart")] = if (moved) "MOVE" else "KEEP" }
    }

    /** Lo contestado a cada seguimiento (clave `followup_<id del mensaje>`, valor `LATER|OK;fecha;título`). */
    val followUpAnswers: Flow<List<FollowUpAnswer>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(FOLLOW_UP_PREFIX)) return@mapNotNull null
            runCatching {
                val (choice, date, title) = (value as String).split(";", limit = 3)
                FollowUpAnswer(key.name.removePrefix(FOLLOW_UP_PREFIX), title, choice == "LATER", LocalDate.parse(date))
            }.getOrNull()
        }
    }

    suspend fun saveFollowUpAnswer(answer: FollowUpAnswer) {
        val value = listOf(if (answer.postponed) "LATER" else "OK", answer.date, answer.title).joinToString(";")
        context.assistantDataStore.edit { it[stringPreferencesKey("$FOLLOW_UP_PREFIX${answer.id}")] = value }
    }

    /** Los días de repaso por los que pasó cada tarea sin hacerse (clave `postponed_<id>`). */
    val postponedReviews: Flow<Map<String, Set<LocalDate>>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(POSTPONED_PREFIX)) return@mapNotNull null
            val dates = (value as? Set<*>)?.mapNotNull { runCatching { LocalDate.parse(it as String) }.getOrNull() }?.toSet()
            dates?.let { key.name.removePrefix(POSTPONED_PREFIX) to it }
        }.toMap()
    }

    /**
     * Apunta que [taskIds] pasaron por el repaso de [reviewDate] (el mismo repaso cuenta una vez).
     * Olvida las tareas sin repasos en los últimos [POSTPONED_KEEP_DAYS] días: ya se hicieron o borraron.
     */
    suspend fun recordPostponed(taskIds: Collection<String>, reviewDate: LocalDate) {
        val cutoff = reviewDate.minusDays(POSTPONED_KEEP_DAYS)
        context.assistantDataStore.edit { prefs ->
            prefs.asMap().toMap().forEach { (key, value) ->
                if (!key.name.startsWith(POSTPONED_PREFIX)) return@forEach
                val latest = (value as? Set<*>)?.mapNotNull { runCatching { LocalDate.parse(it as String) }.getOrNull() }?.maxOrNull()
                if (latest == null || latest.isBefore(cutoff)) prefs.remove(key)
            }
            taskIds.forEach { id ->
                val key = stringSetPreferencesKey("$POSTPONED_PREFIX$id")
                prefs[key] = (prefs[key] ?: emptySet()) + reviewDate.toString()
            }
        }
    }

    /** Lo contestado sobre cada tarea atascada (clave `stuck_<id>`, valor `ELECCIÓN;repasos;último;título`). */
    val stuckAnswers: Flow<List<StuckAnswer>> = context.assistantDataStore.data.map { prefs ->
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(STUCK_PREFIX)) return@mapNotNull null
            runCatching {
                val (choice, reviews, lastReview, title) = (value as String).split(";", limit = 4)
                StuckAnswer(key.name.removePrefix(STUCK_PREFIX), title, reviews.toInt(), LocalDate.parse(lastReview), StuckChoice.valueOf(choice))
            }.getOrNull()
        }
    }

    suspend fun saveStuckAnswer(answer: StuckAnswer) {
        val value = listOf(answer.choice.name, answer.reviews, answer.lastReview, answer.title).joinToString(";")
        context.assistantDataStore.edit { it[stringPreferencesKey("$STUCK_PREFIX${answer.taskId}")] = value }
    }

    /** La versión nueva a la que se contestó "Más tarde" (una más nueva se vuelve a anunciar). */
    val dismissedUpdateVersion: Flow<Int?> = context.assistantDataStore.data.map { it[DISMISSED_UPDATE_VERSION] }

    /** Día de la última copia de seguridad guardada (para el recordatorio mensual). */
    val lastBackupDate: Flow<LocalDate?> = context.assistantDataStore.data
        .map { prefs -> prefs[LAST_BACKUP_DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }

    suspend fun recordBackup(date: LocalDate) {
        context.assistantDataStore.edit { it[LAST_BACKUP_DATE] = date.toString() }
    }

    /** Lo contestado a cada recordatorio de copia: id del mensaje (`backup-AAAA-MM`) → respuesta. */
    val backupAnswers: Flow<Map<String, BackupAnswer>> = context.assistantDataStore.data.map { prefs ->
        prefs[BACKUP_ANSWERS].orEmpty().mapNotNull { entry ->
            val (id, name) = entry.split("=", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            BackupAnswer.entries.firstOrNull { it.name == name }?.let { id to it }
        }.toMap()
    }

    suspend fun saveBackupAnswer(id: String, answer: BackupAnswer) {
        context.assistantDataStore.edit { it[BACKUP_ANSWERS] = it[BACKUP_ANSWERS].orEmpty() + "$id=${answer.name}" }
    }

    suspend fun dismissUpdate(versionCode: Int) {
        context.assistantDataStore.edit { it[DISMISSED_UPDATE_VERSION] = versionCode }
    }

    suspend fun saveDigestAnswer(answer: DigestAnswer) {
        context.assistantDataStore.edit { it[DIGEST_ANSWER] = answer.name }
    }

    suspend fun saveLeftoverOutcome(outcome: LeftoverOutcome) {
        context.assistantDataStore.edit { it[outcomeKey(outcome.reviewDate)] = encodeOutcome(outcome) }
    }

    /** Suma una tarea resuelta al repaso "una a una" (movida o hecha). */
    suspend fun countLeftoverResolved(reviewDate: LocalDate, moved: Boolean) {
        context.assistantDataStore.edit { prefs ->
            val key = outcomeKey(reviewDate)
            val outcome = prefs[key]?.let { decodeOutcome(reviewDate.toString(), it) } ?: return@edit
            prefs[key] = encodeOutcome(
                if (moved) outcome.copy(moved = outcome.moved + 1) else outcome.copy(done = outcome.done + 1)
            )
        }
    }

    /** Cuándo salió cada mensaje por primera vez ("id|2026-10-19T09:00"): da el orden y el día del chat. */
    val messageArrivals: Flow<Map<String, LocalDateTime>> = context.assistantDataStore.data.map { prefs ->
        prefs[MESSAGE_ARRIVALS].orEmpty().mapNotNull { entry ->
            val id = entry.substringBeforeLast('|')
            runCatching { id to LocalDateTime.parse(entry.substringAfterLast('|')) }.getOrNull()
        }.toMap()
    }

    /** Guarda la llegada de mensajes nuevos (los ya guardados no cambian) y olvida los muy antiguos. */
    suspend fun saveMessageArrivals(arrivals: Map<String, LocalDateTime>) {
        context.assistantDataStore.edit { prefs ->
            val stored = prefs[MESSAGE_ARRIVALS].orEmpty()
            val known = stored.map { it.substringBeforeLast('|') }.toSet()
            val keepFrom = arrivals.values.maxOrNull()?.minusDays(ARRIVALS_KEEP_DAYS)
            val kept = stored.filter { entry ->
                val at = runCatching { LocalDateTime.parse(entry.substringAfterLast('|')) }.getOrNull()
                at != null && (keepFrom == null || !at.isBefore(keepFrom))
            }
            prefs[MESSAGE_ARRIVALS] = kept.toSet() + arrivals.filterKeys { it !in known }.map { (id, at) -> "$id|$at" }
        }
    }

    suspend fun markRead(ids: Set<String>) {
        context.assistantDataStore.edit { it[READ_MESSAGE_IDS] = (it[READ_MESSAGE_IDS] ?: emptySet()) + ids }
    }

    /** Al cerrar sesión: el chat de esta cuenta no debe verlo la siguiente. */
    suspend fun clearAll() {
        context.assistantDataStore.edit { it.clear() }
    }

    /** Vaciar el chat: esos mensajes dejan de mostrarse (los nuevos sí saldrán). */
    suspend fun clearMessages(ids: Set<String>) {
        context.assistantDataStore.edit { it[CLEARED_MESSAGE_IDS] = (it[CLEARED_MESSAGE_IDS] ?: emptySet()) + ids }
    }

    private fun outcomeKey(reviewDate: LocalDate) = stringPreferencesKey("$OUTCOME_PREFIX$reviewDate")

    // "MOVE_ALL;TOMORROW;3;0;0": elección, día propuesto, total, movidas, hechas
    private fun encodeOutcome(o: LeftoverOutcome) = listOf(o.choice.name, o.target.name, o.total, o.moved, o.done).joinToString(";")

    private fun decodeOutcome(date: String, value: String): LeftoverOutcome? = runCatching {
        val (choice, target, total, moved, done) = value.split(";")
        LeftoverOutcome(
            reviewDate = LocalDate.parse(date),
            choice = LeftoverChoice.valueOf(choice),
            target = MoveTarget.valueOf(target),
            total = total.toInt(),
            moved = moved.toInt(),
            done = done.toInt()
        )
    }.getOrNull()

    private companion object {
        const val OUTCOME_PREFIX = "leftovers_"
        const val PAYDAY_PREFIX = "payday_"
        const val HABIT_PREFIX = "habit_"
        const val POSTPONED_PREFIX = "postponed_"
        const val STUCK_PREFIX = "stuck_"
        const val COMMAND_PREFIX = "cmd_"
        const val LEAK_PREFIX = "leak_"
        const val REPLAN_PREFIX = "replan_"
        const val FOLLOW_UP_PREFIX = "followup_"
        const val FIELD_SEPARATOR = "\u001F"
        const val COMMANDS_KEEP_DAYS = 7L
        const val POSTPONED_KEEP_DAYS = 60L
        const val ARRIVALS_KEEP_DAYS = 60L
        val MESSAGE_ARRIVALS = stringSetPreferencesKey("assistant_message_arrivals")
    }
}
