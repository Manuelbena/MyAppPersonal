package com.syncro.domain.usecase

import com.syncro.domain.model.AssistantCommand
import com.syncro.domain.model.CommandUndo
import com.syncro.domain.model.EVENT_CATEGORY_COLORS
import com.syncro.domain.model.MoveTargets
import com.syncro.domain.model.agendaAnswer
import com.syncro.domain.model.defaultReminderFor
import com.syncro.domain.model.doneText
import com.syncro.domain.model.moneyAnswer
import com.syncro.domain.model.moneyLines
import com.syncro.domain.model.notesAnswer
import com.syncro.domain.model.notUnderstoodText
import com.syncro.domain.model.nothingToMove
import com.syncro.domain.model.proposalText
import com.syncro.domain.model.savingsOffText
import com.syncro.domain.model.titleMatches
import com.syncro.domain.model.whenAnswer
import com.syncro.domain.model.Interpretation
import com.syncro.domain.repository.CommandInterpreter
import com.syncro.domain.repository.MovementRepository
import com.syncro.domain.repository.NoteRepository
import com.syncro.domain.repository.SavingsAccountRepository
import com.syncro.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject

/*
 * El chat que entiende lo que se escribe: interpretar, proponer (nada se hace sin "Hacerlo"),
 * hacerlo con los mismos casos de uso que la app (que validan y suben a Google), deshacerlo y
 * contestar preguntas leyendo lo que hay en el móvil. "La IA propone y el usuario decide".
 */

/** Lo que entiende el intérprete (reglas hoy; un modelo en el móvil mañana). */
class InterpretCommandUseCase @Inject constructor(private val interpreter: CommandInterpreter) {
    suspend operator fun invoke(text: String, at: LocalDateTime): Interpretation = interpreter.interpret(text, at)
}

/** Las tareas y eventos sin hacer, de hace un mes a dentro de un año, cuyo título encaja con [query]. */
class FindMoveTargetsUseCase @Inject constructor(
    private val getTasksInRange: GetTasksInRangeUseCase,
    private val getEventsInRange: GetEventsInRangeUseCase
) {
    suspend operator fun invoke(query: String, today: LocalDate): MoveTargets {
        val from = today.minusDays(MOVE_LOOKBACK_DAYS)
        val to = today.plusDays(MOVE_LOOKAHEAD_DAYS)
        return MoveTargets(
            tasks = getTasksInRange(from, to).first().filter { !it.isCompleted && titleMatches(it.title, query) }.distinctBy { it.id },
            events = getEventsInRange(from, to).first()
                .filter { !it.isCompleted && !it.date.isBefore(today) && titleMatches(it.title, query) }
                .distinctBy { it.id }
                // Los que se repiten: solo el próximo (no todas las repeticiones del año)
                .groupBy { it.seriesId ?: it.id }.values.map { group -> group.minBy { it.date } }
        )
    }

    private companion object {
        const val MOVE_LOOKBACK_DAYS = 30L
        const val MOVE_LOOKAHEAD_DAYS = 365L
    }
}

/** Una respuesta del chat: la propuesta (con "Hacerlo") o, si no hay nada que hacer, una respuesta sin más. */
data class CommandReply(val text: String, val needsConfirmation: Boolean)

/** La propuesta de una acción, o lo que se contesta a una pregunta. */
class ReplyToCommandUseCase @Inject constructor(
    private val findMoveTargets: FindMoveTargetsUseCase,
    private val answerQuestion: AnswerQuestionUseCase,
    private val resolveAccount: ResolveMovementAccountUseCase,
    private val settings: SettingsRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(command: AssistantCommand): CommandReply {
        val today = LocalDate.now(clock)
        // Con Ahorros apagado no se apuntan gastos ni se habla de dinero: se dice dónde encenderlo
        if (command.isAboutMoney() && !settings.settings.first().modules.savings) {
            return CommandReply(savingsOffText(), needsConfirmation = false)
        }
        return when (command) {
            is AssistantCommand.Action -> {
                val targets = (command as? AssistantCommand.Move)?.let { findMoveTargets(it.query, today) } ?: MoveTargets(emptyList(), emptyList())
                val text = if (command is AssistantCommand.AddMovement) {
                    resolveAccount(command).let { proposalText(it.command, today, accountName = it.nameToShow) }
                } else {
                    proposalText(command, today, targets)
                }
                text?.let { CommandReply(it, needsConfirmation = true) }
                    ?: CommandReply(nothingToMove((command as AssistantCommand.Move).query), needsConfirmation = false)
            }
            is AssistantCommand.Question -> CommandReply(answerQuestion(command), needsConfirmation = false)
            is AssistantCommand.Unknown -> CommandReply(notUnderstoodText(), needsConfirmation = false)
        }
    }
}

