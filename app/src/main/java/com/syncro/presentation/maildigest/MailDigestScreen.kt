package com.syncro.presentation.maildigest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.syncro.maildigest.domain.model.MailApp
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.presentation.components.SyncroIconButton

/**
 * Activar y gestionar el resumen del correo. Antes de mandar al usuario a los ajustes de acceso a
 * notificaciones se le explica, bien a la vista, qué se lee y que nunca sale del móvil (Google Play
 * exige este aviso antes de pedir un acceso así).
 */
@Composable
fun MailDigestScreen(
    onBack: () -> Unit,
    viewModel: MailDigestViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    // El acceso se da o se quita en los ajustes del sistema: se vuelve a mirar al volver
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccess()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel.messages) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        MailDigestContent(
            status = state?.status,
            apps = state?.settings?.apps.orEmpty(),
            onBack = onBack,
            onAcceptAndEnable = {
                viewModel.enable()
                // Si el acceso ya estaba dado (se activó antes), no hace falta ir a los ajustes
                if (!context.hasNotificationAccess()) context.openNotificationAccessSettings()
            },
            onOpenAccessSettings = { context.openNotificationAccessSettings() },
            onAppToggle = viewModel::setApp,
            onClear = viewModel::clear,
            onDisable = viewModel::disable,
            modifier = Modifier.padding(padding)
        )
    }
}

/** La pantalla sin ViewModel ni sistema, para poder probarla. [status] null = cargando. */
@Composable
fun MailDigestContent(
    status: MailDigestStatus?,
    apps: Set<MailApp>,
    onBack: () -> Unit,
    onAcceptAndEnable: () -> Unit,
    onOpenAccessSettings: () -> Unit,
    onAppToggle: (MailApp, Boolean) -> Unit,
    onClear: () -> Unit,
    onDisable: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDisable by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SyncroIconButton(icon = Icons.AutoMirrored.Outlined.ArrowBack, onClick = onBack, contentDescription = "Volver")
            Spacer(Modifier.width(16.dp))
            Text(
                "Resumen del correo",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (status) {
                null -> Unit
                MailDigestStatus.DISABLED -> {
                    Text(
                        "Cada mañana, en el aviso del día y en Inicio, un resumen de los correos de las últimas 24 h: " +
                            "lo importante, lo que conviene saber y cuántas promociones puedes ignorar.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    DisclosureCard()
                    Button(onClick = onAcceptAndEnable, modifier = Modifier.fillMaxWidth()) {
                        Text("Aceptar y activar")
                    }
                    Text(
                        "Te llevaré a los ajustes de Android para que des a Syncro acceso a las notificaciones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Ahora no") }
                }

                MailDigestStatus.NEEDS_ACCESS -> {
                    Card {
                        Text(
                            "⚠️ Falta el acceso a las notificaciones",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Android no deja a Syncro leer los avisos del correo (no se ha dado el acceso o se ha quitado). " +
                                "Mientras tanto no se lee nada.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DisclosureCard()
                    Button(onClick = onOpenAccessSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Dar acceso en los ajustes")
                    }
                    OutlinedButton(onClick = { confirmDisable = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Desactivar y borrar")
                    }
                }

                MailDigestStatus.READY -> {
                    Card {
                        Text("✅ Activado", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Syncro lee los avisos de estas apps de correo. Solo se capturan los correos que llegan con la app " +
                                "instalada y sus notificaciones activadas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Card(padded = false) {
                        MailApp.entries.forEachIndexed { index, app ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                            val checked = app in apps
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Switch) { onAppToggle(app, !checked) }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(app.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Switch(checked = checked, onCheckedChange = { onAppToggle(app, it) })
                            }
                        }
                    }
                    DisclosureCard()
                    OutlinedButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
                        Text("Borrar los correos guardados")
                    }
                    OutlinedButton(onClick = { confirmDisable = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Desactivar y borrar todo")
                    }
                    TextButton(onClick = onOpenAccessSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Quitar el acceso a notificaciones en Android")
                    }
                }
            }
        }
    }

    if (confirmDisable) {
        AlertDialog(
            onDismissRequest = { confirmDisable = false },
            title = { Text("¿Desactivar el resumen del correo?") },
            text = {
                Text(
                    "Se borrarán todos los correos guardados y Syncro dejará de leer los avisos. " +
                        "Para quitar también el acceso a notificaciones, hazlo en los ajustes de Android."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDisable = false
                    onDisable()
                }) { Text("Desactivar") }
            },
            dismissButton = { TextButton(onClick = { confirmDisable = false }) { Text("Cancelar") } }
        )
    }
}

/** El aviso de privacidad: qué se lee, dónde se queda y cómo se quita. Siempre a la vista. */
@Composable
private fun DisclosureCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "🔒 Antes de activarlo, lo que debes saber",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            DISCLOSURE_POINTS.forEach { point ->
                Text(
                    point,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

/** Mantener de acuerdo con la política de privacidad (LegalDocuments.kt, "Resumen del correo"). */
internal val DISCLOSURE_POINTS = listOf(
    "📖 Qué lee: el remitente, el asunto y el fragmento que muestran los avisos de las apps de correo que elijas " +
        "(Gmail; Outlook y Samsung Email si las activas). No lee el correo completo ni entra en tu cuenta.",
    "👀 Android da a Syncro acceso a todos los avisos del móvil, pero Syncro ignora sin guardar nada los que no son " +
        "de esas apps de correo.",
    "📱 Solo en tu móvil: se procesa en el dispositivo y nunca se envía a ningún servidor, ni a Google ni al " +
        "creador de la app. No entra en la copia de seguridad de Android.",
    "⏳ Se guarda como mucho 48 horas y se borra solo.",
    "🛑 Puedes desactivarlo cuando quieras: se borra todo lo guardado."
)

@Composable
private fun Card(padded: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
    ) {
        Column(
            modifier = if (padded) Modifier.padding(20.dp) else Modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}
