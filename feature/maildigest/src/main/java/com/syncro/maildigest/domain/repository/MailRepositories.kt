package com.syncro.maildigest.domain.repository

import com.syncro.maildigest.domain.model.MailDigest
import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.model.MailItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** Los correos leídos de los avisos. Solo en el móvil, nunca se envían a ningún sitio. */
interface MailRepository {
    fun observeReceivedSince(since: Instant): Flow<List<MailItem>>
    suspend fun getReceivedSince(since: Instant): List<MailItem>

    /** Guarda los nuevos; un id que ya existe se ignora (el mismo correo visto otra vez). */
    suspend fun saveAll(items: List<MailItem>)
    suspend fun deleteReceivedBefore(instant: Instant)
    suspend fun clearAll()
}

interface MailDigestSettingsRepository {
    val settings: Flow<MailDigestSettings>
    suspend fun update(transform: (MailDigestSettings) -> MailDigestSettings)
}

/**
 * Si Android le da a la app acceso a las notificaciones. Lo concede o lo quita el usuario en los
 * ajustes del sistema, y Android no avisa de ello: [refresh] lo vuelve a mirar (al volver a la app).
 */
interface NotificationAccessRepository {
    val hasAccess: StateFlow<Boolean>
    fun refresh()

    /** Pide a Android que vuelva a conectar el servicio (tras activar la función con el acceso ya dado). */
    fun requestRebind()
}

/** Escribe la frase que resume el correo del día. */
interface MailSummarizer {
    suspend fun summarize(digest: MailDigest): String
}
