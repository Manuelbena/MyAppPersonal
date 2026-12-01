package com.syncro.maildigest.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.repository.MailDigestSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Mantener el nombre igual que las exclusiones de las copias de seguridad de la app. */
private val Context.mailDigestStore: DataStore<Preferences> by preferencesDataStore(name = "mail_digest")

/**
 * Ajustes del resumen del correo (DataStore `mail_digest`). Fuera de la copia de seguridad de
 * Android: al reinstalar, la función vuelve a estar desactivada y hay que aceptar el aviso otra vez.
 */
@Singleton
class MailDigestSettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : MailDigestSettingsRepository {

    override val settings: Flow<MailDigestSettings> = context.mailDigestStore.data.map { it.toSettings() }

    override suspend fun update(transform: (MailDigestSettings) -> MailDigestSettings) {
        context.mailDigestStore.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs[ENABLED] = updated.enabled
            prefs[APPS] = updated.apps.map { it.name }.toSet()
        }
    }

    private fun Preferences.toSettings(): MailDigestSettings {
        val defaults = MailDigestSettings()
        return MailDigestSettings(
            enabled = this[ENABLED] ?: defaults.enabled,
            apps = this[APPS]?.mapNotNull { name -> MailApp.entries.firstOrNull { it.name == name } }?.toSet()
                ?: defaults.apps
        )
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val APPS = stringSetPreferencesKey("apps")
    }
}
