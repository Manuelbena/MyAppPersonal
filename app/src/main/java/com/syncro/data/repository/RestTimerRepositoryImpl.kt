package com.syncro.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.syncro.domain.model.RestTimer
import com.syncro.domain.repository.RestTimerRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private val Context.restDataStore: DataStore<Preferences> by preferencesDataStore(name = "workout_rest")

/**
 * El descanso del entreno en curso, en DataStore: así sigue contando al cambiar de pantalla y
 * también si Android cierra la app mientras se descansa.
 */
@Singleton
class RestTimerRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : RestTimerRepository {

    private val SESSION_ID = stringPreferencesKey("session_id")
    private val ENDS_AT = longPreferencesKey("ends_at_millis")
    private val TOTAL = longPreferencesKey("total_millis")

    override val timer: Flow<RestTimer?> = context.restDataStore.data.map { prefs ->
        val sessionId = prefs[SESSION_ID] ?: return@map null
        val endsAt = prefs[ENDS_AT] ?: return@map null
        val total = prefs[TOTAL] ?: return@map null
        RestTimer(sessionId, Instant.ofEpochMilli(endsAt), Duration.ofMillis(total))
    }

    override suspend fun set(timer: RestTimer?) {
        context.restDataStore.edit { prefs ->
            if (timer == null) {
                prefs.remove(SESSION_ID)
                prefs.remove(ENDS_AT)
                prefs.remove(TOTAL)
            } else {
                prefs[SESSION_ID] = timer.sessionId
                prefs[ENDS_AT] = timer.endsAt.toEpochMilli()
                prefs[TOTAL] = timer.total.toMillis()
            }
        }
    }
}
