package com.syncro.presentation.home.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import com.syncro.domain.model.DayTaskCount
import com.syncro.domain.model.HomeStats
import com.syncro.domain.model.OrganizationStats
import com.syncro.domain.model.SportStats
import com.syncro.domain.model.MonthWorkouts
import com.syncro.domain.model.CategoryHours
import com.syncro.domain.model.ArgbColor
import java.time.YearMonth
import com.syncro.testutil.DAY
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeStatsSectionTest {

    @get:Rule
    val compose = createComposeRule()

    // En una columna con scroll, como en Inicio (el panel no cabe entero en la pantalla de Robolectric)
    private fun showScrollable(stats: HomeStats) = compose.setContent {
        Column(Modifier.verticalScroll(rememberScrollState())) { HomeStatsSection(stats) }
    }

    private val monday = DAY.minusDays(5)
    private val organization = OrganizationStats(
        today = DAY,
        days = (0L..6L).map { DayTaskCount(monday.plusDays(it), if (it == 5L) 2 else 0, if (it == 5L) 3 else 0) },
        tasksDone = 2, tasksTotal = 3, completionPercent = 66, lastWeekPercent = 50,
        streakDays = 4, busyMinutes = 90, eventCount = 2,
        hoursByCategory = listOf(
            CategoryHours("Trabajo", ArgbColor(0xFF6366F1), 60, 67),
            CategoryHours("Ocio", ArgbColor(0xFFF59E0B), 30, 33)
        )
    )
    private val sport = SportStats(
        months = (5L downTo 0L).map { MonthWorkouts(YearMonth.from(DAY).minusMonths(it), done = 4, planned = 5) },
        doneThisMonth = 4, doneLastMonthToDate = 2, completionPercent = 80, streakWeeks = 5, monthlyAverage = 4.0
    )

    @Test
    fun `enseña organizacion primero, compara con la semana pasada y se cambia a deporte`() {
        compose.setContent { HomeStatsSection(HomeStats(organization, money = null, sport = sport)) }

        compose.onNodeWithText("66 %").assertExists()
        compose.onNodeWithText("16 puntos más que la semana pasada (50 %)").assertExists()
        // Sin Ahorros no hay pestaña de dinero
        compose.onNodeWithText("Dinero").assertDoesNotExist()

        compose.onNodeWithText("Deporte").performClick()
        compose.onNodeWithText("80 %").assertExists()
        compose.onNodeWithText("2 entrenos más que el mes pasado a estas alturas").assertExists()
        compose.onNodeWithText("de 5 apuntados").assertExists()
    }

    @Test
    fun `tocar una columna enseña su detalle`() {
        showScrollable(HomeStats(organization, null, null))

        compose.onNodeWithContentDescription("Sábado: 2 de 3 tareas hechas").performScrollTo().performClick()

        compose.onNodeWithText("Sábado: 2 de 3 tareas hechas").assertExists()
    }

    @Test
    fun `el circulo de horas tiene leyenda y al tocar una categoria la pone en el centro`() {
        showScrollable(HomeStats(organization, null, null))

        compose.onNodeWithText("30 min · 33 %").assertExists()
        compose.onNodeWithText("30 min").assertDoesNotExist()
        compose.onNodeWithText("Ocio").performClick()

        compose.onNodeWithText("30 min").assertExists()
    }
}
