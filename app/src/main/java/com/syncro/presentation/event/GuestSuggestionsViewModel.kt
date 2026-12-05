package com.syncro.presentation.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncro.domain.usecase.ObserveFrequentGuestsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Las personas a las que se suele invitar, para los chips de "Compartir con" del formulario. */
@HiltViewModel
class GuestSuggestionsViewModel @Inject constructor(
    observeFrequentGuests: ObserveFrequentGuestsUseCase
) : ViewModel() {
    val suggestions: StateFlow<List<String>> = observeFrequentGuests()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
