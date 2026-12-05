package com.syncro.data.local

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.room.Room

const val SYNCRO_DB_NAME = "syncro_db"

/**
 * La base de datos tal y como la abre la app (la usan `AppModule` y los tests, para que no
 * se separen).
 *
 * - Se borra solo desde versiones de antes de las migraciones (1–6), que no se pueden convertir.
 *   Desde la 7 cada cambio tiene su migración probada: si alguna faltara o fallara, mejor un
 *   error visible que borrar en silencio notas, movimientos y presupuestos, que solo existen en
 *   el móvil.
 * - [allowDowngradeReset]: al instalar a mano un APK más antiguo que la base de datos del móvil
 *   (pasa al desarrollar), Room no sabe bajar de versión y la app se cerraba al abrirse. Solo en
 *   builds depurables se empieza de cero; en release Play no deja instalar una versión anterior,
 *   y si ocurriera es mejor el error que perder datos.
 */
fun buildSyncroDatabase(
    context: Context,
    name: String = SYNCRO_DB_NAME,
    allowDowngradeReset: Boolean = context.isDebuggable(),
): SyncroDatabase =
    Room.databaseBuilder(context, SyncroDatabase::class.java, name)
        .addMigrations(*ALL_MIGRATIONS)
        .fallbackToDestructiveMigrationFrom(true, 1, 2, 3, 4, 5, 6)
        .apply { if (allowDowngradeReset) fallbackToDestructiveMigrationOnDowngrade(true) }
        .build()

private fun Context.isDebuggable(): Boolean =
    applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
