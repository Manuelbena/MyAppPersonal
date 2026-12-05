package com.syncro.domain.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/*
 * Recordatorio de copia de seguridad. Las tareas y los eventos viven en Google, pero las notas, los
 * movimientos de Ahorros y los entrenos solo están en el móvil: si se pierde o se cambia, se van.
 * El asistente lo recuerda como mucho una vez al mes, y solo si hay algo que perder.
 */

/** Días sin copia a partir de los que se recuerda. */
const val BACKUP_REMINDER_DAYS = 30L

/** Lo mínimo que tiene que haber solo en el móvil para que valga la pena recordarlo. */
const val BACKUP_MIN_LOCAL_ITEMS = 5

/** Lo que solo está en este móvil (sin lo pendiente de subir a Google, que acabará allí). */
val DataLossSummary.localOnlyItems: Int get() = notes + movements + workouts

/** El recordatorio de este mes: cuánto hay solo en el móvil y cuándo fue la última copia. */
data class BackupReminder(val month: YearMonth, val localItems: Int, val lastBackup: LocalDate?)

enum class BackupAnswer { NOW, LATER }

/** Uno por mes: contestar "Ahora no" lo deja hasta el mes siguiente. */
fun backupMessageId(month: YearMonth) = "backup-$month"

/**
 * Si toca recordar la copia hoy: hay al menos [BACKUP_MIN_LOCAL_ITEMS] cosas solo en el móvil y la
 * última copia es de hace [BACKUP_REMINDER_DAYS] días o más (o no hay ninguna). Null si no toca.
 */
fun backupReminderFor(today: LocalDate, lastBackup: LocalDate?, summary: DataLossSummary): BackupReminder? {
    val items = summary.localOnlyItems
    if (items < BACKUP_MIN_LOCAL_ITEMS) return null
    val recent = lastBackup != null && ChronoUnit.DAYS.between(lastBackup, today) < BACKUP_REMINDER_DAYS
    if (recent) return null
    return BackupReminder(YearMonth.from(today), items, lastBackup)
}
