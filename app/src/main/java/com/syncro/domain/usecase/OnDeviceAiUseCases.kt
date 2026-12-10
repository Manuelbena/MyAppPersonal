package com.syncro.domain.usecase

import com.syncro.domain.model.OnDeviceAiDownload
import com.syncro.domain.model.OnDeviceAiStatus
import com.syncro.domain.repository.OnDeviceAiRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Si este móvil tiene Gemini Nano y con qué modelo ("nano-v3"…), para Ajustes > Asistente. */
data class OnDeviceAiInfo(val status: OnDeviceAiStatus, val modelName: String?)

class GetOnDeviceAiInfoUseCase @Inject constructor(private val ai: OnDeviceAiRepository) {
    suspend operator fun invoke(): OnDeviceAiInfo {
        val status = ai.status()
        return OnDeviceAiInfo(status, if (status == OnDeviceAiStatus.AVAILABLE) ai.modelName() else null)
    }
}

/** Descarga Gemini Nano (lo hace Android; necesita red y puede tardar). */
class DownloadOnDeviceAiUseCase @Inject constructor(private val ai: OnDeviceAiRepository) {
    operator fun invoke(): Flow<OnDeviceAiDownload> = ai.download()
}
