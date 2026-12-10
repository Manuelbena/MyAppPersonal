package com.syncro.data.local

import com.syncro.domain.model.WorkoutSet

/*
 * Las series de un ejercicio como texto en Room: "62500/8/1;60000/8/0;/10/0" = gramos / repeticiones /
 * hecha (1 o 0), vacío lo que aún no se ha apuntado. El cardio añade segundos / metros al final
 * ("//1/1800/5000"); sin ellos el texto es el de siempre, así que no hace falta migración.
 * Solo aquí se convierte, como StoredTime.
 */

fun encodeSets(sets: List<WorkoutSet>): String =
    sets.joinToString(";") { set ->
        val base = "${set.weightGrams ?: ""}/${set.reps ?: ""}/${if (set.done) 1 else 0}"
        if (set.seconds == null && set.meters == null) base else "$base/${set.seconds ?: ""}/${set.meters ?: ""}"
    }

/** Lo que no se entienda se lee como una serie vacía: nunca se pierde el ejercicio entero. */
fun decodeSets(text: String): List<WorkoutSet> =
    if (text.isBlank()) emptyList()
    else text.split(";").map { part ->
        val fields = part.split("/")
        WorkoutSet(
            weightGrams = fields.getOrNull(0)?.toIntOrNull(),
            reps = fields.getOrNull(1)?.toIntOrNull(),
            done = fields.getOrNull(2) == "1",
            seconds = fields.getOrNull(3)?.toIntOrNull(),
            meters = fields.getOrNull(4)?.toIntOrNull()
        )
    }
