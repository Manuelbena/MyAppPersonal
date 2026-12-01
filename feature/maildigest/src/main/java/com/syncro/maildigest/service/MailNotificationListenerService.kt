package com.syncro.maildigest.service

import android.app.Notification
import android.graphics.Typeface
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.NotificationLine
import com.syncro.maildigest.domain.model.NotificationSnapshot
import com.syncro.maildigest.domain.repository.MailDigestSettingsRepository
import com.syncro.maildigest.domain.repository.NotificationAccessRepository
import com.syncro.maildigest.domain.usecase.SaveMailNotificationUseCase
import com.syncro.maildigest.launch.MailAppLauncher
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/**
 * Lee los avisos de las apps de correo (solo las de [MailApp]; el resto se ignora sin mirar su
 * contenido) y guarda remitente, asunto y fragmento en el móvil. Android solo lo conecta si el
 * usuario da el acceso a notificaciones en los ajustes del sistema; con la función desactivada en la
 * app no guarda nada y pide a Android que lo desconecte.
 */
@AndroidEntryPoint
class MailNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var saveMailNotification: SaveMailNotificationUseCase
    @Inject lateinit var settingsRepository: MailDigestSettingsRepository
    @Inject lateinit var access: NotificationAccessRepository
    @Inject lateinit var launcher: MailAppLauncher

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        access.refresh()
        scope.launch {
            if (!settingsRepository.settings.first().enabled) {
                // Acceso dado pero función apagada: no hay nada que leer
                runCatching { requestUnbind() }
                return@launch
            }
            // Lo que ya estaba en la barra al conectar (p. ej. tras reiniciar el móvil)
            safeActiveNotifications().forEach { handle(it) }
        }
    }

    override fun onListenerDisconnected() {
        access.refresh()
        launcher.forgetAll()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Lo de otras apps ni se lee
        if (MailApp.fromPackage(sbn.packageName) == null) return
        scope.launch { handle(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (MailApp.fromPackage(sbn.packageName) == null) return
        launcher.forget(sbn.key)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun handle(sbn: StatusBarNotification) {
        if (MailApp.fromPackage(sbn.packageName) == null) return
        try {
            val snapshot = sbn.toSnapshot()
            val items = saveMailNotification(snapshot, hasActiveChildren = snapshot.isGroupSummary && hasActiveChildren(sbn))
            launcher.remember(items, sbn.key, sbn.notification.contentIntent)
        } catch (e: Exception) {
            // Un aviso raro no debe tumbar el servicio
            Log.w(TAG, "No se pudo leer un aviso de ${sbn.packageName}", e)
        }
    }

    /** Si los correos del grupo ya están como avisos sueltos (entonces el resumen del grupo los repite). */
    private fun hasActiveChildren(summary: StatusBarNotification): Boolean {
        val group = summary.notification.group ?: return false
        return safeActiveNotifications().any { other ->
            other.packageName == summary.packageName &&
                other.key != summary.key &&
                other.notification.group == group &&
                other.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }
    }

    /** Android lanza SecurityException si el servicio ya no está conectado. */
    private fun safeActiveNotifications(): List<StatusBarNotification> =
        runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())

    private companion object {
        const val TAG = "MailListener"
    }
}

private fun StatusBarNotification.toSnapshot(): NotificationSnapshot {
    val extras = notification.extras
    return NotificationSnapshot(
        key = key,
        packageName = packageName,
        postedAt = Instant.ofEpochMilli(postTime),
        title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
        lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toLine() }.orEmpty(),
        isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        isOngoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
    )
}

/** Gmail pone el remitente en negrita al principio de cada línea: se separa aquí, donde se ve el formato. */
private fun CharSequence.toLine(): NotificationLine {
    val text = toString()
    val spanned = this as? Spanned ?: return NotificationLine(lead = null, text = text)
    val bold = spanned.getSpans(0, length, StyleSpan::class.java)
        .filter { it.style == Typeface.BOLD && spanned.getSpanStart(it) == 0 }
        .maxOfOrNull { spanned.getSpanEnd(it) }
    return NotificationLine(lead = bold?.let { text.substring(0, it) }, text = text)
}
