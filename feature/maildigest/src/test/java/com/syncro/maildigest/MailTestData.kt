package com.syncro.maildigest

import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.maildigest.domain.model.NotificationSnapshot
import com.syncro.maildigest.domain.repository.MailDigestSettingsRepository
import com.syncro.maildigest.domain.repository.MailRepository
import com.syncro.maildigest.domain.repository.NotificationAccessRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant

/** "Ahora" fijo de los tests: 1 de diciembre de 2026, 7:30 UTC. */
val NOW: Instant = Instant.parse("2026-12-01T07:30:00Z")

fun aMail(
    sender: String = "Ana García",
    subject: String = "¿Quedamos el jueves?",
    snippet: String? = null,
    receivedAt: Instant = NOW.minusSeconds(3600),
    app: MailApp = MailApp.GMAIL,
    id: String = "$sender|$subject|$receivedAt"
) = MailItem(id, sender, subject, snippet, receivedAt, app)

fun aSnapshot(
    title: String? = "Ana García",
    text: String? = "¿Quedamos el jueves?",
    bigText: String? = null,
    key: String = "0|com.google.android.gm|1|gig:123|10012",
    packageName: String = MailApp.GMAIL.packageName,
    isGroupSummary: Boolean = false,
    isOngoing: Boolean = false,
    lines: List<com.syncro.maildigest.domain.model.NotificationLine> = emptyList()
) = NotificationSnapshot(key, packageName, NOW, title, text, bigText, lines, isGroupSummary, isOngoing)

class FakeMailRepository : MailRepository {
    val items = MutableStateFlow<Map<String, MailItem>>(emptyMap())

    override fun observeReceivedSince(since: Instant): Flow<List<MailItem>> =
        items.map { all -> all.values.filter { !it.receivedAt.isBefore(since) } }

    override suspend fun getReceivedSince(since: Instant) = items.value.values.filter { !it.receivedAt.isBefore(since) }

    override suspend fun saveAll(items: List<MailItem>) {
        // Como Room con IGNORE: un id que ya está no se toca
        this.items.value = items.associateBy { it.id } + this.items.value
    }

    override suspend fun deleteReceivedBefore(instant: Instant) {
        items.value = items.value.filterValues { !it.receivedAt.isBefore(instant) }
    }

    override suspend fun clearAll() {
        items.value = emptyMap()
    }
}

class FakeMailDigestSettingsRepository(initial: MailDigestSettings = MailDigestSettings(enabled = true)) :
    MailDigestSettingsRepository {
    val current = MutableStateFlow(initial)
    override val settings: Flow<MailDigestSettings> = current
    override suspend fun update(transform: (MailDigestSettings) -> MailDigestSettings) {
        current.value = transform(current.value)
    }
}

class FakeNotificationAccessRepository(granted: Boolean = true) : NotificationAccessRepository {
    val access = MutableStateFlow(granted)
    var rebindRequests = 0
    override val hasAccess: StateFlow<Boolean> = access
    override fun refresh() = Unit
    override fun requestRebind() {
        rebindRequests++
    }
}
