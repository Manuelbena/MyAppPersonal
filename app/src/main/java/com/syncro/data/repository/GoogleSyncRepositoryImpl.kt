package com.syncro.data.repository

import android.util.Log
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAuthIOException
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.client.util.Data
import com.google.api.client.util.DateTime
import com.google.api.services.calendar.model.Event
import com.google.api.services.calendar.model.EventAttendee
import com.google.api.services.calendar.model.EventDateTime
import com.google.api.services.tasks.model.Task
import com.syncro.data.local.dao.EventDao
import com.syncro.data.local.decodeGuests
import com.syncro.data.local.encodeGuests
import com.syncro.data.local.dao.TaskDao
import com.syncro.data.local.entity.EventEntity
import com.syncro.data.local.entity.SubtaskEntity
import com.syncro.data.local.entity.TaskEntity
import com.syncro.data.remote.GoogleRemoteDataSource
import com.syncro.data.sync.SyncScheduler
import com.syncro.domain.model.EventGuest
import com.syncro.domain.model.GoogleService
import com.syncro.domain.model.GuestResponse
import com.syncro.domain.model.normalizeGuestEmail
import com.syncro.domain.model.isValidEventRange
import com.syncro.domain.model.suggestEventCategory
import com.syncro.domain.repository.GoogleSyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject

