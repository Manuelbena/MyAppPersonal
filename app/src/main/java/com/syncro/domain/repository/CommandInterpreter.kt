package com.syncro.domain.repository

import com.syncro.domain.model.Interpretation
import java.time.LocalDateTime

/**
 * Entiende lo que el usuario escribe o dicta en el chat. Por defecto son reglas en español que
 * funcionan en cualquier móvil sin red ([com.syncro.domain.model.parseCommand]); en los móviles con
 * Gemini Nano, y si el usuario lo activa, lo entiende el modelo del móvil y las reglas quedan de
 * respaldo ([com.syncro.data.assistant.OnDeviceCommandInterpreter]).
 */
interface CommandInterpreter {
    /** [now] es cuándo se dijo: "mañana" o "el jueves" se cuentan desde ahí. */
    suspend fun interpret(text: String, now: LocalDateTime): Interpretation
}
