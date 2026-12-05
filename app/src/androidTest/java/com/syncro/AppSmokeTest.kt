package com.syncro

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.syncro.data.local.buildSyncroDatabase
import com.syncro.data.local.entity.NoteEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de humo en un móvil o emulador de verdad: lo que los tests JVM (Robolectric) no ven,
 * como un cambio de comportamiento de una versión nueva de Android o un cierre al arrancar.
 *
 * Usa la app instalada tal cual (sesión y datos del móvil incluidos) y NO escribe en ellos: la
 * base de datos se prueba en un fichero aparte. No ejecutar con `connectedAndroidTest` en un
 * móvil personal: desinstala la app al terminar y se pierden los datos locales (ver CLAUDE.md).
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun la_app_arranca_y_sigue_abierta() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // El cierre de la versión 21 → 20 llegaba ~2 s después de abrir (la base de datos se
            // abre en segundo plano): se espera lo suficiente para que salga un fallo así
            Thread.sleep(STARTUP_WAIT_MS)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()

            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun la_base_de_datos_se_crea_y_guarda_en_este_android() = runBlocking {
        context.deleteDatabase(TEST_DB)
        val db = buildSyncroDatabase(context, TEST_DB, allowDowngradeReset = false)
        try {
            db.noteDao.insertNote(NoteEntity("smoke", "Prueba", "Contenido", -1, 0L))
            assertEquals("Prueba", db.noteDao.getNoteById("smoke")?.title)
        } finally {
            db.close()
            context.deleteDatabase(TEST_DB)
        }
    }

    private companion object {
        const val STARTUP_WAIT_MS = 5_000L
        const val TEST_DB = "smoke_test.db"
    }
}
