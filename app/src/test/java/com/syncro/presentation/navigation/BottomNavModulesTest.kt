package com.syncro.presentation.navigation

import com.syncro.domain.model.AppModules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomNavModulesTest {

    @Test
    fun `sin Ahorros la barra inferior no tiene su pestana`() {
        assertEquals(
            listOf(AppScreen.Home, AppScreen.Calendar, AppScreen.Assistant),
            bottomNavItemsFor(AppModules(savings = false))
        )
        assertTrue(AppScreen.Savings in bottomNavItemsFor(AppModules()))
    }
}
