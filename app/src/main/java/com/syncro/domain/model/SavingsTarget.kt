package com.syncro.domain.model

import java.time.LocalDate
import java.time.YearMonth

/*
 * Objetivos de ahorro: algo concreto para lo que se aparta dinero ("💻 PC nuevo: 1.200 €"). Lo
 * apartado son los movimientos de "Ahorro e inversión" ([MovementCategory.SAVINGS]) que se apuntan
 * para ese objetivo ([Movement.targetId]); el progreso se calcula sumándolos, de cualquier cuenta y
 * desde siempre (un objetivo dura meses). Solo en el móvil, como el resto de Ahorros.
 */

/** Un objetivo: para qué es, su emoji y cuánto hace falta. */
data class SavingsTarget(
    val id: String,
    val name: String,
    val targetCents: Long,
    val emoji: String = DEFAULT_TARGET_EMOJI,
    /** Orden en la lista (los nuevos, al final). */
    val position: Int = 0
)

/** Los emojis que se ofrecen al crear un objetivo. */
val TARGET_EMOJIS = listOf("🎯", "💻", "🎮", "🚲", "✈️", "🏠", "🚗", "📱", "🏋️", "🎓", "💍", "🐶")
const val DEFAULT_TARGET_EMOJI = "🎯"

/** Cómo va un objetivo: lo apartado hasta hoy frente a lo que hace falta. */
data class SavingsTargetProgress(val target: SavingsTarget, val savedCents: Long) {
    val remainingCents: Long get() = (target.targetCents - savedCents).coerceAtLeast(0)
    /** De 0 a 100 (lo que pase de la meta no suma más). */
    val percent: Int get() = if (target.targetCents <= 0) 0 else (savedCents * 100 / target.targetCents).toInt().coerceIn(0, 100)
    val reached: Boolean get() = savedCents >= target.targetCents
}

/**
 * Lo apartado para cada objetivo hasta [today]: las aportaciones de "Ahorro e inversión" con su id.
 * Una que se repite cada mes cuenta una vez por cada mes ya llegado (las de meses que aún no han
 * llegado no se han apartado todavía).
 */
fun targetProgress(targets: List<SavingsTarget>, movements: List<Movement>, today: LocalDate): List<SavingsTargetProgress> {
    val savedById = movements
        .filter { it.category.isSaving && it.targetId != null }
        .groupBy { it.targetId!! }
        .mapValues { (_, contributions) -> contributions.sumOf { it.amountCents * it.timesUpTo(today) } }
    return targets.sortedBy { it.position }.map { SavingsTargetProgress(it, savedById[it.id] ?: 0) }
}

/** Cuántas veces ha contado ya un movimiento hasta [today]: 0 o 1, o un mes tras otro si se repite. */
internal fun Movement.timesUpTo(today: LocalDate): Long {
    if (date.isAfter(today)) return 0
    if (!repeatsMonthly) return 1
    var count = 0L
    var month = YearMonth.from(date)
    val last = YearMonth.from(today)
    while (!month.isAfter(last)) {
        if (dateIn(month)?.let { !it.isAfter(today) } == true) count++
        month = month.plusMonths(1)
    }
    return count
}

/** Por qué no se puede guardar un objetivo; el mensaje se enseña tal cual. */
class InvalidSavingsTargetException(message: String) : IllegalArgumentException(message)
