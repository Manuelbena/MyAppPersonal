package com.syncro.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Módulos (Ajustes > Qué usas).
 *
 * Responsabilidades: un módulo apagado apaga todo lo suyo (avisos del asistente, filas de Inicio,
 * su pestaña) y deja el resto igual.
 * Riesgos: que apagar un módulo pise lo que la persona tenía elegido dentro de él (al volver a
 * encenderlo todo debe estar como lo dejó) o que apague algo de otro módulo.
 */
class AppModulesTest {

    private val everythingOn = AppSettings(
        assistant = AssistantSettings(homeSavingsEnabled = true, paydayDay = 27),
        home = HomeSettings()
    )

    @Test
    fun `con todo encendido los ajustes se aplican tal cual`() {
        assertEquals(everythingOn, everythingOn.applyModules())
    }

    @Test
    fun `sin Ahorros se apagan sus avisos y su fila de Inicio, y nada mas`() {
        val applied = everythingOn.copy(modules = AppModules(savings = false)).applyModules()

        assertFalse(applied.assistant.budgetAlertsEnabled)
        assertFalse(applied.assistant.leaksEnabled)
        assertFalse(applied.assistant.homeSavingsEnabled)
        // Lo de otros módulos y del núcleo, igual
        assertTrue(applied.assistant.workoutsEnabled)
        assertTrue(applied.home.showWorkouts)
        assertTrue(applied.assistant.focusEnabled)
        assertTrue(applied.assistant.dayLoadEnabled)
    }

    @Test
    fun `sin Entrenos se apagan sus avisos y su fila de Inicio`() {
        val applied = everythingOn.copy(modules = AppModules(workouts = false)).applyModules()

        assertFalse(applied.assistant.workoutsEnabled)
        assertFalse(applied.home.showWorkouts)
        assertTrue(applied.assistant.budgetAlertsEnabled)
        assertTrue(applied.assistant.homeSavingsEnabled)
    }

    @Test
    fun `apagar y volver a encender un modulo deja lo elegido como estaba`() {
        val off = everythingOn.copy(modules = AppModules(savings = false, workouts = false))

        // Lo guardado no cambia: applyModules solo decide lo que se ve
        off.applyModules()
        val backOn = off.copy(modules = AppModules())

        assertEquals(everythingOn, backOn.applyModules())
        assertEquals(27, off.assistant.paydayDay)
    }

}
