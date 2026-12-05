package com.syncro.domain.model

import com.syncro.testutil.DAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/**
 * Recordatorio de copia de seguridad.
 *
 * Responsabilidades: recordar la copia cuando hay datos que solo están en el móvil y hace tiempo de
 * la última; una vez al mes como mucho; "Ahora no" lo deja para el mes siguiente.
 * Riesgos: dar la lata a quien no tiene nada que perder (o acaba de hacer copia) y contar como
 * "solo en el móvil" lo que va a Google.
 */
class BackupReminderTest {

    private val plenty = DataLossSummary(unsyncedChanges = 0, notes = 3, movements = 4, workouts = 1)

    @Test
    fun `sin casi nada solo en el movil no se recuerda`() {
        assertNull(backupReminderFor(DAY, null, DataLossSummary(unsyncedChanges = 0, notes = 2, movements = 1)))
    }

    @Test
    fun `lo pendiente de subir a Google no cuenta, acabara alli`() {
        assertNull(backupReminderFor(DAY, null, DataLossSummary(unsyncedChanges = 50, notes = 1)))
    }

    @Test
    fun `sin copia nunca se recuerda y dice cuanto hay`() {
        val reminder = backupReminderFor(DAY, null, plenty)!!

        assertEquals(8, reminder.localItems)
        assertEquals(YearMonth.from(DAY), reminder.month)
    }

    @Test
    fun `con una copia de hace menos de 30 dias no se recuerda, y a los 30 si`() {
        assertNull(backupReminderFor(DAY, DAY.minusDays(BACKUP_REMINDER_DAYS - 1), plenty))
        assertNotNull(backupReminderFor(DAY, DAY.minusDays(BACKUP_REMINDER_DAYS), plenty))
    }

    @Test
    fun `es un mensaje por mes con Hacer copia y Ahora no, y contestado no vuelve a preguntar`() {
        val reminder = backupReminderFor(DAY, null, plenty)!!

        val asked = assistantConversation(answer = null, notificationsAllowed = true, backup = reminder, today = DAY)
            .messages.single { it.id == backupMessageId(YearMonth.from(DAY)) }
        assertEquals(listOf(ChatReply.BACKUP_NOW, ChatReply.BACKUP_LATER), asked.options.map { it.reply })
        assertTrue(asked.text.contains("8 cosas"))

        val answered = assistantConversation(
            answer = null, notificationsAllowed = true, backup = reminder, backupAnswer = BackupAnswer.LATER, today = DAY
        ).messages
        assertTrue(answered.single { it.id == backupMessageId(YearMonth.from(DAY)) }.options.isEmpty())
        assertTrue(answered.any { it.text.contains("el mes que viene") })
    }
}
