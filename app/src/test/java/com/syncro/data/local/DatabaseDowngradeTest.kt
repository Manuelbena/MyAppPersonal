package com.syncro.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Abrir con la app una base de datos de una versión *más nueva* que la suya (instalar a mano un
 * APK antiguo encima de uno reciente).
 *
 * Riesgos: que la app se cierre al abrirse en desarrollo (debug) o que en release se borren en
 * silencio datos que solo existen en el móvil.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseDowngradeTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun setUp() {
        context.deleteDatabase(DB_NAME)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DB_NAME)
    }

    // Regresión: en el móvil la base de datos estaba en la 21 y el APK instalado traía la 20:
    // "A migration from 21 to 20 was required but not found" al abrir la app
    @Test
    fun `en debug una base de datos mas nueva se empieza de cero en vez de cerrar la app`() {
        val newerVersion = createDatabaseWithNoteAndBumpVersion()

        val db = buildSyncroDatabase(context, DB_NAME, allowDowngradeReset = true)
        val opened = db.openHelper.writableDatabase

        assertEquals(newerVersion - 1, opened.version)
        opened.query("SELECT COUNT(*) FROM notes").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
        db.close()
    }

    @Test
    fun `en release una base de datos mas nueva no se borra`() {
        createDatabaseWithNoteAndBumpVersion()

        val db = buildSyncroDatabase(context, DB_NAME, allowDowngradeReset = false)

        assertThrows(IllegalStateException::class.java) { db.openHelper.writableDatabase }
        db.close()
        // La nota sigue ahí: nada se ha borrado
        SQLiteDatabase.openDatabase(context.getDatabasePath(DB_NAME).path, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
            raw.rawQuery("SELECT COUNT(*) FROM notes", null).use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    /** Crea la base de datos actual con una nota y la marca como una versión posterior. */
    private fun createDatabaseWithNoteAndBumpVersion(): Int {
        val db = buildSyncroDatabase(context, DB_NAME, allowDowngradeReset = false)
        val version = db.openHelper.writableDatabase.version
        db.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath(DB_NAME).path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("INSERT INTO notes (id, title, content, color, createdAt) VALUES ('n1', 'Ideas', 'Contenido', -1, 1790000000000)")
            raw.version = version + 1
        }
        return version + 1
    }

    private companion object {
        const val DB_NAME = "downgrade_test.db"
    }
}
