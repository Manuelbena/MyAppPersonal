package com.syncro.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Los avisos ("Tarea eliminada · Deshacer") arriba, bajo la barra de estado: abajo chocaban con la
 * barra de navegación flotante y el "+". Se pone después del Scaffold de la pantalla (no en su
 * hueco de snackbar, que siempre va abajo) y se dibuja por encima del contenido.
 */
@Composable
fun TopSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        SnackbarHost(
            hostState = hostState,
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 8.dp)
        )
    }
}
