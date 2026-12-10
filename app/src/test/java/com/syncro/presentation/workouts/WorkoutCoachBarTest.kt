package com.syncro.presentation.workouts

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.WorkoutCoach
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/** La barra del coach que sale en toda la app con un entreno en curso. */
@RunWith(RobolectricTestRunner::class)
class WorkoutCoachBarTest {

    @get:Rule
    val compose = createComposeRule()

    private val session = WorkoutSession(
        id = "s",
        name = "Empuje",
        routineId = null,
        eventId = null,
        startedAt = LocalDateTime.now(),
        exercises = listOf(
            WorkoutExercise("e1", "Press banca", listOf(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8))),
            WorkoutExercise("e2", "Fondos", listOf(WorkoutSet(null, 12)))
        )
    )

    private val calls = mutableListOf<String>()

    private fun show(coach: WorkoutCoach) {
        compose.setContent {
            WorkoutCoachBar(
                coach = coach,
                onCompleteSet = { calls += "hecha" },
                onAdjustRest = { calls += "rest$it" },
                onSkipRest = { calls += "saltar" },
                onOpenWorkout = { calls += "abrir" }
            )
        }
    }

    @Test
    fun `sin descanso dice que serie toca y Hecha la marca`() {
        show(WorkoutCoach(session, emptyMap(), rest = null))

        compose.onNodeWithText("TE TOCA").assertIsDisplayed()
        compose.onNodeWithText("Press banca · 2/2").assertIsDisplayed()
        compose.onNodeWithText("60 kg × 8").assertIsDisplayed()
        compose.onNodeWithText("Hecha").performClick()

        assertEquals(listOf("hecha"), calls)
    }

    @Test
    fun `descansando dice lo que viene y se puede saltar`() {
        val rest = RestTimer("s", Instant.now().plusSeconds(80), Duration.ofSeconds(90))
        show(WorkoutCoach(session, emptyMap(), rest))

        compose.onNodeWithText("DESCANSO").assertIsDisplayed()
        compose.onNodeWithText("Luego: Press banca · 2/2").assertIsDisplayed()
        compose.onNodeWithText("Saltar").performClick()

        assertEquals(listOf("saltar"), calls)
    }

    @Test
    fun `tocar la barra abre la hoja del coach con la serie en grande`() {
        show(WorkoutCoach(session, emptyMap(), rest = null))

        compose.onNodeWithText("TE TOCA").performClick()

        compose.onNodeWithText("Serie 2 de 2").assertIsDisplayed()
        compose.onNodeWithText("Serie hecha").performClick()
        assertEquals(listOf("hecha"), calls)
    }

    @Test
    fun `con todo hecho ofrece terminar`() {
        val done = session.copy(exercises = session.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = true) }) })
        show(WorkoutCoach(done, emptyMap(), rest = null))

        compose.onNodeWithText("ENTRENO HECHO").assertIsDisplayed()
        compose.onNodeWithText("Terminar").performClick()

        assertEquals(listOf("abrir"), calls)
    }
}
