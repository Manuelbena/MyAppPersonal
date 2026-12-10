package com.syncro.domain.model

import java.time.LocalTime

/**
 * Los avisos diarios: cada uno se puede apagar y cambiar de hora. La hora de la noche marca además
 * cuándo "acaba el día" para el asistente: desde ella se repasan las pendientes de hoy y ya no se
 * preguntan las prioridades (aunque el aviso de la noche esté apagado).
 */
data class DigestSettings(
    val morningEnabled: Boolean = true,
    val morningTime: LocalTime = DigestMoment.MORNING.defaultTime,
    val eveningEnabled: Boolean = true,
    val eveningTime: LocalTime = DigestMoment.EVENING.defaultTime
) {
    fun isEnabled(moment: DigestMoment): Boolean = when (moment) {
        DigestMoment.MORNING -> morningEnabled
        DigestMoment.EVENING -> eveningEnabled
    }

    fun timeOf(moment: DigestMoment): LocalTime = when (moment) {
        DigestMoment.MORNING -> morningTime
        DigestMoment.EVENING -> eveningTime
    }
}

/** Qué hace el asistente por su cuenta. */
data class AssistantSettings(
    /** Preguntar cada mañana por las prioridades del día. */
    val focusEnabled: Boolean = true,
    /** Preguntar qué hacer con las tareas que se quedaron sin hacer. */
    val leftoversEnabled: Boolean = true,
    /** Avisar en el chat al llegar al 80 % de un presupuesto y al pasarse. */
    val budgetAlertsEnabled: Boolean = true,
    /** Avisar en el chat (y en los resúmenes) de eventos que se pisan y de días a tope. */
    val dayLoadEnabled: Boolean = true,
    /** Contar los entrenos en el resumen de la semana y animar si se llevan días sin entrenar. */
    val workoutsEnabled: Boolean = true,
    /** Avisar de suscripciones y cargos que se repiten cada mes, y preguntar si se siguen usando. */
    val leaksEnabled: Boolean = true,
    /** Los lunes, proponer pasar las tareas de los días a tope a los más tranquilos. */
    val replanEnabled: Boolean = true,
    /** Preguntar cómo va algo grande que se acerca (un evento con varias subtareas). */
    val followUpsEnabled: Boolean = true,
    /**
     * Entender el chat con la IA del propio móvil (Gemini Nano, solo en algunos móviles; nada sale
     * del móvil). Apagado de fábrica: hay que descargar el modelo.
     */
    val onDeviceAiEnabled: Boolean = false,
    /** Que el asistente diga la frase del día cada mañana en el chat. */
    val dailyQuoteEnabled: Boolean = true,
    /** Mostrar en Inicio el balance del mes y si algún presupuesto va justo. Apagado de fábrica: es dinero. */
    val homeSavingsEnabled: Boolean = false,
    /**
     * Día del mes en que se cobra la nómina (1–31; en los meses más cortos, el último día). Null:
     * sin nómina (aún no trabaja, autónomo…), y el asistente no dice nada. Es lo de fábrica.
     */
    val paydayDay: Int? = null
)

/**
 * Qué tarjetas se ven en Inicio (la frase del día y los ahorros están en [AssistantSettings] porque
 * llegaron antes; Ajustes > Inicio las muestra todas juntas).
 */
data class HomeSettings(
    /** "Lo próximo": el evento en curso, el siguiente y cómo van las tareas de hoy. */
    val showNextUp: Boolean = true,
    /** Los huecos libres entre eventos, con "+" para llenarlos. */
    val showFreeGaps: Boolean = true,
    /** La racha de días con todas las tareas hechas. */
    val showStreak: Boolean = true,
    /** Las últimas notas de la libreta, al final. */
    val showNotes: Boolean = true,
    /** Las tareas de días anteriores sin hacer, con "Pasar a hoy". */
    val showOverdue: Boolean = true,
    /** Los entrenos de la semana y la racha de semanas seguidas entrenando. */
    val showWorkouts: Boolean = true,
    /** Las estadísticas de organización, dinero y deporte, al final de Inicio. */
    val showStats: Boolean = true
)

/** Ajustes de la app que afectan a la lógica (el tema es solo de la interfaz y va aparte). */
data class AppSettings(
    val digest: DigestSettings = DigestSettings(),
    val assistant: AssistantSettings = AssistantSettings(),
    val home: HomeSettings = HomeSettings(),
    val modules: AppModules = AppModules(),
    /** Si ya pasó (o se saltó) la guía de inicio; se puede repetir desde Ajustes. */
    val onboardingCompleted: Boolean = false
) {
    /**
     * Los ajustes tal y como se aplican: un módulo apagado apaga todo lo suyo (avisos del
     * asistente, filas de Inicio) sin tocar lo guardado, así que al volver a encenderlo todo
     * queda como estaba. Úsalo para *decidir qué se ve*; para editar ajustes, los de verdad.
     */
    fun applyModules(): AppSettings = copy(
        assistant = assistant.copy(
            budgetAlertsEnabled = assistant.budgetAlertsEnabled && modules.savings,
            leaksEnabled = assistant.leaksEnabled && modules.savings,
            homeSavingsEnabled = assistant.homeSavingsEnabled && modules.savings,
            workoutsEnabled = assistant.workoutsEnabled && modules.workouts
        ),
        home = home.copy(showWorkouts = home.showWorkouts && modules.workouts)
    )
}

/**
 * Partes de la app que se pueden apagar enteras (la guía de inicio pregunta "¿Qué quieres usar?").
 * Tareas, calendario, notas y asistente son el núcleo y no se apagan. Apagar un módulo nunca borra
 * sus datos: solo desaparece de la vista (pestaña, filas de Inicio, "+", mensajes del asistente).
 * El resumen del correo no está aquí: tiene su propio interruptor y su aviso de privacidad.
 */
data class AppModules(
    /** Ahorros: pestaña, movimientos, presupuestos, nómina y todo lo que el asistente dice de dinero. */
    val savings: Boolean = true,
    /** Entrenos: rutinas, "Empezar entreno", la fila de Inicio y los ánimos del asistente. */
    val workouts: Boolean = true
)

class InvalidPaydayException :
    IllegalArgumentException("El día de la nómina tiene que estar entre el 1 y el 31")

class InvalidDigestTimesException :
    IllegalArgumentException("El resumen de la mañana tiene que ser antes que el de la noche")
