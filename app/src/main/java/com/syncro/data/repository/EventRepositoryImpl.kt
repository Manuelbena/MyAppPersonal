package com.syncro.data.repository

import com.syncro.data.local.decodeGuests
import com.syncro.data.local.encodeGuests
import com.syncro.data.local.toLocalTimeOrMidnight
import com.syncro.data.local.toStoredTime
import com.syncro.domain.model.ArgbColor
import com.syncro.data.local.dao.EventDao
import com.syncro.data.local.dao.RepeatSeriesDao
import com.syncro.data.local.entity.EventEntity
import com.syncro.data.local.entity.EventWithSubtasks
import com.syncro.data.local.entity.SubtaskEntity
import com.syncro.domain.model.EventGuest
import com.syncro.domain.model.Priority
import com.syncro.domain.model.normalizeGuestEmail
import com.syncro.domain.model.Recurrence
import com.syncro.domain.model.Subtask
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class EventRepositoryImpl @Inject constructor(
    private val dao: EventDao,
    private val seriesDao: RepeatSeriesDao
) : EventRepository {

    // Cómo se repite cada serie, para enseñarlo en cada repetición
    private val repeats: Flow<Map<String, Recurrence?>> =
        seriesDao.observeAll().map { all -> all.associate { it.id to it.toRecurrence() } }

    private fun Flow<List<EventWithSubtasks>>.toDomain(): Flow<List<SyncroItem.Event>> =
        combine(this, repeats) { relations, repeats -> relations.map { it.toDomain(repeats) } }

    override fun getEventsByDate(date: LocalDate): Flow<List<SyncroItem.Event>> =
        dao.getEventsByDate(date.toEpochDay()).toDomain()

    override fun getEventsInRange(startDate: LocalDate, endDate: LocalDate): Flow<List<SyncroItem.Event>> =
        dao.getEventsInRange(startDate.toEpochDay(), endDate.toEpochDay()).toDomain()

    override suspend fun insertEvent(event: SyncroItem.Event) {
        require(event.id.isNotBlank()) { "El id del evento lo asigna el dominio" }
        val eventId = event.id
        val existing = dao.getEventById(eventId)
        // Invitados distintos de los guardados (por correo: la respuesta la cambia Google, no la app)
        val guestsChanged = event.guests.emails() != decodeGuests(existing?.guests.orEmpty()).emails()
        val entity = EventEntity(
            id = eventId,
            remoteId = event.remoteId ?: existing?.remoteId,
            title = event.title,
            description = event.description,
            date = event.date.toEpochDay(),
            endDate = event.endDate.toEpochDay(),
            startTime = event.startTime.toStoredTime(),
            endTime = event.endTime.toStoredTime(),
            categoryText = event.categoryText,
            categoryColor = event.categoryColor.argb,
            priority = event.priority?.name,
            location = event.location,
            isCompleted = event.isCompleted,
            pendingChanges = (existing?.pendingChanges ?: 0) + 1,
            seriesId = event.seriesId,
            reminderMinutes = event.reminderMinutes,
            guests = encodeGuests(event.guests),
            // Sigue marcado hasta que se suba aunque ahora no cambien (p. ej. editado otra vez sin red)
            guestsChanged = guestsChanged || existing?.guestsChanged == true,
            routineId = event.routineId
        )

        // insertEventWithSubtasks siempre limpia las subtareas previas antes de reinsertar,
        // incluso con lista vacía: evita depender del borrado en cascada implícito de REPLACE.
        val subtaskEntities = event.subtasks.map {
            SubtaskEntity(eventId = eventId, title = it.title, isCompleted = it.isCompleted)
        }
        dao.insertEventWithSubtasks(entity, subtaskEntities)
    }

    override suspend fun getEventById(eventId: String): SyncroItem.Event? {
        // Un evento borrado ya no existe para la app, aunque siga en la tabla hasta borrarse en Google
        val entity = dao.getEventById(eventId)?.takeUnless { it.isDeleted } ?: return null
        val subtasks = dao.getSubtasksForEvent(eventId)
        val repeats = entity.seriesId?.let { id -> mapOf(id to seriesDao.getById(id)?.toRecurrence()) }.orEmpty()
        return EventWithSubtasks(entity, subtasks).toDomain(repeats)
    }

    private fun EventWithSubtasks.toDomain(repeats: Map<String, Recurrence?>): SyncroItem.Event {
        val subtasks = subtasks.map { Subtask(title = it.title, isCompleted = it.isCompleted) }
        return SyncroItem.Event(
            id = event.id,
            remoteId = event.remoteId,
            title = event.title,
            description = event.description,
            date = LocalDate.ofEpochDay(event.date),
            endDate = LocalDate.ofEpochDay(event.endDate),
            startTime = event.startTime.toLocalTimeOrMidnight(),
            endTime = event.endTime.toLocalTimeOrMidnight(),
            categoryText = event.categoryText,
            categoryColor = ArgbColor(event.categoryColor),
            priority = event.priority?.let { Priority.valueOf(it) },
            subtasks = subtasks,
            isCompleted = event.isCompleted,
            location = event.location,
            seriesId = event.seriesId,
            repeat = event.seriesId?.let { repeats[it] },
            reminderMinutes = event.reminderMinutes,
            guests = decodeGuests(event.guests),
            routineId = event.routineId
        )
    }

    private fun List<EventGuest>.emails(): Set<String> = map { normalizeGuestEmail(it.email) }.toSet()

    override suspend fun toggleSubtaskCompletion(eventId: String, subtaskTitle: String) {
        dao.toggleSubtaskCompletion(eventId, subtaskTitle)
    }

    override suspend fun toggleEventCompletion(eventId: String) {
        dao.toggleEventCompletion(eventId)
    }

    override suspend fun deleteEvent(eventId: String) {
        dao.markEventDeleted(eventId)
    }

    override suspend fun restoreEvent(eventId: String): Boolean {
        return dao.restoreEvent(eventId) > 0
    }

    override fun observeEventsWithReminder(from: LocalDate): Flow<List<SyncroItem.Event>> =
        dao.observeWithReminder(from.toEpochDay()).toDomain()

    override fun observeRecentGuestLists(): Flow<List<List<EventGuest>>> =
        dao.observeRecentGuests(RECENT_SHARED_EVENTS).map { rows -> rows.map(::decodeGuests) }

    override suspend fun getEventIdsInSeries(seriesId: String, from: LocalDate): List<String> =
        dao.getIdsInSeries(seriesId, from.toEpochDay())

    private companion object {
        /** De cuántos eventos compartidos se sacan las sugerencias de invitados. */
        const val RECENT_SHARED_EVENTS = 50
    }
}
