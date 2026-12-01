package com.syncro.maildigest.domain.usecase

import com.syncro.maildigest.FakeMailDigestSettingsRepository
import com.syncro.maildigest.FakeMailRepository
import com.syncro.maildigest.FakeNotificationAccessRepository
import com.syncro.maildigest.NOW
import com.syncro.maildigest.aMail
import com.syncro.maildigest.aSnapshot
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.maildigest.domain.model.RuleBasedMailSummarizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset

/**
 * Casos de uso del resumen del correo.
 * Responsabilidades: agrupar las últimas 24 h, no decir nada con la función apagada, guardar solo
 * con ella encendida, caducar a las 48 h y borrarlo todo al apagarla.
 * Riesgos: contar dos veces el mismo correo, colar correos de fuera de la ventana y seguir
 * guardando (o enseñando) correos después de que el usuario lo desactive.
 */
class GetDailyMailDigestUseCaseTest {

    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private lateinit var mails: FakeMailRepository
    private lateinit var settings: FakeMailDigestSettingsRepository
    private lateinit var access: FakeNotificationAccessRepository
    private lateinit var getDigest: GetDailyMailDigestUseCase

    @Before
    fun setUp() {
        mails = FakeMailRepository()
        settings = FakeMailDigestSettingsRepository()
        access = FakeNotificationAccessRepository()
        getDigest = GetDailyMailDigestUseCase(mails, settings, RuleBasedMailSummarizer(), clock)
    }

    @Test
    fun `agrupa las ultimas 24 h en importante, para saber e ignorar`() = runTest {
        mails.saveAll(
            listOf(
                aMail(sender = "Ana García", subject = "Lo de mañana"),
                aMail(sender = "Iberdrola", subject = "Tu factura de noviembre"),
                aMail(sender = "Amazon.es", subject = "Tu pedido ha sido enviado"),
                aMail(sender = "Zara", subject = "Rebajas: hasta un 50%"),
                aMail(sender = "Udemy", subject = "Black Friday")
            )
        )

        val digest = getDigest()!!

        assertEquals(setOf("Ana García", "Iberdrola"), digest.important.map { it.sender }.toSet())
        assertEquals(listOf("Amazon.es"), digest.toKnow.map { it.sender })
        assertEquals(2, digest.ignoredCount)
        assertEquals(5, digest.total)
        assertTrue(digest.summary.startsWith("2 importantes"))
    }

    @Test
    fun `solo cuenta lo de las ultimas 24 h`() = runTest {
        mails.saveAll(
            listOf(
                aMail(subject = "Reciente", receivedAt = NOW.minus(Duration.ofHours(23))),
                aMail(subject = "De anteayer", receivedAt = NOW.minus(Duration.ofHours(25)))
            )
        )

        assertEquals(listOf("Reciente"), getDigest()!!.important.map { it.subject })
    }

    @Test
    fun `el mismo correo en dos avisos se cuenta una vez y van del mas reciente al mas antiguo`() = runTest {
        mails.saveAll(
            listOf(
                aMail(id = "suelto", sender = "Ana García", subject = "Cena", receivedAt = NOW.minusSeconds(600)),
                aMail(id = "linea-del-grupo", sender = "Ana García", subject = "Cena", receivedAt = NOW.minusSeconds(500)),
                aMail(id = "otro", sender = "Luis Pérez", subject = "Informe", receivedAt = NOW.minusSeconds(60))
            )
        )

        val digest = getDigest()!!

        assertEquals(listOf("Informe", "Cena"), digest.important.map { it.subject })
    }

    @Test
    fun `con la funcion apagada no hay resumen`() = runTest {
        settings.current.value = MailDigestSettings(enabled = false)
        mails.saveAll(listOf(aMail()))

        assertNull(getDigest())
        assertNull(getDigest.observe().first())
    }

    @Test
    fun `sin correos el resumen lo dice`() = runTest {
        val digest = getDigest()!!
        assertTrue(digest.isEmpty)
        assertEquals("Nada nuevo en las últimas 24 h", digest.summary)
    }

    @Test
    fun `observe se actualiza al llegar un correo`() = runTest {
        assertEquals(0, getDigest.observe().first()!!.total)
        mails.saveAll(listOf(aMail()))
        assertEquals(1, getDigest.observe().first()!!.total)
    }

    @Test
    fun `guardar un aviso solo con la funcion encendida y caducando lo de mas de 48 h`() = runTest {
        val save = SaveMailNotificationUseCase(mails, settings, clock)
        mails.saveAll(listOf(aMail(id = "viejo", receivedAt = NOW.minus(Duration.ofHours(49)))))

        settings.current.value = MailDigestSettings(enabled = false)
        assertTrue(save(aSnapshot(), hasActiveChildren = false).isEmpty())
        assertEquals(setOf("viejo"), mails.items.value.keys)

        settings.current.value = MailDigestSettings(enabled = true)
        val saved = save(aSnapshot(), hasActiveChildren = false)
        assertEquals(1, saved.size)
        assertEquals(setOf(saved.single().id), mails.items.value.keys)
    }

    @Test
    fun `guardar respeta las apps elegidas`() = runTest {
        val save = SaveMailNotificationUseCase(mails, settings, clock)
        assertTrue(save(aSnapshot(packageName = MailApp.OUTLOOK.packageName), false).isEmpty())

        SetMailAppEnabledUseCase(settings)(MailApp.OUTLOOK, true)
        assertEquals(1, save(aSnapshot(packageName = MailApp.OUTLOOK.packageName), false).size)
    }

    @Test
    fun `apagar la funcion borra todo lo guardado y encenderla pide reconectar el servicio`() = runTest {
        val setEnabled = SetMailDigestEnabledUseCase(settings, mails, access)
        mails.saveAll(listOf(aMail()))

        setEnabled(false)
        assertTrue(mails.items.value.isEmpty())
        assertEquals(false, settings.current.value.enabled)

        setEnabled(true)
        assertEquals(1, access.rebindRequests)
    }

    @Test
    fun `el estado distingue apagada, sin acceso y lista`() = runTest {
        val status = ObserveMailDigestStatusUseCase(settings, access)

        settings.current.value = MailDigestSettings(enabled = false)
        assertEquals(MailDigestStatus.DISABLED, status().first().first)

        settings.current.value = MailDigestSettings(enabled = true)
        access.access.value = false
        assertEquals(MailDigestStatus.NEEDS_ACCESS, status().first().first)

        access.access.value = true
        assertEquals(MailDigestStatus.READY, status().first().first)
    }
}
