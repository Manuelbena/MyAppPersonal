package com.syncro.domain.model

/*
 * Ejercicios para elegir al montar una rutina (como la biblioteca de ejercicios de Hevy o Strong),
 * agrupados por músculo. El usuario puede escribir cualquier otro: el nombre es libre, y los que ya
 * usó salen también en el buscador.
 */

enum class MuscleGroup(val label: String) {
    CHEST("Pecho"),
    BACK("Espalda"),
    SHOULDERS("Hombro"),
    ARMS("Brazos"),
    LEGS("Pierna"),
    CORE("Core"),
    CARDIO("Cardio")
}

data class CatalogExercise(val name: String, val muscle: MuscleGroup)

val EXERCISE_CATALOG: List<CatalogExercise> = listOf(
    MuscleGroup.CHEST to listOf(
        "Press banca", "Press inclinado con barra", "Press inclinado con mancuernas", "Press banca con mancuernas",
        "Aperturas con mancuernas", "Cruce de poleas", "Fondos en paralelas", "Flexiones", "Press en máquina"
    ),
    MuscleGroup.BACK to listOf(
        "Dominadas", "Jalón al pecho", "Remo con barra", "Remo con mancuerna", "Remo en polea sentado",
        "Remo en máquina", "Peso muerto", "Pullover en polea", "Face pull"
    ),
    MuscleGroup.SHOULDERS to listOf(
        "Press militar", "Press militar con mancuernas", "Elevaciones laterales", "Elevaciones frontales",
        "Pájaros", "Encogimientos"
    ),
    MuscleGroup.ARMS to listOf(
        "Curl de bíceps con barra", "Curl de bíceps con mancuernas", "Curl martillo", "Curl en polea",
        "Extensión de tríceps en polea", "Press francés", "Fondos en banco", "Extensión de tríceps sobre la cabeza"
    ),
    MuscleGroup.LEGS to listOf(
        "Sentadilla", "Sentadilla goblet", "Sentadilla búlgara", "Prensa", "Peso muerto rumano", "Hip thrust",
        "Zancadas", "Extensión de cuádriceps", "Curl femoral", "Gemelos de pie", "Gemelos sentado"
    ),
    MuscleGroup.CORE to listOf(
        "Plancha", "Crunch", "Elevación de piernas", "Rueda abdominal", "Russian twist", "Pallof press"
    ),
    MuscleGroup.CARDIO to listOf(
        "Cinta", "Bici estática", "Elíptica", "Remo (máquina)", "Comba"
    )
).flatMap { (muscle, names) -> names.map { CatalogExercise(it, muscle) } }

/** Nombres de ejercicio para el buscador: los ya usados por el usuario y los del catálogo, sin repetir. */
fun exerciseSuggestions(query: String, used: Collection<String>): List<String> {
    val needle = stripAccents(query.trim().lowercase())
    val all = (used.map { it.trim() } + EXERCISE_CATALOG.map { it.name })
        .filter { it.isNotBlank() }
        .distinctBy { exerciseKey(it) }
    return if (needle.isEmpty()) all else all.filter { needle in stripAccents(it.lowercase()) }
}

internal fun stripAccents(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/**
 * Rutinas de ejemplo para empezar (empuje / tirón / pierna): se copian como rutinas del usuario,
 * sin kg (los pone él la primera vez), y luego son suyas para cambiarlas.
 */
enum class RoutineTemplate(val title: String, val emoji: String, internal val exercises: List<Pair<String, IntArray>>) {
    PUSH("Empuje", "💪", listOf(
        "Press banca" to intArrayOf(8, 8, 8, 8),
        "Press inclinado con mancuernas" to intArrayOf(10, 10, 10),
        "Press militar" to intArrayOf(10, 10, 10),
        "Elevaciones laterales" to intArrayOf(15, 15, 15),
        "Extensión de tríceps en polea" to intArrayOf(12, 12, 12)
    )),
    PULL("Tirón", "🧗", listOf(
        "Dominadas" to intArrayOf(8, 8, 8, 8),
        "Remo con barra" to intArrayOf(8, 8, 8),
        "Remo en polea sentado" to intArrayOf(12, 12, 12),
        "Face pull" to intArrayOf(15, 15, 15),
        "Curl de bíceps con barra" to intArrayOf(12, 12, 12)
    )),
    LEGS("Pierna", "🦵", listOf(
        "Sentadilla" to intArrayOf(8, 8, 8, 8),
        "Peso muerto rumano" to intArrayOf(10, 10, 10),
        "Prensa" to intArrayOf(12, 12, 12),
        "Curl femoral" to intArrayOf(12, 12, 12),
        "Gemelos de pie" to intArrayOf(15, 15, 15, 15)
    )),
    FULL_BODY("Full body", "🔥", listOf(
        "Sentadilla goblet" to intArrayOf(10, 10, 10),
        "Press banca con mancuernas" to intArrayOf(10, 10, 10),
        "Remo con mancuerna" to intArrayOf(10, 10, 10),
        "Press militar con mancuernas" to intArrayOf(10, 10, 10),
        "Rueda abdominal" to intArrayOf(10, 10, 10)
    ));

    /** La rutina del usuario hecha con esta plantilla (ids nuevos con [newId]). */
    fun toRoutine(id: String, newId: () -> String): WorkoutRoutine = WorkoutRoutine(
        id = id,
        name = title,
        exercises = exercises.map { (name, reps) ->
            WorkoutExercise(id = newId(), name = name, sets = reps.map { WorkoutSet(reps = it) })
        }
    )
}
