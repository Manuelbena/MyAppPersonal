package com.syncro.domain.model

import com.syncro.data.local.decodeGuests
import com.syncro.data.local.encodeGuests
import com.syncro.testutil.anEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plan de pruebas de los eventos compartidos (EventGuests.kt y su formato en Room)
 *
 * Riesgos: perder la respuesta de un invitado al editar, invitar dos veces al mismo correo, dejar
 * pasar un correo que Google rechazará, que uno invitado pueda cambiar la lista (se quitaría a sí
 * mismo) y que el texto guardado no se lea igual.
 */
class EventGuestsTest {

    private val laura = EventGuest("laura@gmail.com", "Laura", GuestResponse.ACCEPTED)

    @Test
    fun `un correo se valida sin espacios ni mayusculas`() {
        assertTrue(isValidGuestEmail(" Laura@Gmail.com "))
        assertFalse(isValidGuestEmail("laura"))
        assertFalse(isValidGuestEmail("laura@gmail"))
        assertFalse(isValidGuestEmail("la ura@gmail.com"))
    }

    @Test
    fun `sin nombre se muestra la parte del correo antes de la arroba`() {
        assertEquals("laura.g", EventGuest("laura.g@gmail.com").displayName)
        assertEquals("Laura", laura.displayName)
    }

    @Test
    fun `al unir los invitados se conserva quien estaba y los nuevos quedan pendientes`() {
        val merged = mergeGuests(listOf(laura), listOf("LAURA@gmail.com", "ana@mail.es", "ana@mail.es", " "))

        assertEquals(listOf(laura, EventGuest("ana@mail.es")), merged)
    }

    @Test
    fun `quitar a alguien de la lista lo quita`() {
        assertEquals(emptyList<EventGuest>(), mergeGuests(listOf(laura), emptyList()))
    }

    @Test
    fun `solo quien organiza puede cambiar los invitados`() {
        assertTrue(anEvent().copy(guests = listOf(laura)).canEditGuests)
        val invited = anEvent().copy(guests = listOf(EventGuest("jefa@empresa.com", isOrganizer = true)))
        assertFalse(invited.canEditGuests)
        assertEquals("jefa@empresa.com", invited.organizer?.email)
    }

    @Test
    fun `los mas frecuentes van primero, sin organizadores y contando una vez por evento`() {
        val ana = EventGuest("ana@mail.es")
        val boss = EventGuest("jefa@empresa.com", isOrganizer = true)
        val lists = listOf(listOf(ana), listOf(laura, ana), listOf(laura, laura), listOf(boss), listOf(laura))

        assertEquals(listOf("laura@gmail.com", "ana@mail.es"), frequentGuestEmails(lists))
        assertEquals(listOf("laura@gmail.com"), frequentGuestEmails(lists, limit = 1))
    }

    @Test
    fun `los invitados guardados se leen igual`() {
        val guests = listOf(laura, EventGuest("jefa@empresa.com", null, GuestResponse.MAYBE, isOrganizer = true))

        assertEquals(guests, decodeGuests(encodeGuests(guests)))
        assertEquals("", encodeGuests(emptyList()))
        assertEquals(emptyList<EventGuest>(), decodeGuests(""))
    }

    @Test
    fun `una respuesta desconocida se lee como pendiente`() {
        val stored = encodeGuests(listOf(laura)).replace("ACCEPTED", "OTRA")

        assertEquals(GuestResponse.PENDING, decodeGuests(stored).single().response)
    }
}
