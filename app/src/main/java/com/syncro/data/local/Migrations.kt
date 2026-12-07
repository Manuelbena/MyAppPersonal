package com.syncro.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Añade la lista de Google Tasks a la que pertenece cada tarea (antes se asumía @default). */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN taskListId TEXT")
    }
}

/** Cambios locales pendientes de subir a Google, para no perderlos sin conexión. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN pendingChanges INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE events ADD COLUMN pendingChanges INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * Fecha de fin de los eventos, para los que cruzan la medianoche (21:30 → 01:00).
 * Los que ya existían terminan el mismo día, salvo los que tenían la hora de fin anterior a la de
 * inicio: eso solo tiene sentido si terminaban al día siguiente, y Google los rechazaba, así que
 * se corrigen para que por fin se puedan subir.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN endDate INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE events SET endDate = date")
        // Las horas son "HH:mm", así que se pueden comparar como texto
        db.execSQL("UPDATE events SET endDate = date + 1 WHERE endTime < startTime")
    }
}

/** Marca de "fecha cambiada en la app", para mandar a Google la nueva fecha al pasar tareas de día. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN dateChanged INTEGER NOT NULL DEFAULT 0")
    }
}

/** Marca de "borrado en la app, pendiente de borrar en Google", para borrar eventos sin conexión. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
    }
}

/** Marca de "borrada en la app, pendiente de borrar en Google", para borrar tareas sin conexión. */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
    }
}

/** Ahorros: tabla de ingresos y gastos (solo locales). */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `movements` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `category` TEXT NOT NULL, `date` INTEGER NOT NULL, `note` TEXT, `repeatsMonthly` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_movements_date` ON `movements` (`date`)")
    }
}

/** Ahorros: presupuestos mensuales por categoría (solo locales). */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `budgets` (`category` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, PRIMARY KEY(`category`))")
    }
}

/** Tareas y eventos que se repiten: tabla de series (solo locales) y la serie de cada repetición. */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `repeat_series` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `frequency` TEXT NOT NULL, `weekdays` TEXT NOT NULL, `startDate` INTEGER NOT NULL, `untilDate` INTEGER, `generatedUntil` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT, `location` TEXT, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `spanDays` INTEGER NOT NULL, `categoryText` TEXT, `categoryColor` INTEGER, `priority` TEXT, `subtasks` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("ALTER TABLE tasks ADD COLUMN seriesId TEXT")
        db.execSQL("ALTER TABLE events ADD COLUMN seriesId TEXT")
    }
}

/** Avisos de tareas y eventos (los publica la app): minutos antes de empezar, también en las series. */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN reminderMinutes INTEGER")
        db.execSQL("ALTER TABLE events ADD COLUMN reminderMinutes INTEGER")
        db.execSQL("ALTER TABLE repeat_series ADD COLUMN reminderMinutes INTEGER")
    }
}

/**
 * Cuentas de ahorro: la tabla de cuentas con la principal (elegida), donde pasa todo lo que ya
 * había, y la cuenta de cada movimiento y presupuesto. SQLite no deja cambiar la clave de una
 * tabla: la de presupuestos (antes, una por categoría; ahora por cuenta y categoría) se rehace.
 */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` INTEGER NOT NULL, `position` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("INSERT INTO accounts (id, name, color, position, isActive) VALUES ('main', 'Principal', ${0xFF10B981.toInt()}, 0, 1)")
        db.execSQL("ALTER TABLE movements ADD COLUMN accountId TEXT NOT NULL DEFAULT 'main'")
        db.execSQL("CREATE TABLE IF NOT EXISTS `budgets_new` (`accountId` TEXT NOT NULL, `category` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, PRIMARY KEY(`accountId`, `category`))")
        db.execSQL("INSERT INTO budgets_new (accountId, category, limitCents) SELECT 'main', category, limitCents FROM budgets")
        db.execSQL("DROP TABLE budgets")
        db.execSQL("ALTER TABLE budgets_new RENAME TO budgets")
    }
}

/**
 * Objetivos de ahorro: la tabla de objetivos (vacía) y, en cada movimiento, para qué objetivo es lo
 * apartado (nada en los que ya había).
 */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `savings_targets` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `targetCents` INTEGER NOT NULL, `emoji` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("ALTER TABLE movements ADD COLUMN targetId TEXT")
    }
}

/**
 * Entrenos (solo locales): las rutinas del usuario y los entrenos, cada uno con sus ejercicios
 * (las series van como texto en cada ejercicio). Todo vacío al migrar.
 */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `workout_routines` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `routine_exercises` (`id` TEXT NOT NULL, `routineId` TEXT NOT NULL, `position` INTEGER NOT NULL, `name` TEXT NOT NULL, `restSeconds` INTEGER NOT NULL, `note` TEXT, `sets` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`routineId`) REFERENCES `workout_routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_exercises_routineId` ON `routine_exercises` (`routineId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `routineId` TEXT, `eventId` TEXT, `startedAt` TEXT NOT NULL, `finishedAt` TEXT, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `session_exercises` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `position` INTEGER NOT NULL, `name` TEXT NOT NULL, `restSeconds` INTEGER NOT NULL, `note` TEXT, `sets` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercises_sessionId` ON `session_exercises` (`sessionId`)")
    }
}

/**
 * Eventos compartidos: los invitados de cada evento y de cada serie (ninguno en los que ya había) y
 * la marca de que hay que mandarlos a Google.
 */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN guests TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE events ADD COLUMN guestsChanged INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE repeat_series ADD COLUMN guests TEXT NOT NULL DEFAULT ''")
    }
}

/**
 * Entrenos dentro de los eventos: la rutina enlazada a cada evento y a cada serie (ninguna en los
 * que ya había).
 */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE events ADD COLUMN routineId TEXT")
        db.execSQL("ALTER TABLE repeat_series ADD COLUMN routineId TEXT")
    }
}

/**
 * Todas las migraciones, en orden. AppModule y los tests las registran desde aquí: una migración
 * nueva se añade a esta lista y no puede olvidarse en uno de los dos sitios.
 */
val ALL_MIGRATIONS = arrayOf(
    MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
    MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18,
    MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22
)