/** Lo que se dice al hacerlo y cómo deshacerlo. */
data class CommandOutcome(val text: String, val undo: CommandUndo?)

/**
 * Hace lo que el usuario confirmó, con los casos de uso de siempre: la tarea y el evento se suben a
 * Google (o quedan pendientes sin red), el gasto va a la cuenta de ahorro activa, el evento lleva el
 * aviso de su categoría. Falla sin hacer nada si los casos de uso no lo aceptan.
 */
class ExecuteCommandUseCase @Inject constructor(
    private val saveTask: SaveTaskUseCase,
    private val saveEvent: SaveEventUseCase,
    private val saveMovement: SaveMovementUseCase,
    private val resolveAccount: ResolveMovementAccountUseCase,
    private val findMoveTargets: FindMoveTargetsUseCase,
    private val moveTasks: MoveTasksUseCase,
    private val rescheduleEvent: RescheduleEventUseCase,
    private val clock: Clock
) {
    suspend operator fun invoke(command: AssistantCommand.Action): Result<CommandOutcome> {
        val today = LocalDate.now(clock)
        return when (command) {
            is AssistantCommand.CreateTask -> {
                val id = UUID.randomUUID().toString()
                saveTask(title = command.title, description = "", date = command.date, time = LocalTime.MIDNIGHT, id = id)
                    .map { CommandOutcome(doneText(command, today), CommandUndo.DeleteTask(id)) }
            }
            is AssistantCommand.CreateEvent -> {
                val id = UUID.randomUUID().toString()
                saveEvent(
                    id = id,
                    title = command.title,
                    description = null,
                    location = null,
                    date = command.date,
                    startTime = command.start,
                    endTime = command.end,
                    endDate = command.endDate,
                    categoryText = command.category,
                    categoryColor = EVENT_CATEGORY_COLORS[command.category] ?: EVENT_CATEGORY_COLORS.getValue("Otro"),
                    priority = null,
                    subtasks = emptyList(),
                    reminderMinutes = defaultReminderFor(command.category, isAllDay = false)
                ).map { CommandOutcome(doneText(command, today), CommandUndo.DeleteEvent(id)) }
            }
            is AssistantCommand.AddMovement -> {
                val id = UUID.randomUUID().toString()
                // La cuenta que nombró ("en la conjunta") o la activa; la nota ya sin ese trozo
                val resolved = resolveAccount(command)
                val movement = resolved.command
                saveMovement(
                    type = movement.type,
                    amountCents = movement.amountCents,
                    category = movement.category,
                    date = movement.date,
                    note = movement.note.orEmpty(),
                    repeatsMonthly = false,
                    id = id,
                    accountId = resolved.account.id
                ).map { CommandOutcome(doneText(movement, today, accountName = resolved.nameToShow), CommandUndo.DeleteMovement(id)) }
            }
            is AssistantCommand.Move -> {
                val targets = findMoveTargets(command.query, today)
                if (targets.isEmpty) return Result.failure(IllegalStateException(nothingToMove(command.query)))
                val taskDates = targets.tasks.associate { it.id to it.date }
                if (taskDates.isNotEmpty()) moveTasks(taskDates.keys.toList(), command.date)
                val eventStarts = targets.events.mapNotNull { event ->
                    rescheduleEvent(event.id, event.startTime, command.date)?.let { event.id to it }
                }.toMap()
                Result.success(
                    CommandOutcome(
                        doneText(command, today, moved = taskDates.size + eventStarts.size),
                        CommandUndo.MoveBack(taskDates, eventStarts)
                    )
                )
            }
        }
    }
}

