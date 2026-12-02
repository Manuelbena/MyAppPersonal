package com.syncro.domain.repository

import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import kotlinx.coroutines.flow.Flow

/** Rutinas y entrenos. Solo en el móvil, como Ahorros: nunca se sincronizan con Google. */
interface WorkoutRepository {
    fun observeRoutines(): Flow<List<WorkoutRoutine>>
    suspend fun getRoutine(id: String): WorkoutRoutine?
    /** Crea o cambia una rutina (mismo id) con exactamente esos ejercicios. Una nueva va al final. */
    suspend fun saveRoutine(routine: WorkoutRoutine)
    /** La borra; los entrenos que se hicieron con ella siguen en el historial. */
    suspend fun deleteRoutine(id: String)

    /** El entreno en curso, o null si no hay ninguno. */
    fun observeActiveSession(): Flow<WorkoutSession?>
    /** Los entrenos terminados, del más reciente al más antiguo. */
    fun observeHistory(): Flow<List<WorkoutSession>>
    suspend fun getSession(id: String): WorkoutSession?
    /** Crea o sustituye un entreno (mismo id) con exactamente esos ejercicios. */
    suspend fun saveSession(session: WorkoutSession)
    suspend fun deleteSession(id: String)

    /** Rutinas y entrenos terminados guardados (para avisar de lo que se pierde al cerrar sesión). */
    suspend fun countSaved(): Int
}
