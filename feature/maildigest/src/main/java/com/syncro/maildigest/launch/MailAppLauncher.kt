package com.syncro.maildigest.launch

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.syncro.maildigest.domain.model.MailItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abre la app de correo al tocar un correo del resumen.
 *
 * Mientras el aviso original sigue en la barra, se usa su propia acción (la que lanzaría Android
 * al tocarlo), que abre ese correo. Esa acción no se puede guardar en disco, así que vive en memoria;
 * si el aviso ya no está (lo abriste, lo descartaste o la app se cerró), se abre la app de correo.
 */
@Singleton
class MailAppLauncher @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private class Target(val notificationKey: String, val intent: PendingIntent)

    private val targets = ConcurrentHashMap<String, Target>()

    /** Lo llama el servicio al leer un aviso. */
    fun remember(items: List<MailItem>, notificationKey: String, intent: PendingIntent?) {
        if (intent == null) return
        items.forEach { targets[it.id] = Target(notificationKey, intent) }
    }

    /** Lo llama el servicio cuando el aviso desaparece de la barra. */
    fun forget(notificationKey: String) {
        targets.entries.removeIf { it.value.notificationKey == notificationKey }
    }

    fun forgetAll() = targets.clear()

    /** Abre el correo (o, si no se puede, su app). False si la app de correo ya no está instalada. */
    fun open(item: MailItem): Boolean {
        targets[item.id]?.let { target ->
            val sent = runCatching {
                target.intent.send(context, 0, null, null, null, null, launchOptions())
            }.isSuccess
            if (sent) return true
            targets.remove(item.id)
        }
        val launch = context.packageManager.getLaunchIntentForPackage(item.app.packageName) ?: return false
        return runCatching {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    /**
     * Android 14+ solo deja que la acción de otra app abra una pantalla si quien la lanza lo permite
     * expresamente. Se llama desde Syncro en primer plano (el usuario acaba de tocar el correo).
     */
    private fun launchOptions(): Bundle? = when {
        Build.VERSION.SDK_INT >= 36 -> ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
            .toBundle()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> @Suppress("DEPRECATION") ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            .toBundle()
        else -> null
    }
}
