package com.syncro.maildigest.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Un correo leído de un aviso. Base de datos propia del módulo (no la de la app): así la app no
 * sabe nada de ella, "borrar todo" es vaciarla y queda fuera de la copia de seguridad de Android
 * (ver backup_rules.xml y data_extraction_rules.xml de la app).
 */
@Entity(tableName = "mail_notifications", indices = [Index("receivedAt")])
data class MailNotificationEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val sender: String,
    val subject: String,
    val snippet: String?,
    /** Epoch millis: cuándo llegó el aviso. */
    val receivedAt: Long
)

@Dao
interface MailNotificationDao {
    /** IGNORE: el mismo correo visto otra vez conserva la hora en que llegó de verdad. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<MailNotificationEntity>)

    @Query("SELECT * FROM mail_notifications WHERE receivedAt >= :since ORDER BY receivedAt DESC")
    fun observeSince(since: Long): Flow<List<MailNotificationEntity>>

    @Query("SELECT * FROM mail_notifications WHERE receivedAt >= :since ORDER BY receivedAt DESC")
    suspend fun getSince(since: Long): List<MailNotificationEntity>

    @Query("DELETE FROM mail_notifications WHERE receivedAt < :before")
    suspend fun deleteBefore(before: Long)

    @Query("DELETE FROM mail_notifications")
    suspend fun clearAll()
}

/**
 * Versión 1. Al cambiar una entidad: subir la versión y añadir una migración. Como solo guarda
 * 48 h de avisos, se permite empezar de cero (ver MailDigestModule).
 */
@Database(entities = [MailNotificationEntity::class], version = 1, exportSchema = false)
abstract class MailDigestDatabase : RoomDatabase() {
    abstract val mailNotificationDao: MailNotificationDao

    companion object {
        /** Mantener igual que las exclusiones de las copias de seguridad de la app. */
        const val NAME = "mail_digest.db"
    }
}
