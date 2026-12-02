package com.syncro.domain.repository

import com.syncro.domain.model.AssistantCommand
import java.time.LocalDateTime

/**
 * Entiende lo que el usuario escribe o dicta en el chat. Hoy son reglas en español que funcionan en
 * cualquier móvil sin red ([com.syncro.domain.model.parseCommand]); aquí se puede enchufar un modelo
 * en el propio móvil (p. ej. Gemini Nano donde exista) sin tocar el chat ni los casos de uso.
 */
interface CommandInterpreter {
    /** [now] es cuándo se dijo: "mañana" o "el jueves" se cuentan desde ahí. */
    suspend fun interpret(text: String, now: LocalDateTime): AssistantCommand
}
