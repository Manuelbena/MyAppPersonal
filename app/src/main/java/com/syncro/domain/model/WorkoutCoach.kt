package com.syncro.domain.model

import java.time.Duration
import java.time.Instant

/*
 * El coach del entreno en curso: qué serie toca ahora, el descanso que está corriendo y qué viene
 * después, con una frase corta como la diría un entrenador. Se enseña en toda la app (Inicio,
 * Calendario…) mientras haya un entreno en curso, así nunca hay que buscar dónde se iba.
 */

/**
 * El descanso del entreno [sessionId]: termina en [endsAt] y duraba [total] (para la barra). Se
 * guarda fuera de la pantalla, así sigue contando aunque se cambie de pantalla o se cierre la app.
 */
data class RestTimer(val sessionId: String, val endsAt: Instant, val total: Duration) {
    fun remaining(now: Instant): Duration = Duration.between(now, endsAt).coerceAtLeast(Duration.ZERO)
    fun isRunning(now: Instant): Boolean = now.isBefore(endsAt)
    /** Lo que queda, de 1 (recién empezado) a 0 (terminado). */
    fun progress(now: Instant): Float =
        if (total.isZero || total.isNegative) 0f
        else (remaining(now).toMillis().toFloat() / total.toMillis()).coerceIn(0f, 1f)
}

/** Lo que hay que saber del entreno en curso para el coach: el entreno, lo de la última vez y el descanso. */
data class WorkoutCoach(
    val session: WorkoutSession,
    val previous: Map<String, List<WorkoutSet>>,
    /** Solo el de este entreno (uno de un entreno anterior no cuenta). */
    val rest: RestTimer?
) {
    fun step(now: Instant): CoachStep = coachStep(session, previous, rest, now)
}

/** Una serie concreta del entreno: el ejercicio [exerciseIndex] y su serie [setIndex]. */
data class SetRef(val exerciseIndex: Int, val setIndex: Int)

/**
 * Una serie por hacer, como la cuenta el coach: "Press banca · Serie 2 de 4 · 60 kg × 8". Los kg y
 * las repeticiones son los apuntados o, si no hay, los de la última vez (lo que vale al marcarla).
 */
data class CoachSet(
    val ref: SetRef,
    val exerciseName: String,
    val setNumber: Int,
    val setCount: Int,
    val weightGrams: Int?,
    val reps: Int?,
    /** Lo que hizo en esta serie la última vez, si lo hizo. */
    val lastTime: WorkoutSet?,
    /** Ninguna serie de este ejercicio hecha aún: es un cambio de ejercicio. */
    val startsExercise: Boolean,
    /** No queda ninguna otra serie de este ejercicio después de esta. */
    val lastOfExercise: Boolean,
    /** Cardio (cinta, bici…): tiempo y distancia en vez de kg y repeticiones. */
    val seconds: Int? = null,
    val meters: Int? = null,
    val isCardio: Boolean = false
) {
    /** "60 kg × 8", "60 kg", "× 8", "30 min · 5 km" o vacío. */
    val target: String get() = WorkoutSet(weightGrams, reps, seconds = seconds, meters = meters).targetText()
}

/** Lo que el coach enseña ahora. */
sealed interface CoachStep {
    /** Sin ejercicios: hay que añadir el primero. */
    data object NoExercises : CoachStep

    /** Toca hacer [current]; [after] es la que viene detrás (null si es la última). */
    data class Work(val current: CoachSet, val after: CoachSet?) : CoachStep

    /** Descansando hasta [timer]; [next] es lo que toca al acabar (null si ya está todo hecho). */
    data class Rest(val timer: RestTimer, val next: CoachSet?) : CoachStep

    /** Todas las series hechas: queda terminar el entreno. */
    data object AllDone : CoachStep
}

/** "60 kg × 8", "60 kg", "× 8" o "" (sin nada apuntado). */
fun setTargetText(weightGrams: Int?, reps: Int?): String = WorkoutSet(weightGrams, reps).targetText()

/** Las series sin hacer, en el orden en que se hacen: ejercicio a ejercicio, serie a serie. */
fun WorkoutSession.pendingSets(): List<SetRef> =
    exercises.flatMapIndexed { e, exercise ->
        if (exercise.name.isBlank()) emptyList()
        else exercise.sets.indices.filter { !exercise.sets[it].done }.map { SetRef(e, it) }
    }

/** La próxima serie por hacer, o null si no queda ninguna. */
fun WorkoutSession.nextPendingSet(): SetRef? = pendingSets().firstOrNull()

/** Lo que toca ahora según el entreno y el descanso a la hora [now]. */
fun coachStep(session: WorkoutSession, previous: Map<String, List<WorkoutSet>>, rest: RestTimer?, now: Instant): CoachStep {
    if (session.exercises.none { it.name.isNotBlank() }) return CoachStep.NoExercises
    val pending = session.pendingSets()
    val next = pending.getOrNull(0)?.let { session.coachSet(it, previous) }
    val running = rest?.takeIf { it.sessionId == session.id && it.isRunning(now) }
    return when {
        running != null -> CoachStep.Rest(running, next)
        next == null -> CoachStep.AllDone
        else -> CoachStep.Work(next, pending.getOrNull(1)?.let { session.coachSet(it, previous) })
    }
}

