package com.syncro.maildigest.data

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.syncro.maildigest.domain.repository.NotificationAccessRepository
import com.syncro.maildigest.service.MailNotificationListenerService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationAccessRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : NotificationAccessRepository {

    private val access = MutableStateFlow(isGranted())
    override val hasAccess: StateFlow<Boolean> = access.asStateFlow()

    override fun refresh() {
        access.value = isGranted()
    }

    override fun requestRebind() {
        if (!isGranted()) return
        runCatching {
            NotificationListenerService.requestRebind(ComponentName(context, MailNotificationListenerService::class.java))
        }
    }

    private fun isGranted(): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
}
