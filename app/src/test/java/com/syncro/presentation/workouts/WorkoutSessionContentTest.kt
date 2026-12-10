package com.syncro.presentation.workouts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.syncro.domain.model.DEFAULT_REST_SECONDS
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.exerciseKey
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
class WorkoutSessionContentTest {

    @get:Rule
    val compose = createComposeRule()

    private var session by mutableStateOf(
        WorkoutSession(
            id = "s",
            name = "Empuje",
            routineId = null,
            eventId = null,
            startedAt = LocalDateTime.now(),
            exercises = listOf(WorkoutExercise("e", "Press banca", listOf(WorkoutSet(), WorkoutSet(62_500, 8))))
        )
    )

    private val restsStarted = mutableListOf<Int>()

    private fun show(previous: Map<String, List<WorkoutSet>> = emptyMap(), routine: WorkoutRoutine? = null) {
        compose.setContent {
            WorkoutSessionContent(
                session = session,
                previous = previous,
                routine = routine,
                onBack = {},
                onEdit = { transform -> session = transform(session) },
                onAddExercises = {},
                onFinish = {},
                onDiscard = {},
                onStartRest = { restsStarted += it }
            )
        }
    }

    @Test
    fun `cada ejercicio enseña sus series numeradas con lo de la ultima vez`() {
        show(previous = mapOf(exerciseKey("Press banca") to listOf(WorkoutSet(60_000, 8, done = true))))

        compose.onNodeWithText("Press banca").assertIsDisplayed()
        compose.onNodeWithText("SERIE").assertIsDisplayed()
        compose.onNodeWithText("ANTERIOR").assertIsDisplayed()
        compose.onNodeWithContentDescription("Serie 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Serie 2").assertIsDisplayed()
        compose.onNodeWithText("60 kg × 8").assertIsDisplayed()
        compose.onNodeWithText("62,5").assertIsDisplayed()
    }

    @Test
    fun `marcar una serie sin escribir nada toma lo de la ultima vez`() {
        show(previous = mapOf(exerciseKey("Press banca") to listOf(WorkoutSet(60_000, 8, done = true))))

        compose.onNodeWithContentDescription("Marcar serie 1").performClick()

        assertEquals(WorkoutSet(60_000, 8, done = true), session.exercises.single().sets[0])
        compose.onNodeWithContentDescription("Serie 1 hecha").assertIsDisplayed()
    }

    @Test
    fun `los kg admiten coma y se guardan en gramos`() {
        show()

        compose.onNodeWithText("62,5").performTextReplacement("70,25")

        assertEquals(70_250, session.exercises.single().sets[1].weightGrams)
    }

    @Test
    fun `añadir serie copia la ultima`() {
        show()

        compose.onNodeWithText("Añadir serie").performClick()

        assertEquals(WorkoutSet(62_500, 8), session.exercises.single().sets.last())
        compose.onNodeWithContentDescription("Serie 3").assertIsDisplayed()
    }

    @Test
    fun `marcar una serie arranca el descanso del ejercicio, y la ultima ninguno`() {
        show()

        compose.onNodeWithContentDescription("Marcar serie 1").performClick()
        compose.onNodeWithContentDescription("Marcar serie 2").performClick()

        // Tras la última serie del entreno, 0: no hay descanso que esperar
        assertEquals(listOf(DEFAULT_REST_SECONDS, 0), restsStarted)
    }

    @Test
    fun `la cinta pide minutos y km en vez de kg y repeticiones`() {
        session = session.copy(exercises = listOf(WorkoutExercise("c", "Cinta", listOf(WorkoutSet()))))
        show(previous = mapOf(exerciseKey("Cinta") to listOf(WorkoutSet(seconds = 1800, meters = 5000, done = true))))

        compose.onNodeWithText("MIN").assertIsDisplayed()
        compose.onNodeWithText("KM").assertIsDisplayed()
        compose.onNodeWithText("30 min · 5 km").assertIsDisplayed()

        compose.onNodeWithText("30").performTextReplacement("25")
        compose.onNodeWithText("5").performTextReplacement("4,2")

        assertEquals(WorkoutSet(seconds = 1500, meters = 4200), session.exercises.single().sets.single())
    }

    @Test
    fun `marcar la cinta sin escribir nada toma el tiempo y los km de la ultima vez`() {
        session = session.copy(exercises = listOf(WorkoutExercise("c", "Cinta", listOf(WorkoutSet()))))
        show(previous = mapOf(exerciseKey("Cinta") to listOf(WorkoutSet(seconds = 1800, meters = 5000, done = true))))

        compose.onNodeWithContentDescription("Marcar serie 1").performClick()

        assertEquals(WorkoutSet(seconds = 1800, meters = 5000, done = true), session.exercises.single().sets.single())
    }
}
