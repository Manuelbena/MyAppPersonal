package com.syncro.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.syncro.testutil.DAY
import com.syncro.testutil.createInMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Migraciones de la base de datos: lo que protege los datos de quien actualiza la app.
 *
 * Se crea una base de datos idéntica a la versión 9 ([Schema9]), se rellena con datos y se abre
 * con la versión actual. Room comprueba al abrir que el esquema migrado es exactamente el que
 * esperan las entidades, y aquí NO hay fallbackToDestructiveMigration: si algo no cuadra, el test
 * falla en vez de borrar todo como pasaría en el móvil.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var database: SyncroDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(DB_NAME)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DB_NAME)
    }

    @Test
    fun `migrar de la version 9 conserva todos los datos y deja el esquema que espera Room`() = runTest {
        createVersion9Database {
            execSQL("INSERT INTO tasks (id, remoteId, taskListId, title, description, date, time, isCompleted, pendingChanges) VALUES ('t1', 'g-t1', 'lista', 'Comprar pan', '', ${DAY.toEpochDay()}, '09:00', 0, 0)")
            execSQL("INSERT INTO notes (id, title, content, color, createdAt) VALUES ('n1', 'Ideas', 'Contenido', -1, 1790000000000)")
            execSQL("INSERT INTO user_profile (email, name) VALUES ('ana@example.com', 'Ana')")
            insertEvent(id = "e1", startTime = "10:00", endTime = "11:00")
            execSQL("INSERT INTO subtasks (eventId, title, isCompleted) VALUES ('e1', 'Preparar', 1)")
        }

        val db = openCurrentVersion()

        assertEquals("Comprar pan", db.taskDao.getTaskById("t1")!!.title)
        assertNotNull(db.noteDao.getNoteById("n1"))
        assertEquals("ana@example.com", db.userDao.getUser().first()!!.email)
        assertEquals(listOf("Preparar"), db.eventDao.getSubtasksForEvent("e1").map { it.title })
    }

    @Test
    fun `un evento normal pasa a terminar el mismo dia`() = runTest {
        createVersion9Database { insertEvent(id = "e1", startTime = "10:00", endTime = "11:00") }

        val event = openCurrentVersion().eventDao.getEventById("e1")!!

        assertEquals(event.date, event.endDate)
    }

    @Test
    fun `un evento que terminaba antes de empezar pasa a terminar al dia siguiente y se subira`() = runTest {
        // Caso real del usuario: "Cenar con mi amigo" 21:30 → 01:00 guardado en un solo día,
        // rechazado por Google y atascado sin subir
        createVersion9Database { insertEvent(id = "cena", startTime = "21:30", endTime = "01:00", pendingChanges = 2) }

        val db = openCurrentVersion()

        val event = db.eventDao.getEventById("cena")!!
        assertEquals(DAY.plusDays(1).toEpochDay(), event.endDate)
        assertTrue("Debe seguir pendiente para subirse", "cena" in db.eventDao.getPendingEventIds())
    }

    @Test
    fun `migrar de la version 10 conserva las tareas y sus cambios pendientes, sin marcar la fecha`() = runTest {
        createDatabase(Schema10.CREATE_STATEMENTS, Schema10.VERSION) {
            execSQL("INSERT INTO tasks (id, remoteId, taskListId, title, description, date, time, isCompleted, pendingChanges) VALUES ('t1', 'g-t1', NULL, 'Llamar al banco', '', ${DAY.toEpochDay()}, '17:00', 0, 2)")
        }

        val task = openCurrentVersion().taskDao.getTaskById("t1")!!

        assertEquals("Llamar al banco", task.title)
        assertEquals(2, task.pendingChanges)
        // Las tareas existentes no cambiaron de fecha en la app: el patch no debe tocar su fecha en Google
        assertFalse(task.dateChanged)
    }

    @Test
    fun `migrar de la version 11 conserva los eventos, ninguno borrado`() = runTest {
        createDatabase(Schema11.CREATE_STATEMENTS, Schema11.VERSION) { insertEvent(id = "e1", startTime = "10:00", endTime = "11:00") }

        val event = openCurrentVersion().eventDao.getEventById("e1")!!

        assertFalse(event.isDeleted)
    }

    @Test
    fun `migrar de la version 12 conserva las tareas, ninguna borrada`() = runTest {
        createDatabase(Schema12.CREATE_STATEMENTS, Schema12.VERSION) {
            execSQL("INSERT INTO tasks (id, remoteId, taskListId, title, description, date, time, isCompleted, pendingChanges, dateChanged) VALUES ('t1', 'g-t1', NULL, 'Llamar al banco', '', ${DAY.toEpochDay()}, '17:00', 0, 0, 0)")
        }

        val task = openCurrentVersion().taskDao.getTaskById("t1")!!

        assertEquals("Llamar al banco", task.title)
        assertFalse(task.isDeleted)
    }

    @Test
    fun `migrar de la version 13 conserva todo y crea Ahorros vacio`() = runTest {
        createDatabase(Schema13.CREATE_STATEMENTS, Schema13.VERSION) {
            execSQL("INSERT INTO notes (id, title, content, color, createdAt) VALUES ('n1', 'Ideas', 'Contenido', -1, 1790000000000)")
        }

        val db = openCurrentVersion()

        assertNotNull(db.noteDao.getNoteById("n1"))
        assertEquals(0, db.movementDao.count())
    }

    @Test
    fun `migrar de la version 14 conserva los movimientos y crea presupuestos vacios`() = runTest {
        createDatabase(Schema14.CREATE_STATEMENTS, Schema14.VERSION) {
            execSQL("INSERT INTO movements (id, type, amountCents, category, date, note, repeatsMonthly) VALUES ('m1', 'EXPENSE', 4590, 'GROCERIES', ${DAY.toEpochDay()}, 'Mercadona', 0)")
        }

        val db = openCurrentVersion()

        assertEquals(1, db.movementDao.count())
        assertTrue(db.budgetDao.observeBudgets(null).first().isEmpty())
    }

    @Test
    fun `migrar de la version 15 conserva tareas y eventos, ninguno repetido, y crea las series vacias`() = runTest {
        createDatabase(Schema15.CREATE_STATEMENTS, Schema15.VERSION) {
            execSQL("INSERT INTO tasks (id, remoteId, title, description, date, time, isCompleted) VALUES ('t1', 'g-t1', 'Tarea', '', ${DAY.toEpochDay()}, '00:00', 0)")
            insertEvent("e1", "10:00", "11:00")
        }

        val db = openCurrentVersion()

        assertNull(db.taskDao.getTaskById("t1")!!.seriesId)
        assertNull(db.eventDao.getEventById("e1")!!.seriesId)
        assertTrue(db.repeatSeriesDao.getAll().isEmpty())
    }

    @Test
    fun `migrar de la version 16 conserva tareas, eventos y series, todos sin aviso`() = runTest {
        createDatabase(Schema16.CREATE_STATEMENTS, Schema16.VERSION) {
            execSQL("INSERT INTO tasks (id, remoteId, title, description, date, time, isCompleted, seriesId) VALUES ('t1', 'g-t1', 'Tarea', '', ${DAY.toEpochDay()}, '00:00', 0, 's1')")
            insertEvent("e1", "10:00", "11:00")
            execSQL(
                "INSERT INTO repeat_series (id, kind, frequency, weekdays, startDate, untilDate, generatedUntil, title, description, location, startTime, endTime, spanDays, categoryText, categoryColor, priority, subtasks) " +
                    "VALUES ('s1', 'TASK', 'DAILY', '', ${DAY.toEpochDay()}, NULL, ${DAY.toEpochDay()}, 'Tarea', NULL, NULL, '00:00', '00:00', 0, NULL, NULL, NULL, '')"
            )
        }

        val db = openCurrentVersion()

        assertEquals("s1", db.taskDao.getTaskById("t1")!!.seriesId)
        assertNull(db.taskDao.getTaskById("t1")!!.reminderMinutes)
        assertNull(db.eventDao.getEventById("e1")!!.reminderMinutes)
        assertNull(db.repeatSeriesDao.getById("s1")!!.reminderMinutes)
    }

    @Test
    fun `migrar de la version 17 deja todo el dinero y los presupuestos en la cuenta principal`() = runTest {
        createDatabase(Schema17.CREATE_STATEMENTS, Schema17.VERSION) {
            execSQL("INSERT INTO movements (id, type, amountCents, category, date, note, repeatsMonthly) VALUES ('m1', 'EXPENSE', 4590, 'GROCERIES', ${DAY.toEpochDay()}, 'Mercadona', 0)")
            execSQL("INSERT INTO budgets (category, limitCents) VALUES ('GROCERIES', 30000)")
        }

        val db = openCurrentVersion()

        val accounts = db.savingsAccountDao.getAll()
        assertEquals(listOf("main"), accounts.map { it.id })
        assertTrue(accounts.single().isActive)
        assertEquals("main", db.movementDao.getAll().single().accountId)
        assertEquals("main", db.budgetDao.observeBudgets(null).first().single().accountId)
    }

    @Test
    fun `migrar de la version 18 conserva los movimientos, sin objetivo, y crea los objetivos vacios`() = runTest {
        createDatabase(Schema18.CREATE_STATEMENTS, Schema18.VERSION) {
            execSQL("INSERT INTO accounts (id, name, color, position, isActive) VALUES ('main', 'Principal', -1, 0, 1)")
            execSQL("INSERT INTO movements (id, type, amountCents, category, date, note, repeatsMonthly, accountId) VALUES ('m1', 'EXPENSE', 30000, 'SAVINGS', ${DAY.toEpochDay()}, 'Fondo indexado', 1, 'main')")
        }

        val db = openCurrentVersion()

        val movement = db.movementDao.getAll().single()
        assertEquals("Fondo indexado", movement.note)
        assertNull(movement.targetId)
        assertTrue(db.savingsTargetDao.getAll().isEmpty())
    }

    @Test
    fun `migrar de la version 19 conserva todo y crea Entrenos vacio`() = runTest {
        createDatabase(Schema19.CREATE_STATEMENTS, Schema19.VERSION) {
            execSQL("INSERT INTO accounts (id, name, color, position, isActive) VALUES ('main', 'Principal', -1, 0, 1)")
            execSQL("INSERT INTO movements (id, type, amountCents, category, date, note, repeatsMonthly, accountId, targetId) VALUES ('m1', 'EXPENSE', 1500, 'GROCERIES', ${DAY.toEpochDay()}, NULL, 0, 'main', NULL)")
            insertEvent("gym", "18:00", "19:30")
        }

        val db = openCurrentVersion()

        assertEquals("m1", db.movementDao.getAll().single().id)
        assertEquals("gym", db.eventDao.getEventById("gym")?.id)
        assertEquals(0, db.workoutDao.countRoutines())
        assertEquals(0, db.workoutDao.countFinishedSessions())
    }

    @Test
    fun `migrar de la version 20 conserva los eventos sin invitados ni nada que mandar`() = runTest {
        createDatabase(Schema20.CREATE_STATEMENTS, Schema20.VERSION) {
            insertEvent("cena", "21:00", "23:00", pendingChanges = 1)
        }

        val db = openCurrentVersion()

        val event = db.eventDao.getEventById("cena")!!
        assertEquals("", event.guests)
        assertFalse(event.guestsChanged)
        assertEquals(1, event.pendingChanges)
    }

    @Test
    fun `migrar de la version 21 conserva los eventos, sin rutina enlazada`() = runTest {
        createDatabase(Schema21.CREATE_STATEMENTS, Schema21.VERSION) {
            insertEvent("gym", "18:00", "19:00", pendingChanges = 1)
        }

        val db = openCurrentVersion()

        val event = db.eventDao.getEventById("gym")!!
        assertNull(event.routineId)
        assertEquals(1, event.pendingChanges)
    }

    // Sin borrado automático (solo para versiones 1–6), olvidar una migración haría fallar la
    // app al actualizar: la cadena tiene que ir de la 7 a la versión actual sin huecos
    @Test
    fun `hay una migracion por cada version desde la 7 hasta la actual`() {
        val current = createInMemoryDatabase().let { db ->
            db.openHelper.readableDatabase.version.also { db.close() }
        }

        assertEquals((7 until current).toList(), ALL_MIGRATIONS.map { it.startVersion })
        ALL_MIGRATIONS.forEach { assertEquals(it.startVersion + 1, it.endVersion) }
    }

    private fun createVersion9Database(seed: SQLiteDatabase.() -> Unit) =
        createDatabase(Schema9.CREATE_STATEMENTS, Schema9.VERSION, seed)

    private fun createDatabase(statements: List<String>, version: Int, seed: SQLiteDatabase.() -> Unit) {
        val file = context.getDatabasePath(DB_NAME)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            statements.forEach(db::execSQL)
            db.seed()
            db.version = version
        }
    }

    private fun SQLiteDatabase.insertEvent(id: String, startTime: String, endTime: String, pendingChanges: Int = 0) {
        execSQL(
            "INSERT INTO events (id, remoteId, title, description, date, startTime, endTime, categoryText, categoryColor, " +
                "priority, isAllDay, location, notificationEnabled, isCompleted, pendingChanges) VALUES " +
                "('$id', NULL, 'Evento', NULL, ${DAY.toEpochDay()}, '$startTime', '$endTime', 'Ocio', -1, 'MEDIUM', 0, NULL, 1, 0, $pendingChanges)"
        )
    }

    /** Igual que en AppModule pero sin fallbackToDestructiveMigration: un fallo debe verse. */
    private fun openCurrentVersion(): SyncroDatabase =
        Room.databaseBuilder(context, SyncroDatabase::class.java, DB_NAME)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
            .also { database = it }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
