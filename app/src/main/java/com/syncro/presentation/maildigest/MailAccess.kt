package com.syncro.presentation.maildigest

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.syncro.maildigest.service.MailNotificationListenerService

/** Si Android ya da a Syncro acceso a las notificaciones. */
fun Context.hasNotificationAccess(): Boolean =
    packageName in NotificationManagerCompat.getEnabledListenerPackages(this)

/**
 * Los ajustes del sistema donde se da o se quita el acceso a notificaciones. Desde Android 11 se
 * abre directamente la ficha de Syncro; antes, la lista de apps.
 */
fun Context.openNotificationAccessSettings() {
    val component = ComponentName(this, MailNotificationListenerService::class.java)
    val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
    } else {
        null
    }
    val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    // Algunos fabricantes no tienen la ficha: entonces la lista
    val opened = detail?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess } == true
    if (!opened) runCatching { startActivity(list.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
