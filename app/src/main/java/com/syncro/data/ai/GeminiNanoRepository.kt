package com.syncro.data.ai

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.syncro.domain.model.OnDeviceAiDownload
import com.syncro.domain.model.OnDeviceAiStatus
import com.syncro.domain.repository.OnDeviceAiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gemini Nano con el Prompt API de ML Kit (Android AICore). Todo pasa en el móvil: el texto no sale
 * de él. Solo algunos móviles lo tienen (Pixel 9/10, Galaxy S25/S26…); en los demás, y en el
 * emulador, el estado es UNAVAILABLE. Android solo deja usarlo con la app delante.
 */
@Singleton
class GeminiNanoRepository @Inject constructor() : OnDeviceAiRepository {

    // Vive lo que el proceso: un solo cliente para toda la app
    private val model: GenerativeModel by lazy { Generation.getClient() }

    override suspend fun status(): OnDeviceAiStatus = safely(OnDeviceAiStatus.UNAVAILABLE) {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> OnDeviceAiStatus.AVAILABLE
            FeatureStatus.DOWNLOADABLE -> OnDeviceAiStatus.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> OnDeviceAiStatus.DOWNLOADING
            else -> OnDeviceAiStatus.UNAVAILABLE
        }
    }

    override suspend fun modelName(): String? = safely(null) { model.getBaseModelName() }

    override fun download(): Flow<OnDeviceAiDownload> = model.download()
        .mapNotNull { status ->
            when (status) {
                is DownloadStatus.DownloadProgress -> OnDeviceAiDownload.Progress(status.totalBytesDownloaded)
                DownloadStatus.DownloadCompleted -> OnDeviceAiDownload.Done
                is DownloadStatus.DownloadFailed -> OnDeviceAiDownload.Failed(status.e.message ?: "La descarga ha fallado")
                else -> null
            }
        }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "No se pudo descargar Gemini Nano", e)
            emit(OnDeviceAiDownload.Failed(e.message ?: "La descarga ha fallado"))
        }

    override suspend fun generate(prompt: String): String? = safely(null) {
        withTimeoutOrNull(TIMEOUT_MS) {
            val response = model.generateContent(
                generateContentRequest(TextPart(prompt)) {
                    // Sin azar: la misma frase se entiende siempre igual ("Hacerlo" la vuelve a entender)
                    temperature = 0f
                    topK = 1
                    maxOutputTokens = MAX_OUTPUT_TOKENS
                }
            )
            response.candidates.firstOrNull()?.text
        }
    }

    private suspend fun <T> safely(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Sin soporte, sin cuota, con la app de fondo, bootloader abierto…: se sigue sin IA
        Log.w(TAG, "Gemini Nano no ha podido contestar", e)
        fallback
    }

    private companion object {
        const val TAG = "GeminiNano"
        const val TIMEOUT_MS = 15_000L
        const val MAX_OUTPUT_TOKENS = 120
    }
}
