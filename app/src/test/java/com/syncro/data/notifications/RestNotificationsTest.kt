package com.syncro.data.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.syncro.domain.model.RestTimer
import com.syncro.domain.model.WorkoutCoach
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Aviso de fin de descanso (Robolectric). Riesgos: una alarma que se queda tras saltar el descanso o
 * terminar el entreno (aviso fantasma), dos alarmas a la vez, y un aviso viejo que sigue ahí cuando
 * ya se ha vuelto a la app y se ha marcado otra serie.
 */
@RunWith(RobolectricTestRunner::class)
class RestNotificationsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val alarmManager = app.getSystemService(AlarmManager::class.java)
    private val notificationManager = app.getSystemService(NotificationManager::class.java)
    private val now = Instant.parse("2026-12-10T18:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val notifier = RestNotifier(app, DigestNotifier(app))

    private val session = WorkoutSession(
        id = "s",
        name = "Empuje",
        routineId = null,
        eventId = null,
        startedAt = LocalDateTime.of(2026, 12, 10, 17, 30),
        exercises = listOf(WorkoutExercise("e1", "Press banca", listOf(WorkoutSet(60_000, 8, done = true), WorkoutSet(60_000, 8))))
    )

    private fun coach(restSeconds: Long?) = WorkoutCoach(
        session,
        emptyMap(),
        restSeconds?.let { RestTimer("s", now.plusSeconds(it), Duration.ofSeconds(90)) }
    )

    private fun alarms() = shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs }

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `la alarma suena cuando acaba el descanso, y solo hay una`() {
        val scheduler = RestAlarmScheduler(app, notifier, clock)

        scheduler.update(coach(90))
        scheduler.update(coach(105))

        assertEquals(listOf(now.plusSeconds(105).toEpochMilli()), alarms())
    }

    @Test
    fun `saltar el descanso o terminar el entreno quita la alarma`() {
        val scheduler = RestAlarmScheduler(app, notifier, clock)
        scheduler.update(coach(90))

        scheduler.update(coach(null))
        assertTrue(alarms().isEmpty())

        scheduler.update(coach(90))
        scheduler.update(null)
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun `un descanso ya acabado no programa nada`() {
        RestAlarmScheduler(app, notifier, clock).update(coach(-5))

        assertTrue(alarms().isEmpty())
    }

    @Test
    fun `el aviso dice que serie toca y vibra en su canal`() {
        notifier.show(coach(0))

        val notification = shadowOf(notificationManager).allNotifications.single()
        assertEquals("⏱️ ¡Se acabó el descanso!", notification.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals("Te toca: Press banca · Serie 2 de 2 · 60 kg × 8", notification.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertEquals(RestNotifier.CHANNEL_ID, notification.channelId)
        assertTrue(notificationManager.getNotificationChannel(RestNotifier.CHANNEL_ID).shouldVibrate())
    }

    @Test
    fun `al cambiar el entreno tras el aviso se quita, pero no al arrancar el proceso`() {
        notifier.show(coach(0))
        val scheduler = RestAlarmScheduler(app, notifier, clock)

        // Lo primero que llega al despertar el proceso (por la propia alarma) no es un cambio
        scheduler.update(coach(-1))
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        // Ha vuelto a la app y ha marcado la serie: empieza otro descanso
        scheduler.update(coach(90))
        assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    }

    @Test
    fun `sin permiso de notificaciones no publica nada`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifier.show(coach(0))

        assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    }
}
