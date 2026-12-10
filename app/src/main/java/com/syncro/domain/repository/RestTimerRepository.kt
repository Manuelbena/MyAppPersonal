package com.syncro.domain.repository

import com.syncro.domain.model.RestTimer
import kotlinx.coroutines.flow.Flow

/** El descanso que está corriendo en el entreno en curso (uno como mucho). Local, nunca se sube. */
interface RestTimerRepository {
    val timer: Flow<RestTimer?>
    /** Lo sustituye; null lo quita. */
    suspend fun set(timer: RestTimer?)
}
