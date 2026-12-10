package com.syncro.data.assistant

import com.syncro.domain.model.AppSettings
import com.syncro.domain.model.AssistantCommand
import com.syncro.domain.model.AssistantSettings
import com.syncro.domain.model.OnDeviceAiDownload
import com.syncro.domain.model.OnDeviceAiStatus
import com.syncro.domain.repository.OnDeviceAiRepository
import com.syncro.testutil.DAY
import com.syncro.testutil.FakeSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gemini Nano o reglas. Riesgos: usar el modelo con el ajuste apagado, quedarse sin respuesta si el
 * modelo no está o falla (deben entrar las reglas), y que "Hacerlo" haga algo distinto de lo propuesto
 * porque el modelo contesta otra cosa la segunda vez.
 */
class OnDeviceCommandInterpreterTest {

    private class FakeAi(var status: OnDeviceAiStatus = OnDeviceAiStatus.AVAILABLE, var answer: String? = null) : OnDeviceAiRepository {
        var calls = 0
        override suspend fun status() = status
        override suspend fun modelName() = "nano-test"
        override fun download(): Flow<OnDeviceAiDownload> = emptyFlow()
        override suspend fun generate(prompt: String): String? = answer.also { calls++ }
    }

    private val now = DAY.atTime(10, 0)
    private fun settings(on: Boolean) = FakeSettingsRepository(AppSettings(assistant = AssistantSettings(onDeviceAiEnabled = on)))
    private val nanoAnswer = "TIPO: buscar_nota\nTITULO: Wifi\nCUANDO:\nHORA:\nIMPORTE:"

    @Test
    fun `con el ajuste apagado no se pregunta al modelo`() = runTest {
        val ai = FakeAi(answer = nanoAnswer)

        val result = OnDeviceCommandInterpreter(ai, settings(on = false)).interpret("comprar pan", now)

        assertEquals(AssistantCommand.CreateTask("Comprar pan", DAY), result.command)
        assertFalse(result.byOnDeviceAi)
        assertEquals(0, ai.calls)
    }

    @Test
    fun `con el modelo listo lo entiende Gemini Nano`() = runTest {
        val result = OnDeviceCommandInterpreter(FakeAi(answer = nanoAnswer), settings(on = true)).interpret("la clave del wifi", now)

        assertEquals(AssistantCommand.SearchNotes("Wifi"), result.command)
        assertTrue(result.byOnDeviceAi)
    }

    @Test
    fun `sin modelo, con un fallo o con una respuesta rara entran las reglas`() = runTest {
        listOf(
            FakeAi(status = OnDeviceAiStatus.DOWNLOADABLE, answer = nanoAnswer),
            FakeAi(answer = null),
            FakeAi(answer = "Lo siento, no puedo ayudarte con eso")
        ).forEach { ai ->
            val result = OnDeviceCommandInterpreter(ai, settings(on = true)).interpret("comprar pan", now)

            assertEquals(AssistantCommand.CreateTask("Comprar pan", DAY), result.command)
            assertFalse(result.byOnDeviceAi)
        }
    }

    @Test
    fun `Hacerlo vuelve a entender la frase igual sin preguntar otra vez al modelo`() = runTest {
        val ai = FakeAi(answer = nanoAnswer)
        val interpreter = OnDeviceCommandInterpreter(ai, settings(on = true))
        val first = interpreter.interpret("la clave del wifi", now)

        ai.answer = "TIPO: tarea\nTITULO: Otra cosa"
        val again = interpreter.interpret("la clave del wifi", now)

        assertEquals(first, again)
        assertEquals(1, ai.calls)
    }
}
