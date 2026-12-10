package com.syncro.data.assistant

import com.syncro.domain.model.AssistantCommand
import com.syncro.domain.model.Interpretation
import com.syncro.domain.model.OnDeviceAiStatus
import com.syncro.domain.model.onDeviceAiPrompt
import com.syncro.domain.model.parseCommand
import com.syncro.domain.model.parseOnDeviceAiAnswer
import com.syncro.domain.repository.CommandInterpreter
import com.syncro.domain.repository.OnDeviceAiRepository
import com.syncro.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Con "IA en el móvil" activada y el modelo listo, lo entiende Gemini Nano; si no está, falla o
 * contesta algo que no encaja, las reglas de siempre. Lo entendido se guarda en memoria por texto y
 * hora: "Hacerlo" vuelve a interpretar la frase y debe hacer exactamente lo que se propuso.
 */
@Singleton
class OnDeviceCommandInterpreter @Inject constructor(
    private val ai: OnDeviceAiRepository,
    private val settings: SettingsRepository
) : CommandInterpreter {

    private val mutex = Mutex()
    private val remembered = object : LinkedHashMap<Pair<String, LocalDateTime>, Interpretation>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, LocalDateTime>, Interpretation>?) = size > 50
    }

    override suspend fun interpret(text: String, now: LocalDateTime): Interpretation {
        val rules = parseCommand(text, now)
        if (text.isBlank() || !settings.settings.first().assistant.onDeviceAiEnabled) return Interpretation(rules)
        val key = text to now
        mutex.withLock { remembered[key] }?.let { return it }

        val result = understandWithAi(text, now, rules)
        mutex.withLock { remembered[key] = result }
        return result
    }

    private suspend fun understandWithAi(text: String, now: LocalDateTime, rules: AssistantCommand): Interpretation {
        if (ai.status() != OnDeviceAiStatus.AVAILABLE) return Interpretation(rules)
        val answer = ai.generate(onDeviceAiPrompt(text, now)) ?: return Interpretation(rules)
        val understood = parseOnDeviceAiAnswer(answer, now) ?: return Interpretation(rules)
        return Interpretation(understood, byOnDeviceAi = true)
    }
}
