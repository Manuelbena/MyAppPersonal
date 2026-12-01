package com.syncro.testutil

import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.maildigest.domain.repository.MailDigestSettingsRepository
import com.syncro.maildigest.domain.repository.MailRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant

/*
 * Fakes del módulo :feature:maildigest para los tests de la app (los del módulo no se ven desde aquí).
 */

class FakeMailRepository : MailRepository {
    val items = MutableStateFlow<List<MailItem>>(emptyList())

    override fun observeReceivedSince(since: Instant): Flow<List<MailItem>> =
        items.map { all -> all.filter { !it.receivedAt.isBefore(since) } }

    override suspend fun getReceivedSince(since: Instant) = items.value.filter { !it.receivedAt.isBefore(since) }

    override suspend fun saveAll(items: List<MailItem>) {
        this.items.value = this.items.value + items.filter { new -> this.items.value.none { it.id == new.id } }
    }

    override suspend fun deleteReceivedBefore(instant: Instant) {
        items.value = items.value.filter { !it.receivedAt.isBefore(instant) }
    }

    override suspend fun clearAll() {
        items.value = emptyList()
    }
}

class FakeMailDigestSettingsRepository(initial: MailDigestSettings = MailDigestSettings()) : MailDigestSettingsRepository {
    val current = MutableStateFlow(initial)
    override val settings: Flow<MailDigestSettings> = current
    override suspend fun update(transform: (MailDigestSettings) -> MailDigestSettings) {
        current.value = transform(current.value)
    }
}
