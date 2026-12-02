package com.syncro.domain.model

/*
 * Hábitos de cuidado: las tareas pequeñas de cada día para estar bien ("Beber 2 L de agua",
 * "Estirar 10 min", "Creatina", "Dormir antes de las 00:00"). En Inicio van en su propio grupo,
 * "Cuidarme", para que no se mezclen con los recados y el trabajo. Se reconocen por el título
 * (mismas reglas que las sugerencias de categoría: sin tildes, palabras enteras, "*" = raíz).
 */

private val SELF_CARE_WORDS = listOf(
    // Beber, comer, suplementos
    "agua", "beber", "hidratar*", "creatina", "proteina", "vitamina*", "suplemento*", "fruta", "verdura*",
    // Moverse y estirar (lo pequeño; el entreno es un evento de Deporte)
    "estirar", "estiramiento*", "caminar", "pasear", "paseo", "pasos", "yoga", "movilidad",
    // Descansar y la cabeza
    "dormir", "descansar", "siesta", "meditar", "meditacion", "respirar", "respiracion", "diario", "leer",
    // Cuidado personal
    "skincare", "crema", "protector solar", "dientes", "hilo dental", "afeitar*", "ducha fria",
    // Medicación
    "pastilla*", "medicacion", "medicina*"
)

/** Si la tarea es un hábito de cuidado (por su título). */
val SyncroItem.Task.isSelfCare: Boolean get() = containsAnyWord(title, SELF_CARE_WORDS)
