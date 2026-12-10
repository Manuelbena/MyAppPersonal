package com.syncro.domain.repository

import com.syncro.domain.model.OnDeviceAiDownload
import com.syncro.domain.model.OnDeviceAiStatus
import kotlinx.coroutines.flow.Flow

/**
 * El modelo de IA del propio móvil (Gemini Nano por Android AICore). Nada sale del móvil. Solo se
 * puede usar con la app delante; nunca lanza: los fallos son null o [OnDeviceAiStatus.UNAVAILABLE].
 */
interface OnDeviceAiRepository {
    suspend fun status(): OnDeviceAiStatus

    /** El nombre del modelo que hay en el móvil ("nano-v3"…), si está. */
    suspend fun modelName(): String?

    /** Descarga el modelo (por Android: puede tardar y necesita red). */
    fun download(): Flow<OnDeviceAiDownload>

    /** La respuesta del modelo a [prompt], o null si no está, falla o tarda demasiado. */
    suspend fun generate(prompt: String): String?
}
