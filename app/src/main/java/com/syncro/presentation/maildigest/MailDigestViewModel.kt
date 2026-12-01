package com.syncro.presentation.maildigest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigest
import com.syncro.maildigest.domain.model.MailDigestSettings
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.maildigest.domain.usecase.ClearMailDataUseCase
import com.syncro.maildigest.domain.usecase.GetDailyMailDigestUseCase
import com.syncro.maildigest.domain.usecase.ObserveMailDigestStatusUseCase
import com.syncro.maildigest.domain.usecase.SetMailAppEnabledUseCase
import com.syncro.maildigest.domain.usecase.SetMailDigestEnabledUseCase
import com.syncro.maildigest.launch.MailAppLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MailDigestUiState(
    val status: MailDigestStatus,
    val settings: MailDigestSettings,
    /** Null con la función apagada. */
    val digest: MailDigest?
)

/** La tarjeta de Inicio y la pantalla del resumen del correo (activar, apps, borrar). */
@HiltViewModel
class MailDigestViewModel @Inject constructor(
    private val observeStatus: ObserveMailDigestStatusUseCase,
    getDigest: GetDailyMailDigestUseCase,
    private val setEnabled: SetMailDigestEnabledUseCase,
    private val setAppEnabled: SetMailAppEnabledUseCase,
    private val clearData: ClearMailDataUseCase,
    // Abrir otra app es cosa del sistema, como el selector de cuentas en LoginViewModel
    private val launcher: MailAppLauncher
) : ViewModel() {

    /** Null hasta que se sabe el estado: la tarjeta no aparece y desaparece. */
    val uiState: StateFlow<MailDigestUiState?> =
        combine(observeStatus(), getDigest.observe()) { (status, settings), digest ->
            MailDigestUiState(status, settings, digest)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages

    /** Al volver de los ajustes del sistema: el acceso a notificaciones puede haber cambiado. */
    fun refreshAccess() = observeStatus.refresh()

    fun enable() = viewModelScope.launch { setEnabled(true) }

    /** Apagar borra todo lo guardado. */
    fun disable() = viewModelScope.launch {
        setEnabled(false)
        _messages.tryEmit("Resumen del correo desactivado. Se ha borrado todo lo guardado")
    }

    fun setApp(app: MailApp, enabled: Boolean) = viewModelScope.launch { setAppEnabled(app, enabled) }

    fun clear() = viewModelScope.launch {
        clearData()
        _messages.tryEmit("Se han borrado los correos guardados")
    }

    fun open(item: MailItem) {
        if (!launcher.open(item)) _messages.tryEmit("No se ha podido abrir ${item.app.label}")
    }
}
