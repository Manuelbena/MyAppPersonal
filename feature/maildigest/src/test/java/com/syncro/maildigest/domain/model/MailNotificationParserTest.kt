package com.syncro.maildigest.domain.model

import com.syncro.maildigest.aSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [parseMailNotification] convierte un aviso en correos.
 * Riesgos: leer avisos de apps que no son de correo, contar dos veces el mismo correo (aviso suelto
 * + línea del resumen del grupo), confundir remitente y asunto en InboxStyle, y guardar avisos que
 * no son correos ("Sincronizando…", "3 mensajes nuevos").
 */
class MailNotificationParserTest {

    private val gmailOnly = setOf(MailApp.GMAIL)

    @Test
    fun `un correo suelto da remitente, asunto y fragmento sin repetir el asunto`() {
        val mails = parseMailNotification(
            aSnapshot(
                title = "Ana García",
                text = "Cena del sábado",
                bigText = "Cena del sábado\n¿Te viene bien a las 21:00? Llevo el postre"
            ),
            gmailOnly,
            hasActiveChildren = false
        )

        val mail = mails.single()
        assertEquals("Ana García", mail.sender)
        assertEquals("Cena del sábado", mail.subject)
        assertEquals("¿Te viene bien a las 21:00? Llevo el postre", mail.snippet)
        assertEquals(MailApp.GMAIL, mail.app)
    }

    @Test
    fun `sin texto desplegado no hay fragmento`() {
        val mail = parseMailNotification(aSnapshot(text = "Factura de noviembre", bigText = null), gmailOnly, false).single()
        assertEquals("Factura de noviembre", mail.subject)
        assertNull(mail.snippet)
    }

    @Test
    fun `los avisos de otras apps o de apps de correo no activadas se ignoran`() {
        assertTrue(parseMailNotification(aSnapshot(packageName = "com.whatsapp"), gmailOnly, false).isEmpty())
        assertTrue(
            parseMailNotification(aSnapshot(packageName = MailApp.OUTLOOK.packageName), gmailOnly, false).isEmpty()
        )
        assertEquals(
            1,
            parseMailNotification(aSnapshot(packageName = MailApp.OUTLOOK.packageName), setOf(MailApp.OUTLOOK), false).size
        )
    }

    @Test
    fun `un aviso en curso no es un correo`() {
        assertTrue(parseMailNotification(aSnapshot(title = "Sincronizando…", isOngoing = true), gmailOnly, false).isEmpty())
    }

    @Test
    fun `InboxStyle agrupado da un correo por linea con el remitente en negrita`() {
        val snapshot = aSnapshot(
            title = "3 mensajes nuevos",
            text = "Ana García, BBVA, Amazon.es",
            isGroupSummary = true,
            lines = listOf(
                NotificationLine(lead = "Ana García", text = "Ana García  Cena del sábado"),
                NotificationLine(lead = "BBVA", text = "BBVA Tu recibo de luz"),
                NotificationLine(lead = "Amazon.es", text = "Amazon.es Tu pedido ha sido enviado")
            )
        )

        val mails = parseMailNotification(snapshot, gmailOnly, hasActiveChildren = false)

        assertEquals(listOf("Ana García", "BBVA", "Amazon.es"), mails.map { it.sender })
        assertEquals(listOf("Cena del sábado", "Tu recibo de luz", "Tu pedido ha sido enviado"), mails.map { it.subject })
    }

    @Test
    fun `InboxStyle sin negrita separa por dos espacios o dos puntos`() {
        val snapshot = aSnapshot(
            isGroupSummary = true,
            lines = listOf(
                NotificationLine(lead = null, text = "Luis Pérez  Informe trimestral"),
                NotificationLine(lead = null, text = "Correos: Tu envío está en reparto"),
                NotificationLine(lead = null, text = "Asunto sin remitente")
            )
        )

        val mails = parseMailNotification(snapshot, gmailOnly, hasActiveChildren = false)

        assertEquals(listOf("Luis Pérez", "Correos", UNKNOWN_SENDER), mails.map { it.sender })
        assertEquals("Asunto sin remitente", mails.last().subject)
    }

    @Test
    fun `el resumen de grupo se ignora si sus correos ya estan como avisos sueltos`() {
        val summary = aSnapshot(
            isGroupSummary = true,
            lines = listOf(NotificationLine("Ana García", "Ana García Cena del sábado"))
        )
        assertTrue(parseMailNotification(summary, gmailOnly, hasActiveChildren = true).isEmpty())
    }

    @Test
    fun `un resumen de grupo sin lineas no dice que correos son`() {
        val summary = aSnapshot(title = "3 mensajes nuevos", text = "ana@example.com", isGroupSummary = true)
        assertTrue(parseMailNotification(summary, gmailOnly, hasActiveChildren = false).isEmpty())
    }

    @Test
    fun `el mismo aviso con el mismo contenido da el mismo id y con otro contenido otro`() {
        val first = parseMailNotification(aSnapshot(text = "Hola"), gmailOnly, false).single()
        val again = parseMailNotification(aSnapshot(text = "Hola"), gmailOnly, false).single()
        val updated = parseMailNotification(aSnapshot(text = "Otro correo"), gmailOnly, false).single()

        assertEquals(first.id, again.id)
        assertNotEquals(first.id, updated.id)
    }

    @Test
    fun `sin remitente no se guarda`() {
        assertTrue(parseMailNotification(aSnapshot(title = "  "), gmailOnly, false).isEmpty())
    }
}
