package com.syncro.maildigest.domain.model

import com.syncro.maildigest.aMail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [classifyMail]: reglas de palabras clave y remitentes.
 * Riesgos: que un correo que pide acción acabe en "ignorar" (lo peor), que las promos de un banco
 * cuenten como importantes y que una marca de una palabra pase por persona.
 */
class MailClassifierTest {

    private fun category(sender: String, subject: String, snippet: String? = null) =
        classifyMail(aMail(sender = sender, subject = subject, snippet = snippet))

    @Test
    fun `lo que pide accion es importante aunque parezca promo`() {
        assertEquals(MailCategory.IMPORTANT, category("Iberdrola", "Tu factura de noviembre ya está disponible"))
        assertEquals(MailCategory.IMPORTANT, category("Sede Electrónica", "Tienes una notificación electrónica"))
        assertEquals(MailCategory.IMPORTANT, category("Renfe", "Confirmación de tu reserva", "Billete Madrid - Córdoba"))
        assertEquals(MailCategory.IMPORTANT, category("Recursos Humanos", "Entrevista el lunes a las 10:00"))
        assertEquals(MailCategory.IMPORTANT, category("Iberia", "Tu tarjeta de embarque"))
    }

    @Test
    fun `sin tildes ni mayusculas tambien cuenta`() {
        assertEquals(MailCategory.IMPORTANT, category("AYUNTAMIENTO DE LUCENA", "CITA PREVIA CONFIRMADA"))
    }

    @Test
    fun `bancos y administracion son importantes`() {
        assertEquals(MailCategory.IMPORTANT, category("BBVA", "Movimiento en tu cuenta"))
        assertEquals(MailCategory.IMPORTANT, category("Agencia Tributaria", "Información sobre tu declaración"))
    }

    @Test
    fun `una promo del banco se ignora`() {
        assertEquals(MailCategory.IGNORE, category("Santander", "Solo hoy: 20% de descuento en tu seguro"))
    }

    @Test
    fun `newsletters y promociones se ignoran`() {
        assertEquals(MailCategory.IGNORE, category("Zara", "Rebajas: hasta un 50%"))
        assertEquals(MailCategory.IGNORE, category("The Verge Newsletter", "Lo mejor de la semana"))
        assertEquals(MailCategory.IGNORE, category("Udemy", "Black Friday en todos los cursos"))
    }

    @Test
    fun `pedidos, envios y recibos son para saber`() {
        assertEquals(MailCategory.TO_KNOW, category("Amazon.es", "Tu pedido ha sido enviado"))
        assertEquals(MailCategory.TO_KNOW, category("Correos", "Tu paquete está en reparto"))
        assertEquals(MailCategory.TO_KNOW, category("Glovo", "Tu recibo"))
    }

    @Test
    fun `una persona real es importante`() {
        assertEquals(MailCategory.IMPORTANT, category("Ana García", "Lo de mañana"))
        assertEquals(MailCategory.IMPORTANT, category("María de la Fuente", "Fotos"))
        assertEquals(MailCategory.IMPORTANT, category("Ana, Luis", "Re: plan del finde"))
    }

    @Test
    fun `una persona que dice ganas no es una promo`() {
        assertEquals(MailCategory.IMPORTANT, category("Ana García", "Tengo ganas de verte"))
    }

    @Test
    fun `una empresa desconocida sin palabras clave es para saber`() {
        assertEquals(MailCategory.TO_KNOW, category("Duolingo", "Tu resumen semanal"))
        assertEquals(MailCategory.TO_KNOW, category("Equipo de Notion", "Cambios en tu espacio de trabajo"))
    }

    @Test
    fun `que parece una persona`() {
        assertTrue(looksLikePerson("José Luis Pérez"))
        assertFalse(looksLikePerson("Duolingo"))
        assertFalse(looksLikePerson("Amazon.es"))
        assertFalse(looksLikePerson("Equipo de Notion"))
        assertFalse(looksLikePerson("Soporte Técnico"))
        assertFalse(looksLikePerson("Pedido 12345"))
        assertFalse(looksLikePerson(UNKNOWN_SENDER))
    }
}
