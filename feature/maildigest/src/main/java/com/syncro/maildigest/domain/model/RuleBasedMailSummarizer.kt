package com.syncro.maildigest.domain.model

import com.syncro.maildigest.domain.repository.MailSummarizer
import javax.inject.Inject

/**
 * Resumen por plantillas, sin IA: funciona en cualquier móvil y sin conexión.
 * "2 importantes (Ana García, BBVA) · 3 para saber · 5 promos". Si algún día se añade un resumidor
 * con IA en el dispositivo, este sigue siendo el de respaldo.
 */
class RuleBasedMailSummarizer @Inject constructor() : MailSummarizer {

    override suspend fun summarize(digest: MailDigest): String {
        if (digest.isEmpty) return "Nada nuevo en las últimas 24 h"
        val parts = listOfNotNull(
            digest.important.takeIf { it.isNotEmpty() }?.let { mails ->
                val who = mails.map { it.sender }.distinct()
                val names = who.take(MAX_NAMES).joinToString(", ") + if (who.size > MAX_NAMES) "…" else ""
                "${count(mails.size, "importante", "importantes")} ($names)"
            },
            digest.toKnow.size.takeIf { it > 0 }?.let { "$it para saber" },
            digest.ignoredCount.takeIf { it > 0 }?.let { count(it, "promo", "promos") }
        )
        return parts.joinToString(" · ")
    }

    private fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

    private companion object {
        const val MAX_NAMES = 3
    }
}
