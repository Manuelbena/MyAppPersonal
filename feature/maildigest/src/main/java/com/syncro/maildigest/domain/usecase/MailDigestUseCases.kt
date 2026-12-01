package com.syncro.maildigest.domain.usecase

import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailCategory
import com.syncro.maildigest.domain.model.MailDigest
import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.maildigest.domain.model.NotificationSnapshot
import com.syncro.maildigest.domain.model.classifyMail
import com.syncro.maildigest.domain.model.parseMailNotification
import com.syncro.maildigest.domain.repository.MailDigestSettingsRepository
import com.syncro.maildigest.domain.repository.MailRepository
import com.syncro.maildigest.domain.repository.MailSummarizer
import com.syncro.maildigest.domain.repository.NotificationAccessRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** El resumen cubre las últimas 24 h. */
val MAIL_DIGEST_WINDOW: Duration = Duration.ofHours(24)

/** Lo leído se borra solo pasado este tiempo: lo justo para el resumen de la mañana siguiente. */
val MAIL_RETENTION: Duration = Duration.ofHours(48)

/**
 * Agrupa los correos de las 24 h antes de [now]. El mismo correo puede llegar en dos avisos (el
 * suelto y la línea del resumen del grupo, con claves distintas): se cuenta una vez por app,
 * remitente y asunto. Del más reciente al más antiguo.
 */
fun buildMailDigest(items: List<MailItem>, now: Instant): MailDigest {
    val since = now.minus(MAIL_DIGEST_WINDOW)
    val mails = items
        .filter { !it.receivedAt.isBefore(since) && !it.receivedAt.isAfter(now) }
        .sortedByDescending { it.receivedAt }
        .distinctBy { Triple(it.app, it.sender.lowercase(), it.subject.lowercase()) }
    val byCategory = mails.groupBy(::classifyMail)
    return MailDigest(
        important = byCategory[MailCategory.IMPORTANT].orEmpty(),
        toKnow = byCategory[MailCategory.TO_KNOW].orEmpty(),
        ignoredCount = byCategory[MailCategory.IGNORE].orEmpty().size
    )
}

/**
 * El resumen del correo de las últimas 24 h. Null si la función está desactivada: ni el aviso de
 * la mañana ni la tarjeta de Inicio dicen nada.
 */
class GetDailyMailDigestUseCase @Inject constructor(
    private val mailRepository: MailRepository,
    private val settingsRepository: MailDigestSettingsRepository,
    private val summarizer: MailSummarizer,
    private val clock: Clock
) {
    suspend operator fun invoke(): MailDigest? {
        if (!settingsRepository.settings.first().enabled) return null
        val now = clock.instant()
        val digest = buildMailDigest(mailRepository.getReceivedSince(now.minus(MAIL_DIGEST_WINDOW)), now)
        return digest.copy(summary = summarizer.summarize(digest))
    }

    /** Lo mismo, al día: se recalcula cada vez que llega un correo o cambia el ajuste. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<MailDigest?> = settingsRepository.settings
        .map { it.enabled }
        .flatMapLatest { enabled ->
            if (!enabled) return@flatMapLatest flowOf(null)
            mailRepository.observeReceivedSince(clock.instant().minus(MAIL_DIGEST_WINDOW)).map { items ->
                val digest = buildMailDigest(items, clock.instant())
                digest.copy(summary = summarizer.summarize(digest))
            }
        }
}

/**
 * Guarda los correos de un aviso que acaba de llegar y borra lo que tenga más de 48 h. Con la
 * función desactivada no guarda nada. Devuelve los correos que había en el aviso.
 */
class SaveMailNotificationUseCase @Inject constructor(
    private val mailRepository: MailRepository,
    private val settingsRepository: MailDigestSettingsRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(snapshot: NotificationSnapshot, hasActiveChildren: Boolean): List<MailItem> {
        val settings = settingsRepository.settings.first()
        if (!settings.enabled) return emptyList()
        val items = parseMailNotification(snapshot, settings.apps, hasActiveChildren)
        if (items.isNotEmpty()) mailRepository.saveAll(items)
        mailRepository.deleteReceivedBefore(clock.instant().minus(MAIL_RETENTION))
        return items
    }
}

/** El estado de la función (apagada, sin acceso o leyendo) y los ajustes, para la tarjeta y Ajustes. */
class ObserveMailDigestStatusUseCase @Inject constructor(
    private val settingsRepository: MailDigestSettingsRepository,
    private val access: NotificationAccessRepository
) {
    operator fun invoke(): Flow<Pair<MailDigestStatus, MailDigestSettings>> =
        combine(settingsRepository.settings, access.hasAccess) { settings, hasAccess ->
            val status = when {
                !settings.enabled -> MailDigestStatus.DISABLED
                !hasAccess -> MailDigestStatus.NEEDS_ACCESS
                else -> MailDigestStatus.READY
            }
            status to settings
        }

    /** Volver a mirar el acceso (al volver de los ajustes del sistema). */
    fun refresh() = access.refresh()
}

/**
 * Activa o desactiva la función. Desactivarla borra todo lo guardado y el servicio deja de leer
 * (el acceso a notificaciones solo lo puede quitar el usuario en los ajustes del sistema).
 */
class SetMailDigestEnabledUseCase @Inject constructor(
    private val settingsRepository: MailDigestSettingsRepository,
    private val mailRepository: MailRepository,
    private val access: NotificationAccessRepository
) {
    suspend operator fun invoke(enabled: Boolean) {
        settingsRepository.update { it.copy(enabled = enabled) }
        if (enabled) {
            access.requestRebind()
        } else {
            mailRepository.clearAll()
        }
    }
}

/** Qué apps de correo se leen. Al quitar una no se borra lo ya leído: caduca solo en 48 h. */
class SetMailAppEnabledUseCase @Inject constructor(
    private val settingsRepository: MailDigestSettingsRepository
) {
    suspend operator fun invoke(app: MailApp, enabled: Boolean) {
        settingsRepository.update { settings ->
            settings.copy(apps = if (enabled) settings.apps + app else settings.apps - app)
        }
    }
}

/** Borra todos los correos guardados (la función sigue como esté). También al cerrar sesión. */
class ClearMailDataUseCase @Inject constructor(
    private val mailRepository: MailRepository
) {
    suspend operator fun invoke() = mailRepository.clearAll()
}