private fun WorkoutSession.coachSet(ref: SetRef, previous: Map<String, List<WorkoutSet>>): CoachSet {
    val exercise = exercises[ref.exerciseIndex]
    val set = exercise.sets[ref.setIndex]
    val last = previous[exerciseKey(exercise.name)]?.getOrNull(ref.setIndex)
    return CoachSet(
        ref = ref,
        exerciseName = exercise.name,
        setNumber = ref.setIndex + 1,
        setCount = exercise.sets.size,
        weightGrams = set.weightGrams ?: last?.weightGrams,
        reps = set.reps ?: last?.reps,
        seconds = set.seconds ?: last?.seconds,
        meters = set.meters ?: last?.meters,
        isCardio = isCardioExercise(exercise.name),
        lastTime = last,
        startsExercise = exercise.sets.none { it.done },
        lastOfExercise = exercise.sets.withIndex().none { (i, s) -> i > ref.setIndex && !s.done }
    )
}

/** Los últimos segundos del descanso, en los que el coach avisa de que se prepare. */
val REST_GET_READY: Duration = Duration.ofSeconds(10)

/**
 * La frase del coach para [step], corta y concreta: qué hacer ahora y, al descansar, qué viene. Las
 * frases son fijas (no al azar) para que no bailen cada segundo que se repinta.
 */
fun coachTip(step: CoachStep, session: WorkoutSession, now: Instant): String = when (step) {
    CoachStep.NoExercises -> "Añade el primer ejercicio y empezamos."
    CoachStep.AllDone -> "¡Todo hecho! 🏆 Termina el entreno para guardarlo."
    is CoachStep.Rest -> {
        val next = step.next
        when {
            next == null -> "Respira, era la última. Cuando quieras, termina el entreno."
            step.timer.remaining(now) <= REST_GET_READY -> "Prepárate, que vamos. 🔔"
            next.startsExercise -> "Descansa. Después cambias a ${next.exerciseName}: ve preparándolo."
            next.lastOfExercise -> "Descansa y bebe agua. Queda la última de ${next.exerciseName}."
            else -> "Descansa y bebe agua. Luego, serie ${next.setNumber} de ${next.exerciseName}."
        }
    }
    is CoachStep.Work -> {
        val set = step.current
        val last = set.lastTime
        when {
            session.doneSetCount == 0 -> "¡Vamos! Calienta bien y empieza con ${set.exerciseName}."
            step.after == null -> "Última serie del entreno. ¡Dalo todo! 💪"
            set.startsExercise -> "Cambio de ejercicio: ${set.exerciseName}. Primera serie con buena técnica."
            set.isCardio && last != null && last.targetText().isNotBlank() && last.seconds == set.seconds && last.meters == set.meters ->
                "La última vez: ${last.targetText()}. ¿Un poco más de ritmo?"
            !set.isCardio && last?.reps != null && last.weightGrams == set.weightGrams && last.reps == set.reps ->
                "La última vez: ${last.targetText()}. ¿Una repetición más?"
            set.lastOfExercise -> "Última de ${set.exerciseName}. Aprieta."
            set.isCardio -> "Ritmo cómodo: que puedas hablar sin ahogarte."
            else -> "Controla la bajada y respira en cada repetición."
        }
    }
}

/** "Press banca · Serie 2 de 4 · 60 kg × 8": la serie entera en una línea. */
val CoachSet.summary: String
    get() = listOf(exerciseName, "Serie $setNumber de $setCount", target).filter { it.isNotBlank() }.joinToString(" · ")

/** El aviso de fin de descanso (con el móvil bloqueado o la app en segundo plano). */
data class RestEndedMessage(val title: String, val text: String)

/**
 * Lo que dice el aviso al acabar el descanso: la serie que toca y la frase del coach; si ya no
 * queda ninguna, que termine el entreno. Null sin ejercicios (no hay nada que contar).
 */
fun restEndedMessage(session: WorkoutSession, previous: Map<String, List<WorkoutSet>>): RestEndedMessage? =
    when (val step = coachStep(session, previous, rest = null, now = Instant.EPOCH)) {
        is CoachStep.Work -> RestEndedMessage(
            title = "⏱️ ¡Se acabó el descanso!",
            text = "Te toca: ${step.current.summary}\n${coachTip(step, session, Instant.EPOCH)}"
        )
        CoachStep.AllDone -> RestEndedMessage(
            title = "⏱️ Descanso terminado",
            text = "Ya has hecho todas las series. Termina el entreno para guardarlo. 🏆"
        )
        is CoachStep.Rest, CoachStep.NoExercises -> null
    }
