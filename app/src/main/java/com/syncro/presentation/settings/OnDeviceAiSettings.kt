package com.syncro.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.model.OnDeviceAiDownload
import com.syncro.domain.model.OnDeviceAiStatus
import com.syncro.domain.usecase.DownloadOnDeviceAiUseCase
import com.syncro.domain.usecase.GetOnDeviceAiInfoUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Gemini Nano en Ajustes > Asistente: si el móvil lo tiene, cómo va la descarga y con qué modelo. */
data class OnDeviceAiUi(
    /** Null mientras se pregunta a Android. */
    val status: OnDeviceAiStatus? = null,
    val modelName: String? = null,
    /** Bytes descargados mientras se descarga desde aquí. */
    val downloadedBytes: Long? = null,
    val error: String? = null
)

@HiltViewModel
class OnDeviceAiViewModel @Inject constructor(
    private val getInfo: GetOnDeviceAiInfoUseCase,
    private val downloadModel: DownloadOnDeviceAiUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(OnDeviceAiUi())
    val state: StateFlow<OnDeviceAiUi> = _state.asStateFlow()
    private var download: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val info = getInfo()
            _state.update { it.copy(status = info.status, modelName = info.modelName) }
        }
    }

    fun download() {
        if (download?.isActive == true) return
        _state.update { it.copy(status = OnDeviceAiStatus.DOWNLOADING, downloadedBytes = 0, error = null) }
        download = viewModelScope.launch {
            downloadModel().collect { event ->
                when (event) {
                    is OnDeviceAiDownload.Progress -> _state.update { it.copy(downloadedBytes = event.downloadedBytes) }
                    OnDeviceAiDownload.Done -> {
                        _state.update { it.copy(downloadedBytes = null) }
                        refresh()
                    }
                    is OnDeviceAiDownload.Failed -> {
                        _state.update { it.copy(downloadedBytes = null, error = event.message) }
                        refresh()
                    }
                }
            }
        }
    }
}

/**
 * La tarjeta "IA en el móvil": qué es, si este móvil la tiene, el botón de descarga y el interruptor
 * (solo se puede encender con el modelo listo; apagarlo siempre se puede).
 */
@Composable
internal fun OnDeviceAiCard(
    ui: OnDeviceAiUi,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onDownload: () -> Unit
) {
    val ready = ui.status == OnDeviceAiStatus.AVAILABLE
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("✨ IA en el móvil · beta", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Con Gemini Nano el chat entiende mejor lo que escribes o dictas. Todo pasa en tu móvil: no se envía nada a internet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onEnabledChange,
                enabled = enabled || ready,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        Text(
            onDeviceAiStatusText(ui),
            style = MaterialTheme.typography.bodySmall,
            color = if (ui.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (ui.status == OnDeviceAiStatus.DOWNLOADING) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (ui.status == OnDeviceAiStatus.DOWNLOADABLE) {
            FilledTonalButton(onClick = onDownload) { Text("Descargar Gemini Nano") }
        }
    }
}

/** Una línea con el estado: "Comprobando…", "Listo (nano-v3)", "Tu móvil no lo tiene"… */
internal fun onDeviceAiStatusText(ui: OnDeviceAiUi): String = when {
    ui.error != null -> "No se pudo descargar: ${ui.error}"
    else -> when (ui.status) {
        null -> "Comprobando si tu móvil lo tiene…"
        OnDeviceAiStatus.UNAVAILABLE ->
            "Tu móvil no lo tiene (solo algunos: Pixel 9 y 10, Galaxy S25 y S26…). El chat sigue funcionando como siempre"
        OnDeviceAiStatus.DOWNLOADABLE -> "Tu móvil lo tiene, pero hay que descargarlo (lo hace Android, mejor con wifi)"
        OnDeviceAiStatus.DOWNLOADING -> ui.downloadedBytes?.takeIf { it > 0 }
            ?.let { "Descargando… ${it / (1024 * 1024)} MB" }
            ?: "Descargando… puede tardar unos minutos"
        OnDeviceAiStatus.AVAILABLE -> "Listo para usar" + (ui.modelName?.let { " ($it)" } ?: "")
    }
}
