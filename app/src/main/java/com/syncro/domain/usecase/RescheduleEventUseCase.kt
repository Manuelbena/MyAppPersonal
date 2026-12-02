package com.syncro.domain.usecase

import com.syncro.domain.repository.EventRepository
import com.syncro.domain.repository.GoogleSyncRepository
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

/**
 * Cambia la hora (y, con [newDate], el día) de un evento conservando lo que dura: si acaba pasando la
 * medianoche, termina al día siguiente. Lo usan arrastrar en el timeline y "pasa lo del dentista al
 * jueves" en el chat. Solo ese evento: en uno que se repite es como editar "solo esta". Devuelve
 * cuándo empezaba (para deshacer), o null si no se movió (no existe, es de todo el día o ya estaba ahí).
 */
class RescheduleEventUseCase @Inject constructor(
    private val repository: EventRepository,
    private val googleSyncRepository: GoogleSyncRepository
) {
    suspend operator fun invoke(eventId: String, newStart: LocalTime, newDate: LocalDate? = null): LocalDateTime? {
        val event = repository.getEventById(eventId) ?: return null
        val date = newDate ?: event.date
        if (event.isAllDay) {
            // Uno de todo el día solo cambia de día (todos sus días a la vez)
            if (date == event.date) return null
            val days = java.time.temporal.ChronoUnit.DAYS.between(event.date, date)
            repository.insertEvent(event.copy(date = date, endDate = event.endDate.plusDays(days)))
            googleSyncRepository.pushEvent(eventId)
            return event.date.atTime(event.startTime)
        }
        if (event.startTime == newStart && event.date == date) return null
        val duration = Duration.between(event.date.atTime(event.startTime), event.endDate.atTime(event.endTime))
        val end = date.atTime(newStart).plus(duration)
        repository.insertEvent(
            event.copy(date = date, startTime = newStart, endDate = end.toLocalDate(), endTime = end.toLocalTime())
        )
        // Sin conexión se queda pendiente y se sube después, como cualquier cambio
        googleSyncRepository.pushEvent(eventId)
        return event.date.atTime(event.startTime)
    }
}
