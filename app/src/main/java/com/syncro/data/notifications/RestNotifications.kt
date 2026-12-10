package com.syncro.data.notifications

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.syncro.R
import com.syncro.domain.model.WorkoutCoach
import com.syncro.domain.model.restEndedMessage
import com.syncro.domain.usecase.ObserveWorkoutCoachUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/*
 * Fin del descanso con el móvil bloqueado o la app en segundo plano: una alarma exacta a la hora en
 * que acaba y, al sonar, una notificación que vibra con la serie que toca. Con la app delante no
 * hace falta: la barra del coach ya vibra.
 */

/** Si alguna pantalla de la app está a la vista (se lleva la cuenta en SyncroApp). */
@Singleton
class AppVisibility @Inject constructor() : Application.ActivityLifecycleCallbacks {
    @Volatile private var started = 0
    val isVisible: Boolean get() = started > 0

    override fun onActivityStarted(activity: Activity) { started++ }
    override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0) }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/**
 * La alarma del fin del descanso: una sola, a la hora en que acaba el que corre. SyncroApp la
 * actualiza con cada cambio del entreno en curso (empezar, −15/+15, saltar, marcar otra serie,
 * terminar). Cualquier cambio después del aviso lo quita: ya se ha vuelto a la app.
 */
@Singleton
class RestAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notifier: RestNotifier,
    private val clock: Clock
) {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    // El primero que llega al arrancar el proceso (p. ej. despertado por la propia alarma) no es un cambio
    private var last: WorkoutCoach? = null
    private var seenAny = false

    fun update(coach: WorkoutCoach?) {
        val changed = seenAny && coach != last
        seenAny = true
        last = coach
        if (changed) notifier.cancel()

        val rest = coach?.rest?.takeIf { it.isRunning(Instant.now(clock)) }
        if (rest == null) {
            alarmManager.cancel(alarmIntent(endsAt = 0))
            return
        }
        val intent = alarmIntent(rest.endsAt.toEpochMilli())
        val triggerAt = rest.endsAt.toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, intent)
        } else {
            // Sin permiso de alarma exacta: lo antes posible tras la hora
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, FALLBACK_WINDOW_MS, intent)
        }
    }

    private fun alarmIntent(endsAt: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_REST,
        Intent(context, RestEndedReceiver::class.java)
            .setAction(RestEndedReceiver.ACTION_REST_ENDED)
            .putExtra(RestEndedReceiver.EXTRA_ENDS_AT, endsAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private companion object {
        const val REQUEST_REST = 7_001
        const val FALLBACK_WINDOW_MS = 10 * 1000L
    }
}

/** La notificación "¡Se acabó el descanso!": la serie que toca y la frase del coach; tocarla abre la app. */
@Singleton
class RestNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val digestNotifier: DigestNotifier
) {
    @SuppressLint("MissingPermission") // comprobado en canNotify()
    fun show(coach: WorkoutCoach) {
        if (!digestNotifier.canNotify()) return
        val message = restEndedMessage(coach.session, coach.previous) ?: return
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ACCENT_COLOR)
            .setContentTitle(message.title)
            .setContentText(message.text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVibrate(VIBRATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Pasado un rato ya no dice nada útil
            .setTimeoutAfter(TIMEOUT_MS)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    fun cancel() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun ensureChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Fin del descanso", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Te avisa cuando acaba el descanso entre series de un entreno"
            enableVibration(true)
            vibrationPattern = VIBRATION
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun openAppIntent(): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ?: return null
        return PendingIntent.getActivity(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val CHANNEL_ID = "workout_rest"
        const val NOTIFICATION_ID = 7_001
        private const val ACCENT_COLOR = 0xFFEC4899.toInt()
        private const val TIMEOUT_MS = 10 * 60 * 1000L
        private val VIBRATION = longArrayOf(0, 400, 200, 400)
    }
}

// Acceso a Hilt con EntryPoint, como los demás avisos (los nombres no deben chocar con los suyos)
@EntryPoint
@InstallIn(SingletonComponent::class)
interface RestEntryPoint {
    fun observeWorkoutCoach(): ObserveWorkoutCoachUseCase
    fun restNotifier(): RestNotifier
    fun appVisibility(): AppVisibility
}

/**
 * Suena al acabar el descanso: si sigue siendo ese descanso (no se saltó ni se cambió) y la app no
 * está a la vista, publica el aviso.
 */
class RestEndedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REST_ENDED) return
        val endsAt = intent.getLongExtra(EXTRA_ENDS_AT, -1L)
        val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, RestEntryPoint::class.java)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val coach = entryPoint.observeWorkoutCoach()().first() ?: return@launch
                if (coach.rest?.endsAt?.toEpochMilli() != endsAt) return@launch
                if (entryPoint.appVisibility().isVisible) return@launch
                entryPoint.restNotifier().show(coach)
            } catch (e: Exception) {
                Log.e("WorkoutRest", "Fallo en el aviso de fin de descanso", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REST_ENDED = "com.syncro.action.WORKOUT_REST_ENDED"
        const val EXTRA_ENDS_AT = "ends_at"
    }
}
