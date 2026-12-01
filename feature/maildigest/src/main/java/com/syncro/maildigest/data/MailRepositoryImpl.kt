package com.syncro.maildigest.data

import com.syncro.maildigest.data.local.MailNotificationDao
import com.syncro.maildigest.data.local.MailNotificationEntity
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.maildigest.domain.repository.MailRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MailRepositoryImpl @Inject constructor(
    private val dao: MailNotificationDao
) : MailRepository {

    override fun observeReceivedSince(since: Instant): Flow<List<MailItem>> =
        dao.observeSince(since.toEpochMilli()).map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun getReceivedSince(since: Instant): List<MailItem> =
        dao.getSince(since.toEpochMilli()).mapNotNull { it.toDomain() }

    override suspend fun saveAll(items: List<MailItem>) = dao.insertAll(items.map { it.toEntity() })

    override suspend fun deleteReceivedBefore(instant: Instant) = dao.deleteBefore(instant.toEpochMilli())

    override suspend fun clearAll() = dao.clearAll()
}

/** Null si la app ya no está en [MailApp] (se quitó del código): ese correo no se muestra. */
private fun MailNotificationEntity.toDomain(): MailItem? {
    val app = MailApp.fromPackage(packageName) ?: return null
    return MailItem(id, sender, subject, snippet, Instant.ofEpochMilli(receivedAt), app)
}

private fun MailItem.toEntity() = MailNotificationEntity(
    id = id,
    packageName = app.packageName,
    sender = sender,
    subject = subject,
    snippet = snippet,
    receivedAt = receivedAt.toEpochMilli()
)
