package com.syncro.domain.model

import java.time.LocalDate
import java.time.YearMonth

/*
 * Detector de fugas en Ahorros: lo que se paga cada mes casi sin darse cuenta. Cuenta los gastos
 * marcados como mensuales y encuentra los que se repiten con el mismo concepto sin estar marcados
 * (tres meses de los últimos seis, con un importe parecido). Con eso Ahorros enseña cuánto se va al
 * mes y al año, y el asistente pregunta por cada suscripción si se sigue usando.
 */

/** Un cargo que se repite cada mes: [markedMonthly] si el usuario lo apuntó como mensual. */
data class RecurringCharge(
    val key: String,
    val label: String,
    val monthlyCents: Long,
    val category: MovementCategory,
    val markedMonthly: Boolean,
    val months: Int
) {
    val yearlyCents: Long get() = monthlyCents * 12
    /** Lo que el asistente pregunta si se sigue usando: suscripciones y lo que se repite sin marcar. */
    val worthAsking: Boolean get() = category == MovementCategory.SUBSCRIPTIONS || !markedMonthly
}

data class RecurringCharges(val charges: List<RecurringCharge>) {
    val monthlyCents: Long get() = charges.sumOf { it.monthlyCents }
    val yearlyCents: Long get() = monthlyCents * 12
    val subscriptionsMonthlyCents: Long get() = charges.filter { it.category == MovementCategory.SUBSCRIPTIONS }.sumOf { it.monthlyCents }
}

/** Meses que se miran para encontrar lo que se repite sin marcar, y cuántos hacen falta. */
const val LEAK_LOOKBACK_MONTHS = 6L
const val LEAK_MIN_MONTHS = 3
/** Cuánto puede variar el importe de un mes a otro para ser "el mismo" cargo (una factura de luz varía). */
private const val LEAK_AMOUNT_TOLERANCE = 0.2

/**
 * Los cargos fijos de hoy: los gastos mensuales que ya empezaron (sin el ahorro: no es gasto) y los
 * gastos con el mismo concepto en [LEAK_MIN_MONTHS] de los últimos [LEAK_LOOKBACK_MONTHS] meses, el
 * último en los dos últimos meses (si no, ya se dio de baja).
 */
fun recurringCharges(movements: List<Movement>, today: LocalDate): RecurringCharges {
    val expenses = movements.filter { it.type == MovementType.EXPENSE && !it.category.isSaving && !it.date.isAfter(today) }
    val marked = expenses.filter { it.repeatsMonthly }.map { movement ->
        val label = movement.note?.takeIf { it.isNotBlank() } ?: movement.category.label
        RecurringCharge(chargeKey(label), label, movement.amountCents, movement.category, markedMonthly = true, months = monthsSince(movement.date, today))
    }

    val thisMonth = YearMonth.from(today)
    val since = thisMonth.minusMonths(LEAK_LOOKBACK_MONTHS - 1).atDay(1)
    val markedKeys = marked.map { it.key }.toSet()
    val detected = expenses
        .filter { !it.repeatsMonthly && !it.note.isNullOrBlank() && !it.date.isBefore(since) }
        .groupBy { chargeKey(it.note!!) }
        .filterKeys { it !in markedKeys }
        .mapNotNull { (key, group) ->
            val byMonth = group.groupBy { YearMonth.from(it.date) }
            if (byMonth.size < LEAK_MIN_MONTHS) return@mapNotNull null
            if (byMonth.keys.max().isBefore(thisMonth.minusMonths(1))) return@mapNotNull null
            // Un importe por mes (el total de ese mes) y todos cerca de la mediana
            val monthly = byMonth.values.map { list -> list.sumOf { it.amountCents } }.sorted()
            val median = monthly[monthly.size / 2]
            if (monthly.any { kotlin.math.abs(it - median) > median * LEAK_AMOUNT_TOLERANCE }) return@mapNotNull null
            val latest = group.maxBy { it.date }
            RecurringCharge(key, latest.note!!.trim(), median, latest.category, markedMonthly = false, months = byMonth.size)
        }

    return RecurringCharges((marked + detected).sortedByDescending { it.monthlyCents })
}

/** La clave de un cargo: el concepto sin mayúsculas, tildes ni espacios de más. */
fun chargeKey(label: String): String = normalizeForMatch(label).replace(Regex("\\s+"), " ").trim()

private fun monthsSince(date: LocalDate, today: LocalDate): Int =
    (java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(date), YearMonth.from(today)) + 1).toInt()

/** El id de la pregunta del asistente sobre un cargo. */
fun leakId(key: String) = "leak-$key"

/** Lo que contestó el usuario sobre un cargo, y cuándo (no se pregunta más de uno al día). */
data class LeakAnswer(val key: String, val label: String, val keep: Boolean, val date: LocalDate)
