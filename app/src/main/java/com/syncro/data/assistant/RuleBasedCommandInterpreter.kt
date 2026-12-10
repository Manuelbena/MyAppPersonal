package com.syncro.data.assistant

import com.syncro.domain.model.Interpretation
import com.syncro.domain.model.parseCommand
import com.syncro.domain.repository.CommandInterpreter
import java.time.LocalDateTime
import javax.inject.Inject

/** El intérprete por reglas: gratis, en el móvil, sin red ni descargas, igual en todos los móviles. */
class RuleBasedCommandInterpreter @Inject constructor() : CommandInterpreter {
    override suspend fun interpret(text: String, now: LocalDateTime): Interpretation = Interpretation(parseCommand(text, now))
}
