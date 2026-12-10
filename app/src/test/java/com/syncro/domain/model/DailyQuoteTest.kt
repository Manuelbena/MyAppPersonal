package com.syncro.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

class DailyQuoteTest {

    private val quotes = (1..10).map { Quote("Frase $it", "Autor $it") }

    @Test
    fun `es la misma durante todo el dia`() {
        val date = LocalDate.of(2026, 9, 26)
        assertEquals(dailyQuote(date, quotes), dailyQuote(date, quotes))
    }

    @Test
    fun `cambia de un dia al siguiente`() {
        assertNotEquals(dailyQuote(LocalDate.of(2026, 9, 26), quotes), dailyQuote(LocalDate.of(2026, 9, 27), quotes))
    }

    @Test
    fun `el ultimo dia de un año bisiesto no se sale de la lista`() {
        // Valor límite: dayOfYear = 366 solo existe en años bisiestos
        dailyQuote(LocalDate.of(2028, 12, 31), quotes)
    }
}