class GoogleSyncRepositoryImpl @Inject constructor(
    private val remote: GoogleRemoteDataSource,
    private val taskDao: TaskDao,
    private val eventDao: EventDao,
    private val syncScheduler: SyncScheduler,
    // Fuente de "ahora" y de la zona horaria: en los tests es un reloj fijo
    private val clock: Clock,
) : GoogleSyncRepository {

    private val zone: ZoneId get() = clock.zone

    // Home y Calendario piden la sync de tareas a la vez y en cada cambio de día/mes, pero siempre
    // descarga lo mismo: se serializa y se omite si la última terminó hace menos de TASKS_SYNC_MIN_INTERVAL_MS
    private val tasksSyncMutex = Mutex()
    private var lastTasksSyncAt = 0L

    // region Sincronización Google -> local

    override suspend fun syncTasks(force: Boolean): Result<Unit> = tasksSyncMutex.withLock {
        if (!force && clock.millis() - lastTasksSyncAt < TASKS_SYNC_MIN_INTERVAL_MS) {
            return@withLock Result.success(Unit)
        }
        runGoogleCall("syncTasks", GoogleService.TASKS, confirmsAccess = true) { downloadAllTasks() }
            .onSuccess { lastTasksSyncAt = clock.millis() }
    }

    private suspend fun downloadAllTasks() {
        // Foto local tomada antes de descargar: una tarea subida durante la sync no se borra
        val localRemoteIds = taskDao.getSyncedRemoteIds()
        val remoteIds = mutableSetOf<String>()

        for (taskListId in remote.listTaskListIds()) {
            remote.listTasks(taskListId).forEach {
                remoteIds += it.id
                saveRemoteTask(it, taskListId)
            }
        }

        deleteStale(localRemoteIds, remoteIds, taskDao::deleteByRemoteIds)
    }

    override suspend fun syncCalendar(
        startDate: LocalDate,
        endDate: LocalDate
    ): Result<Unit> = runGoogleCall("syncCalendar", GoogleService.CALENDAR, confirmsAccess = true) {
        require(!endDate.isBefore(startDate)) { "endDate ($endDate) is before startDate ($startDate)" }
        // Solo se comparan para borrado los eventos locales que empiezan dentro del rango
        val localRemoteIds = eventDao.getSyncedRemoteIdsInRange(startDate.toEpochDay(), endDate.toEpochDay())
        val timeMin = DateTime(startDate.atStartOfDay(zone).toInstant().toEpochMilli())
        val timeMax = DateTime(endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val remoteIds = mutableSetOf<String>()

        remote.listEvents(timeMin, timeMax).forEach {
            remoteIds += it.id
            saveRemoteEvent(it)
        }

        deleteStale(localRemoteIds, remoteIds, eventDao::deleteByRemoteIds)
    }

    /**
     * Borra en local lo que tenía remoteId pero ya no existe en Google. Solo se llega aquí si la
     * descarga completa terminó sin errores, así que un fallo de red nunca borra datos locales.
     */
    private suspend fun deleteStale(
        localRemoteIds: List<String>,
        remoteIds: Set<String>,
        delete: suspend (List<String>) -> Unit
    ) {
        val stale = localRemoteIds.filterNot { it in remoteIds }
        if (stale.isEmpty()) return
        Log.d(TAG, "Deleting ${stale.size} items removed in Google")
        // Trozos para no superar el límite de variables de SQLite
        stale.chunked(SQLITE_MAX_VARIABLES).forEach { delete(it) }
    }

    private suspend fun saveRemoteTask(googleTask: Task, taskListId: String) {
        val existing = taskDao.getTaskByRemoteId(googleTask.id)
        // Cambios locales sin subir: gana la versión local, que se subirá en el próximo push
        if (existing != null && existing.pendingChanges > 0) return
        val title = googleTask.title.orEmpty()
        val description = googleTask.notes.orEmpty()
        val dateEpoch = resolveTaskDate(googleTask).toEpochDay()
        // Google Tasks no guarda la hora: se respeta la local y, si es nueva, es de todo el día (00:00)
        val time = existing?.time ?: ALL_DAY_TIME
        val isCompleted = googleTask.status == TASK_STATUS_COMPLETED

        val entity = existing?.copy(
            title = title,
            description = description,
            date = dateEpoch,
            time = time,
            isCompleted = isCompleted,
            taskListId = taskListId
        ) ?: TaskEntity(
            id = UUID.randomUUID().toString(),
            remoteId = googleTask.id,
            taskListId = taskListId,
            title = title,
            description = description,
            date = dateEpoch,
            time = time,
            isCompleted = isCompleted,
            categoryText = CATEGORY_GENERAL,
            categoryColor = COLOR_SLATE_400
        )
        taskDao.insertTask(entity)
    }

    private suspend fun saveRemoteEvent(googleEvent: Event) {
        val title = googleEvent.summary.orEmpty()
        val existing = eventDao.getEventByRemoteId(googleEvent.id)
        // Cambios locales sin subir: gana la versión local, que se subirá en el próximo push
        if (existing != null && existing.pendingChanges > 0) return
        // Reutilizar el id local si ya existe para no duplicar el evento si cambió el título
        val eventId = existing?.id ?: UUID.randomUUID().toString()
        val (description, subtasks) = parseDescription(googleEvent.description.orEmpty(), eventId)
        val (categoryName, categoryColor) = resolveCategory(title, googleEvent.colorId)
        val isAllDay = googleEvent.start.dateTime == null
        val startDate = googleEvent.start.toLocalDate()
        // En los de día completo Google da el fin como exclusivo (el día siguiente al último)
        val endDate = if (isAllDay) maxOf(startDate, googleEvent.end.toLocalDate().minusDays(1)) else googleEvent.end.toLocalDate()

        val entity = EventEntity(
            id = eventId,
            remoteId = googleEvent.id,
            title = cleanTitle(title),
            description = description,
            date = startDate.toEpochDay(),
            endDate = endDate.toEpochDay(),
            startTime = formatTime(googleEvent.start.dateTime),
            endTime = formatTime(googleEvent.end.dateTime),
            categoryText = categoryName,
            categoryColor = categoryColor,
            // La prioridad es de la app (Google no la tiene): se conserva la local; uno nuevo llega sin ella
            priority = existing?.priority,
            isAllDay = isAllDay,
            location = googleEvent.location,
            isCompleted = isCompletedTitle(title),
            // Google no sabe de la serie (solo le llegan repeticiones sueltas): se conserva la local
            seriesId = existing?.seriesId,
            // El aviso es de la app (a Google no se le manda): se conserva el local
            reminderMinutes = existing?.reminderMinutes,
            guests = encodeGuests(googleEvent.guests()),
            // La rutina de Entrenos es de la app (Google no la ve): se conserva la local
            routineId = existing?.routineId
        )
        eventDao.insertEventWithSubtasks(entity, subtasks)
    }

    /**
     * Con quién se comparte el evento según Google: los invitados menos uno mismo y las salas. Si nos
     * invitaron, quien organiza va también (marcado), aunque Google no lo ponga entre los invitados.
     * Las direcciones de calendarios (`…calendar.google.com`, p. ej. el organizador de los eventos
     * que crea Gmail) no son personas y no cuentan.
     */
    private fun Event.guests(): List<EventGuest> {
        val people = attendees.orEmpty()
            .filter { it.self != true && it.resource != true && it.email.isPerson() }
            .map {
                EventGuest(
                    email = normalizeGuestEmail(it.email),
                    name = it.displayName,
                    response = it.responseStatus.toGuestResponse(),
                    isOrganizer = it.organizer == true
                )
            }
        val owner = organizer?.takeIf { it.self != true && it.email.isPerson() } ?: return people
        if (people.any { it.isOrganizer }) return people
        val ownerEmail = normalizeGuestEmail(owner.email)
        return listOf(EventGuest(ownerEmail, owner.displayName, GuestResponse.ACCEPTED, isOrganizer = true)) +
            people.filterNot { it.email == ownerEmail }
    }

    private fun String?.isPerson(): Boolean =
        !isNullOrBlank() && !endsWith(GOOGLE_CALENDAR_ADDRESS_SUFFIX, ignoreCase = true)

    private fun String?.toGuestResponse(): GuestResponse = when (this) {
        "accepted" -> GuestResponse.ACCEPTED
        "declined" -> GuestResponse.DECLINED
        "tentative" -> GuestResponse.MAYBE
        else -> GuestResponse.PENDING
    }

    private fun GuestResponse.toGoogle(): String = when (this) {
        GuestResponse.ACCEPTED -> "accepted"
        GuestResponse.DECLINED -> "declined"
        GuestResponse.MAYBE -> "tentative"
        GuestResponse.PENDING -> "needsAction"
    }

    // endregion

    // region Subida local -> Google

    // Serializa las subidas: la inmediata de un caso de uso y la del worker podrían crear el
    // mismo elemento dos veces en Google
    private val pushMutex = Mutex()

    override suspend fun pushTask(taskId: String): Result<Unit> =
        pushMutex.withLock { runGoogleCall("pushTask", GoogleService.TASKS) { pushTaskInternal(taskId) } }
            .onFailure { syncScheduler.schedulePendingPush() }

    override suspend fun pushEvent(eventId: String): Result<Unit> =
        pushMutex.withLock { runGoogleCall("pushEvent", GoogleService.CALENDAR) { pushEventInternal(eventId) } }
            .onFailure { syncScheduler.schedulePendingPush() }

    override suspend fun pushPendingChanges(): Result<Unit> =
        pushMutex.withLock {
            runGoogleCall("pushPendingChanges", service = null) {
                // Se intenta subir todo aunque falle algún elemento; al final se propaga el primer error
                var firstError: Exception? = null
                suspend fun attempt(service: GoogleService, push: suspend () -> Unit) {
                    try {
                        push()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Pending item upload failed", e)
                        if (e.isMissingAccess()) missingAccess.update { it + service }
                        if (firstError == null) firstError = e
                    }
                }
                taskDao.getPendingTaskIds().forEach { attempt(GoogleService.TASKS) { pushTaskInternal(it) } }
                eventDao.getPendingEventIds().forEach { attempt(GoogleService.CALENDAR) { pushEventInternal(it) } }
                firstError?.let { throw it }
            }
        }.onFailure { syncScheduler.schedulePendingPush() }

    override fun observePendingChangesCount(): Flow<Int> =
        combine(taskDao.observePendingCount(), eventDao.observePendingCount()) { tasks, events -> tasks + events }

    private suspend fun pushTaskInternal(taskId: String) {
        val task = taskDao.getTaskById(taskId) ?: return
        if (task.remoteId != null && task.pendingChanges == 0) return
        if (task.isDeleted) {
            // Borrada en la app: se borra en Google (si llegó a subirse) y después del todo en local.
            // Si en Google ya no existía (404/410), el resultado es el mismo
            task.remoteId?.let { remoteId ->
                try {
                    remote.deleteTask(task.taskListId ?: DEFAULT_TASK_LIST, remoteId)
                } catch (e: GoogleJsonResponseException) {
                    if (!e.isNotFound()) throw e
                }
            }
            taskDao.deleteTaskById(task.id)
            return
        }

        val body = Task().apply {
            setTitle(task.title)
            setNotes(task.description)
            setStatus(if (task.isCompleted) TASK_STATUS_COMPLETED else TASK_STATUS_NEEDS_ACTION)
            // En un patch, null significa "no tocar"; NULL_STRING borra la fecha de completado
            setCompleted(
                if (task.isCompleted) DateTime(clock.millis()).toStringRfc3339() else Data.NULL_STRING
            )
        }
        val remoteId = task.remoteId
        // La fecha se envía al crear y cuando se cambió en la app (pasar a mañana…); si no, un patch
        // añadiría fecha a las tareas de Google que no la tienen.
        // Google Tasks solo guarda la fecha de vencimiento; la hora se descarta
        if (remoteId == null || task.dateChanged) {
            body.setDue("${LocalDate.ofEpochDay(task.date)}T00:00:00.000Z")
        }
        val syncedRemoteId = if (remoteId == null) {
            remote.insertTask(DEFAULT_TASK_LIST, body).id
        } else {
            try {
                // Las tareas sin lista conocida (creadas desde la app o previas a la migración) están en @default
                remote.patchTask(task.taskListId ?: DEFAULT_TASK_LIST, remoteId, body)
                remoteId
            } catch (e: GoogleJsonResponseException) {
                if (!e.isNotFound()) throw e
                // Se borró en Google mientras había cambios locales: gana el borrado
                taskDao.deleteTaskById(task.id)
                return
            }
        }
        taskDao.markSynced(task.id, syncedRemoteId, task.pendingChanges)
    }

    private suspend fun pushEventInternal(eventId: String) {
        val local = eventDao.getEventById(eventId) ?: return
        if (local.remoteId != null && local.pendingChanges == 0) return
        val guests = decodeGuests(local.guests)
        // Uno al que nos invitaron no es nuestro: sus invitados no se tocan ni se les avisa
        val isMine = guests.none { it.isOrganizer }
        if (local.isDeleted) {
            // Borrado en la app: se borra en Google (si llegó a subirse) y después del todo en local.
            // Si en Google ya no existía (404/410), el resultado es el mismo. Si era nuestro y
            // compartido, Google avisa a los invitados de que se cancela
            local.remoteId?.let { remoteId ->
                try {
                    remote.deleteEvent(remoteId, notifyGuests = isMine && guests.isNotEmpty())
                } catch (e: GoogleJsonResponseException) {
                    if (!e.isNotFound()) throw e
                }
            }
            eventDao.deleteEventById(local.id)
            return
        }
        val start = LocalDate.ofEpochDay(local.date).atTime(LocalTime.parse(local.startTime))
        val end = LocalDate.ofEpochDay(local.endDate).atTime(LocalTime.parse(local.endTime))
        if (!isValidEventRange(start, end)) {
            // Google lo rechazaría siempre (400): se queda pendiente hasta que el usuario lo corrija
            Log.w(TAG, "Skipping event with end before start: '${local.title}' on ${LocalDate.ofEpochDay(local.date)}")
            return
        }

        val body = local.toGoogleEvent(eventDao.getSubtasksForEvent(eventId))
        val remoteId = local.remoteId
        // Los invitados solo se mandan al crearlo o si cambiaron en la app: la lista reemplaza
        // entera la de Google, y mandarla siempre podría pisar a alguien añadido desde Google
        val sendGuests = isMine && (if (remoteId == null) guests.isNotEmpty() else local.guestsChanged)
        if (sendGuests) {
            // ArrayList: el cliente de Google copia la lista por reflexión (ver los avisos más abajo)
            body.attendees = guests.mapTo(ArrayList()) {
                EventAttendee().setEmail(it.email).setDisplayName(it.name).setResponseStatus(it.response.toGoogle())
            }
            // Compartido de verdad: quien está invitado también puede cambiarlo (hora, notas, subtareas…)
            if (guests.isNotEmpty()) body.guestsCanModify = true
        }
        val syncedRemoteId = if (remoteId == null) {
            remote.insertEvent(body, notifyGuests = sendGuests).id
        } else {
            try {
                remote.patchEvent(remoteId, body, notifyGuests = sendGuests)
                remoteId
            } catch (e: GoogleJsonResponseException) {
                if (!e.isNotFound()) throw e
                // Se borró en Google mientras había cambios locales: gana el borrado
                eventDao.deleteEventById(local.id)
                return
            }
        }
        eventDao.markSynced(local.id, syncedRemoteId, local.pendingChanges)
    }

    private fun EventEntity.toGoogleEvent(subtasks: List<SubtaskEntity>): Event {
        val eventDate = LocalDate.ofEpochDay(date)
        val eventEndDate = LocalDate.ofEpochDay(endDate)
        val googleTitle = if (isCompleted) "$COMPLETED_MARK $title" else title
        val googleDescription = buildDescription(description, subtasks)
        val googleLocation = location
        val googleColorId = CATEGORY_TO_GOOGLE_COLOR[categoryText]
        val allDay = isAllDayRange(startTime, endTime)
        val start = startTime
        val end = endTime
        val hasAppReminder = reminderMinutes != null
        return Event().apply {
            summary = googleTitle
            description = googleDescription
            location = googleLocation
            colorId = googleColorId
            // Con aviso de Syncro, Google Calendar no avisa (si no, llegarían dos). Sin él no se toca:
            // se respetan los avisos que el usuario tenga puestos en Google
            // ArrayList y no emptyList(): el cliente de Google copia la lista por reflexión y EmptyList no se puede crear
            if (hasAppReminder) reminders = Event.Reminders().setUseDefault(false).setOverrides(ArrayList())
            if (allDay) {
                // En Google el fin de un evento de día completo es exclusivo: el día siguiente
                setStart(EventDateTime().setDate(DateTime(eventDate.toString())))
                setEnd(EventDateTime().setDate(DateTime(eventEndDate.plusDays(1).toString())))
            } else {
                setStart(eventDateTime(eventDate, start))
                setEnd(eventDateTime(eventEndDate, end))
            }
        }
    }

    private fun GoogleJsonResponseException.isNotFound() = statusCode == 404 || statusCode == 410

    // endregion

    // region Infraestructura

    /** Servicios a los que Google nos ha dicho que no tenemos permiso (ver [observeMissingAccess]). */
    private val missingAccess = MutableStateFlow(emptySet<GoogleService>())

    override fun observeMissingAccess(): Flow<Set<GoogleService>> = missingAccess

    /**
     * Ejecuta [block] en IO y lo envuelve en un [Result]. Los errores (incluido
     * `UserRecoverableAuthIOException`, que la UI usa para pedir permisos) se registran y se
     * devuelven como fallo; la cancelación de la corrutina se propaga.
     *
     * Un fallo de permiso marca [service] sin acceso. Solo una descarga que funciona
     * ([confirmsAccess]) lo vuelve a dar por bueno: una subida puede "funcionar" sin llamar a Google
     * (si no había nada que subir) y no prueba nada.
     */
    private suspend fun runGoogleCall(
        operation: String,
        service: GoogleService?,
        confirmsAccess: Boolean = false,
        block: suspend () -> Unit
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                block()
                if (service != null && confirmsAccess) missingAccess.update { it - service }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$operation failed", e)
                if (service != null && e.isMissingAccess()) missingAccess.update { it + service }
                Result.failure(e)
            }
        }

    /**
     * Si el error es que no tenemos permiso: Google pide consentimiento (o no lo puede pedir, p. ej.
     * la cuenta ya no está en el móvil), el token no vale (401) o le faltan los permisos (403
     * `insufficientPermissions`). Otros 403, como los límites de uso, son pasajeros y no cuentan.
     */
    private fun Throwable.isMissingAccess(): Boolean = when (this) {
        is GoogleAuthIOException -> true
        is GoogleJsonResponseException -> statusCode == 401 ||
            (statusCode == 403 && details?.errors.orEmpty().any { it.reason == INSUFFICIENT_PERMISSIONS })
        else -> false
    }

    // endregion

    // region Mapeo y parseo

    private fun cleanTitle(title: String): String = title
        .replace("[x]", "", ignoreCase = true)
        .replace("[ ]", "")
        .replace(COMPLETED_MARK, "")
        .trim()

    private fun isCompletedTitle(title: String): Boolean =
        title.contains("[x]", ignoreCase = true) ||
            title.contains(COMPLETED_MARK) ||
            title.startsWith("Cancelado", ignoreCase = true) ||
            title.startsWith("Done", ignoreCase = true)

    /**
     * Categoría y color de la app: primero por el colorId de Google Calendar (el que pone Syncro al
     * subir) y, si no dice nada, por el título con las mismas palabras que el formulario
     * ([suggestEventCategory]). "Otro" solo llega por color: no se adivina por el título.
     */
    private fun resolveCategory(title: String, colorId: String?): Pair<String, Int> {
        val category = CATEGORY_TO_GOOGLE_COLOR.entries.firstOrNull { it.value == colorId }?.key
            ?: suggestEventCategory(title)
        return category?.let { it to CATEGORY_COLORS.getValue(it) }
            ?: (CATEGORY_GENERAL to (GOOGLE_COLORS[colorId] ?: GOOGLE_DEFAULT_COLOR))
    }

    /**
     * Separa la descripción real de la lista de subtareas que Syncro añade tras "Subtareas:".
     * Formato de línea aceptado: `- [ ] título`, `- [x] título`, `x título` o texto libre.
     */
    private fun parseDescription(raw: String, eventId: String): Pair<String, List<SubtaskEntity>> {
        val parts = raw.split(SUBTASKS_HEADER_REGEX, limit = 2)
        if (parts.size < 2) return raw to emptyList()

        val subtasks = parts[1].lines().mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.contains("vacio", ignoreCase = true)) return@mapNotNull null
            val match = SUBTASK_LINE_REGEX.matchEntire(trimmed) ?: return@mapNotNull null
            val subtaskTitle = match.groupValues[2].trim()
            if (subtaskTitle.isEmpty()) return@mapNotNull null
            SubtaskEntity(
                eventId = eventId,
                title = subtaskTitle,
                isCompleted = match.groupValues[1].contains('x', ignoreCase = true)
            )
        }
        return parts[0].trim() to subtasks
    }

    private fun buildDescription(description: String?, subtasks: List<SubtaskEntity>): String = buildString {
        description?.let { append(it).append("\n\n") }
        if (subtasks.isNotEmpty()) {
            append("Subtareas:\n")
            subtasks.forEach { append(if (it.isCompleted) "- [x] " else "- [ ] ").append(it.title).append('\n') }
        }
    }.trim()

    private fun isAllDayRange(startTime: String, endTime: String) =
        startTime == ALL_DAY_TIME && endTime == ALL_DAY_TIME

    private fun eventDateTime(date: LocalDate, time: String): EventDateTime {
        val instant = date.atTime(LocalTime.parse(time)).atZone(zone).toInstant()
        return EventDateTime().setDateTime(DateTime(instant.toEpochMilli()))
    }

    /** Fecha local del inicio de un evento; los eventos de día completo usan `date` sin zona. */
    private fun EventDateTime.toLocalDate(): LocalDate =
        dateTime?.let { Instant.ofEpochMilli(it.value).atZone(zone).toLocalDate() }
            ?: LocalDate.parse(date.toStringRfc3339())

    private fun formatTime(dateTime: DateTime?): String =
        dateTime?.let { Instant.ofEpochMilli(it.value).atZone(zone).format(TIME_FORMATTER) } ?: "00:00"

    /**
     * Día en que se muestra una tarea de Google Tasks:
     * - Con fecha límite: esa fecha (`due` es RFC3339 con la fecha en UTC; no se convierte de zona).
     * - Sin fecha y completada: el día en que se completó, para que no se muevan.
     * - Sin fecha y pendiente: hoy, para que no queden olvidadas en días pasados.
     */
    private fun resolveTaskDate(googleTask: Task): LocalDate {
        val today = LocalDate.now(clock)
        googleTask.due?.let { due ->
            return runCatching { OffsetDateTime.parse(due).toLocalDate() }.getOrDefault(today)
        }
        val completed = googleTask.completed
        if (googleTask.status == TASK_STATUS_COMPLETED && completed != null) {
            return runCatching { OffsetDateTime.parse(completed).atZoneSameInstant(zone).toLocalDate() }
                .getOrDefault(today)
        }
        return today
    }

    // endregion

    private companion object {
        const val TAG = "GoogleSync"
        /** Motivo del 403 cuando el token no lleva los permisos que hacen falta. */
        const val INSUFFICIENT_PERMISSIONS = "insufficientPermissions"
        const val DEFAULT_TASK_LIST = "@default"
        const val TASK_STATUS_COMPLETED = "completed"
        const val TASK_STATUS_NEEDS_ACTION = "needsAction"
        const val TASKS_SYNC_MIN_INTERVAL_MS = 60_000L
        const val ALL_DAY_TIME = "00:00" // Los eventos de día completo se guardan como 00:00–00:00
        const val SQLITE_MAX_VARIABLES = 500
        const val COMPLETED_MARK = "✅"
        const val CATEGORY_GENERAL = "General"
        /** Direcciones de calendarios, no de personas (unknownorganizer@calendar.google.com, …@group.calendar.google.com). */
        const val GOOGLE_CALENDAR_ADDRESS_SUFFIX = "calendar.google.com"
        val COLOR_SLATE_400 = 0xFF94A3B8.toInt()
        val GOOGLE_DEFAULT_COLOR = 0xFF4285F4.toInt()

        val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val SUBTASKS_HEADER_REGEX = Regex("subtareas:", RegexOption.IGNORE_CASE)
        // Grupo 1: marca de estado opcional ([ ], [x] o "x "); grupo 2: título
        val SUBTASK_LINE_REGEX = Regex("""^[-•*]?\s*(\[[ xX]]|[xX](?=\s))?\s*(.*)$""")

        // Categoría de la app -> colorId de Google Calendar
        val CATEGORY_TO_GOOGLE_COLOR = mapOf(
            "Trabajo" to "6",   // Mandarina
            "Personal" to "2",  // Salvia
            "Salud" to "11",    // Tomate
            "Ocio" to "5",      // Plátano
            "Deporte" to "4",   // Flamenco
            "Compras" to "3",   // Uva
            "Recados" to "7",   // Pavo real
            "Otro" to "8"       // Grafito
        )

        /** Color local de cada categoría (el mismo que en el formulario de evento). */
        val CATEGORY_COLORS = mapOf(
            "Trabajo" to 0xFF6366F1.toInt(),  // Indigo500
            "Personal" to 0xFF10B981.toInt(), // Emerald500
            "Salud" to 0xFFFF5252.toInt(),
            "Ocio" to 0xFFF59E0B.toInt(),     // Amber500
            "Deporte" to 0xFFEC4899.toInt(),  // Pink500
            "Compras" to 0xFF8B5CF6.toInt(),  // Violet500
            "Recados" to 0xFF0EA5E9.toInt(),  // Sky500
            "Otro" to 0xFF64748B.toInt()      // Slate500
        )

        val GOOGLE_COLORS = mapOf(
            "1" to 0xFFA4BDFC.toInt(),
            "2" to 0xFF7AE7BF.toInt(),
            "3" to 0xFFBDADFF.toInt(),
            "4" to 0xFFFF887C.toInt(),
            "5" to 0xFFFBD75B.toInt(),
            "6" to 0xFFFFB878.toInt(),
            "7" to 0xFF46D6DB.toInt(),
            "8" to 0xFFE1E1E1.toInt(),
            "9" to 0xFF5484ED.toInt(),
            "10" to 0xFF51B749.toInt(),
            "11" to 0xFFDC2127.toInt()
        )
    }
}
