package com.syncro.domain.usecase

import com.syncro.domain.model.Subtask
import com.syncro.testutil.CallLog
import com.syncro.testutil.DAY
import com.syncro.testutil.FakeEventRepository
import com.syncro.testutil.FakeGoogleSyncRepository
import com.syncro.testutil.anEvent
import com.syncro.testutil.at
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

/**
 * Plan: arrastrar un evento en el timeline cambia solo su hora. Riesgos: cambiar lo que dura,
 * perder subtareas o la serie, no subirlo a Google, y mover eventos de todo el día.
 */
class RescheduleEventUseCaseTest {

    private val log = CallLog()
    private val events = FakeEventRepository(log)
    private val google = FakeGoogleSyncRepository(log)
    private val reschedule = RescheduleEventUseCase(events, google)

    @Test
    fun `cambia la hora conservando lo que dura y lo demas, y lo sube`() = runTest {
        val subtasks = listOf(Subtask("Llevar agua", isCompleted = true))
        events.insertEvent(anEvent(id = "e", startTime = at("10:00"), endTime = at("11:30"), subtasks = subtasks).copy(seriesId = "s"))
        log.calls.clear()

        val before = reschedule("e", at("17:15"))

        val moved = events.getEventById("e")!!
        assertEquals(DAY.atTime(10, 0), before)
        assertEquals(at("17:15"), moved.startTime)
        assertEquals(at("18:45"), moved.endTime)
        assertEquals(DAY, moved.endDate)
        assertEquals(subtasks, moved.subtasks)
        assertEquals("s", moved.seriesId)
        assertEquals(listOf("insertEvent(e)", "pushEvent(e)"), log.calls)
    }

    @Test
    fun `si al moverlo pasa de la medianoche termina al dia siguiente`() = runTest {
        events.insertEvent(anEvent(id = "e", startTime = at("20:00"), endTime = at("22:00")))

        reschedule("e", at("23:30"))

        val moved = events.getEventById("e")!!
        assertEquals(DAY.plusDays(1), moved.endDate)
        assertEquals(at("01:30"), moved.endTime)
    }

    @Test
    fun `los de todo el dia sin cambiar de dia, los que no existen y a la misma hora no se tocan`() = runTest {
        events.insertEvent(anEvent(id = "all", startTime = LocalTime.MIDNIGHT, endTime = LocalTime.MIDNIGHT))
        events.insertEvent(anEvent(id = "e", startTime = at("10:00"), endTime = at("11:00")))
        log.calls.clear()

        assertNull(reschedule("all", at("10:00")))
        assertNull(reschedule("nada", at("10:00")))
        assertNull(reschedule("e", at("10:00")))
        assertEquals(emptyList<String>(), log.calls)
    }
}
