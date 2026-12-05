package com.syncro.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.model.AppModules
import com.syncro.domain.usecase.GetSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Qué módulos usa la persona (Ajustes > Qué usas): `MainScaffold` quita con ello la pestaña de
 * Ahorros y los accesos a Entrenos. Empieza con todo encendido (lo de fábrica) para no esconder
 * una pestaña mientras se leen los ajustes.
 */
@HiltViewModel
class ModulesViewModel @Inject constructor(getSettings: GetSettingsUseCase) : ViewModel() {
    val modules: StateFlow<AppModules> = getSettings()
        .map { it.modules }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppModules())
}

/** Las pestañas de la barra inferior con los módulos que se usan. */
fun bottomNavItemsFor(modules: AppModules): List<AppScreen> =
    bottomNavItems.filter { it != AppScreen.Savings || modules.savings }