/** "Deshacer" bajo lo que hizo el chat: lo creado se borra (también en Google) y lo movido vuelve. */
class UndoCommandUseCase @Inject constructor(
    private val deleteTask: DeleteTaskUseCase,
    private val deleteEvent: DeleteEventUseCase,
    private val deleteMovement: DeleteMovementUseCase,
    private val moveTasks: MoveTasksUseCase,
    private val rescheduleEvent: RescheduleEventUseCase
) {
    suspend operator fun invoke(undo: CommandUndo) {
        when (undo) {
            is CommandUndo.DeleteTask -> deleteTask(undo.id)
            is CommandUndo.DeleteEvent -> deleteEvent(undo.id)
            is CommandUndo.DeleteMovement -> deleteMovement(undo.id)
            is CommandUndo.MoveBack -> {
                undo.tasks.entries.groupBy({ it.value }, { it.key }).forEach { (date, ids) -> moveTasks(ids, date) }
                undo.events.forEach { (id, start) -> rescheduleEvent(id, start.toLocalTime(), start.toLocalDate()) }
            }
        }
    }
}

/**
 * Contesta una pregunta leyendo lo que hay en el móvil (no cambia nada): la agenda de un día,
 * cuánto se gastó, cuándo fue algo, qué se apuntó en las notas.
 */
class AnswerQuestionUseCase @Inject constructor(
    private val getTasksInRange: GetTasksInRangeUseCase,
    private val getEventsInRange: GetEventsInRangeUseCase,
    private val movements: MovementRepository,
    private val notes: NoteRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(question: AssistantCommand.Question): String {
        val today = LocalDate.now(clock)
        return when (question) {
            is AssistantCommand.AskAgenda ->
                agendaAnswer(
                    question.date, today,
                    getEventsInRange(question.date, question.date).first(),
                    getTasksInRange(question.date, question.date).first()
                )
            is AssistantCommand.AskMoney ->
                moneyAnswer(question, moneyLines(movements.getAllMovements(), question.type, question.category, question.from, question.to, today))
            is AssistantCommand.AskWhen -> {
                val from = if (question.past) today.minusDays(WHEN_RANGE_DAYS) else today
                val to = if (question.past) today else today.plusDays(WHEN_RANGE_DAYS)
                whenAnswer(question, today, getEventsInRange(from, to).first(), getTasksInRange(from, to).first())
            }
            is AssistantCommand.SearchNotes -> notesAnswer(question.query, notes.getAllNotes().first())
        }
    }

    private companion object {
        const val WHEN_RANGE_DAYS = 365L
    }
}

/** Un gasto dicho con palabras con su cuenta ya decidida. */
data class ResolvedMovement(
    val command: AssistantCommand.AddMovement,
    val account: com.syncro.domain.model.SavingsAccount,
    /** El nombre que hay que decir en la propuesta: si la nombró o si hay varias cuentas (null con una sola). */
    val nameToShow: String?
)

/**
 * La cuenta de un gasto o ingreso dicho con palabras: la que nombre ("… en la conjunta"), quitando
 * ese trozo de la nota (y con la categoría vuelta a adivinar sin él); si no nombra ninguna, la
 * activa de Ahorros, como al apuntarlo a mano.
 */
class ResolveMovementAccountUseCase @Inject constructor(private val accounts: SavingsAccountRepository) {
    suspend operator fun invoke(command: AssistantCommand.AddMovement): ResolvedMovement {
        val all = accounts.observeAccounts().first()
        val mentioned = com.syncro.domain.model.accountMentionedIn(command.note, all.all)
        if (mentioned == null) {
            return ResolvedMovement(command, all.active, all.active.name.takeIf { all.hasSeveral })
        }
        val (account, note) = mentioned
        val category = com.syncro.domain.model.suggestMovementCategory(note.orEmpty(), command.type)
        return ResolvedMovement(command.copy(note = note, category = category), account, account.name)
    }
}

private fun AssistantCommand.isAboutMoney(): Boolean =
    this is AssistantCommand.AddMovement || this is AssistantCommand.AskMoney
