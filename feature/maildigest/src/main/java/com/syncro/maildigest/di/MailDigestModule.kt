package com.syncro.maildigest.di

import android.content.Context
import androidx.room.Room
import com.syncro.maildigest.data.MailDigestSettingsRepositoryImpl
import com.syncro.maildigest.data.MailRepositoryImpl
import com.syncro.maildigest.data.NotificationAccessRepositoryImpl
import com.syncro.maildigest.data.local.MailDigestDatabase
import com.syncro.maildigest.data.local.MailNotificationDao
import com.syncro.maildigest.domain.model.RuleBasedMailSummarizer
import com.syncro.maildigest.domain.repository.MailDigestSettingsRepository
import com.syncro.maildigest.domain.repository.MailRepository
import com.syncro.maildigest.domain.repository.MailSummarizer
import com.syncro.maildigest.domain.repository.NotificationAccessRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Dependencias del resumen del correo. Lo único que espera de la app es un `java.time.Clock`
 * (lo da AppModule), para que "ahora" se pueda fijar en los tests.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class MailDigestModule {

    @Binds
    @Singleton
    abstract fun bindMailRepository(impl: MailRepositoryImpl): MailRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: MailDigestSettingsRepositoryImpl): MailDigestSettingsRepository

    @Binds
    @Singleton
    abstract fun bindNotificationAccessRepository(impl: NotificationAccessRepositoryImpl): NotificationAccessRepository

    // Hoy solo hay resumen por reglas; uno con IA en el dispositivo iría aquí, eligiendo en tiempo de ejecución
    @Binds
    abstract fun bindMailSummarizer(impl: RuleBasedMailSummarizer): MailSummarizer

    companion object {
        @Provides
        @Singleton
        fun provideDatabase(@ApplicationContext context: Context): MailDigestDatabase =
            Room.databaseBuilder(context, MailDigestDatabase::class.java, MailDigestDatabase.NAME)
                // Solo son avisos de las últimas 48 h: perderlos al cambiar de versión no importa
                .fallbackToDestructiveMigration(true)
                .build()

        @Provides
        fun provideMailNotificationDao(database: MailDigestDatabase): MailNotificationDao = database.mailNotificationDao
    }
}
