package com.syncro.domain.model

import java.time.LocalDate

/*
 * Seguimiento que no agobia: para algo grande que se acerca (un evento con varias subtareas, como
 * una mudanza o un viaje) el asistente pregunta "¿Cómo vas?" con lo que falta. Como mucho una
 * pregunta al día y cada cosa una vez por semana; se apaga en Ajustes > Asistente.
 */

data class FollowUp(val event: SyncroItem.Event, val weekStart: LocalDate) {
    val id: String get() = followUpId(event.id, weekStart)
    val done: Int get() = event.subtasks.count { it.isCompleted }
    val pending: List<Subtask> get() = event.subtasks.filterNot { it.isCompleted }
}

/** Desde cuántas subtareas es "algo grande", y cuántos días antes se pregunta. */
const val FOLLOW_UP_MIN_SUBTASKS = 3
const val FOLLOW_UP_DAYS_AHEAD = 7L

/**
 * La pregunta de hoy, o null: el próximo evento sin hacer, de mañana a [FOLLOW_UP_DAYS_AHEAD] días,
 * con al menos [FOLLOW_UP_MIN_SUBTASKS] subtareas y alguna pendiente, que no se haya preguntado esta
 * semana. Si hoy ya se contestó uno ([answeredToday]), nada más.
 */
fun followUpFor(events: List<SyncroItem.Event>, today: LocalDate, answeredIds: Set<String>, answeredToday: Boolean): FollowUp? {
    if (answeredToday) return null
    val week = weekStartOf(today)
    return events
        .filter { event ->
            !event.isCompleted && event.date.isAfter(today) && !event.date.isAfter(today.plusDays(FOLLOW_UP_DAYS_AHEAD)) &&
                event.subtasks.size >= FOLLOW_UP_MIN_SUBTASKS && event.subtasks.any { !it.isCompleted }
        }
        .distinctBy { it.id }
        .sortedWith(compareBy({ it.date }, { it.startTime }))
        .map { FollowUp(it, week) }
        .firstOrNull { it.id !in answeredIds }
}

fun followUpId(eventId: String, weekStart: LocalDate) = "followup-$eventId-$weekStart"

/** Lo contestado a un seguimiento ("Va bien" o "Pasarlo una semana"), y cuándo. */
data class FollowUpAnswer(val id: String, val title: String, val postponed: Boolean, val date: LocalDate)
