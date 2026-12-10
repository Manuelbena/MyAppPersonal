package com.syncro.presentation.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.syncro.data.preferences.ThemeMode
import com.syncro.domain.model.AppModules
import com.syncro.domain.model.AssistantSettings
import com.syncro.domain.model.HomeSettings
import com.syncro.domain.model.DataLossSummary
import com.syncro.domain.model.DigestSettings
import com.syncro.presentation.components.canAskNotificationPermission
import com.syncro.presentation.components.markNotificationPermissionAsked
import com.syncro.presentation.components.notificationsAllowed
import com.syncro.presentation.components.openNotificationSettings
import com.syncro.presentation.components.SyncroIconButton
import com.syncro.presentation.components.UserAvatar
import com.syncro.presentation.legal.LegalDocumentId
import com.syncro.presentation.components.toDisplayTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLegal: (LegalDocumentId) -> Unit,
    // "Ver la guía de inicio" (Acerca de)
    onOpenOnboarding: () -> Unit = {},
    // "Resumen del correo": pantalla propia, con el aviso de privacidad antes de activarlo
    onOpenMailDigest: () -> Unit = {},
    // Abrir directamente en un apartado (p. ej. "Tus datos" desde el recordatorio de copia del chat)
    initialPage: SettingsPage? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
    aiViewModel: OnDeviceAiViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val onDeviceAi by aiViewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    // El permiso se puede cambiar en los ajustes del sistema: se vuelve a mirar al volver
    var notificationsAllowed by remember { mutableStateOf(context.notificationsAllowed()) }
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = context.notificationsAllowed()
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Si dice que no en el diálogo, se respeta: no se le manda a los ajustes
        notificationsAllowed = granted && context.notificationsAllowed()
    }
    LaunchedEffect(viewModel.messages) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }
    // Tus datos: el usuario elige dónde guardar (móvil, Drive…) o qué copia abrir
    val today = remember { LocalDate.now() }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportMovementsCsv { text -> context.writeText(it, text) } }
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.createBackup { text -> context.writeText(it, text) } }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.restoreBackup { context.readText(it) } }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        SettingsContent(
            state = state,
            notificationsAllowed = notificationsAllowed,
            appVersion = remember { context.appVersion() },
            onBack = onBack,
            onNotificationsToggle = { on ->
                when {
                    !on -> context.openNotificationSettings()
                    // Android 13+: el diálogo del sistema mientras Android deje preguntar
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                        if (context.canAskNotificationPermission()) {
                            context.markNotificationPermissionAsked()
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            // Ya lo denegó y Android no vuelve a mostrar el diálogo: solo queda activarlo allí
                            context.openNotificationSettings()
                        }
                    // Con permiso pero silenciadas en el sistema: solo se pueden activar allí
                    else -> context.openNotificationSettings()
                }
            },
            onDigestChange = viewModel::updateDigest,
            onAssistantChange = viewModel::updateAssistant,
            onHomeChange = viewModel::updateHome,
            onModulesChange = viewModel::updateModules,
            onThemeChange = viewModel::setThemeMode,
            onLogoutClick = viewModel::requestLogout,
            onLogoutConfirm = viewModel::confirmLogout,
            onLogoutDismiss = viewModel::dismissLogout,
            onOpenLegal = onOpenLegal,
            onOpenOnboarding = onOpenOnboarding,
            onOpenMailDigest = onOpenMailDigest,
            onDeviceAi = onDeviceAi,
            onDownloadOnDeviceAi = aiViewModel::download,
            initialPage = initialPage,
            onExportCsv = { csvLauncher.launch("syncro-movimientos-$today.csv") },
            onBackup = { backupLauncher.launch("syncro-copia-$today.json") },
            // Algunos gestores de archivos no reconocen .json y lo marcan como binario o texto
            onRestore = { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/*")) },
            modifier = Modifier.padding(padding)
        )
    }
}

/** Escribe el archivo que eligió el usuario (fuera del hilo principal). */
private suspend fun Context.writeText(uri: Uri, text: String) = withContext(Dispatchers.IO) {
    val stream = contentResolver.openOutputStream(uri, "wt") ?: error("No se pudo abrir el archivo")
    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

/** Lee la copia elegida; una copia de verdad pesa muy poco, así que se rechaza lo enorme. */
private suspend fun Context.readText(uri: Uri): String = withContext(Dispatchers.IO) {
    val stream = contentResolver.openInputStream(uri) ?: error("No se pudo abrir el archivo")
    stream.use { input ->
        val bytes = input.readNBytesCompat(MAX_BACKUP_BYTES + 1)
        require(bytes.size <= MAX_BACKUP_BYTES) { "El archivo es demasiado grande para ser una copia" }
        String(bytes, Charsets.UTF_8)
    }
}

/** Lee como mucho [limit] bytes (readNBytes es de Java 11 y no está en todos los Android). */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024

/** La pantalla sin ViewModel ni sistema, para poder probarla. */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    notificationsAllowed: Boolean,
    appVersion: String,
    onBack: () -> Unit,
    /** Activar pide el permiso; desactivar lleva a los ajustes del sistema (una app no puede quitárselo). */
    onNotificationsToggle: (Boolean) -> Unit,
    onDigestChange: ((DigestSettings) -> DigestSettings) -> Unit,
    onAssistantChange: ((AssistantSettings) -> AssistantSettings) -> Unit,
    onHomeChange: ((HomeSettings) -> HomeSettings) -> Unit = {},
    onModulesChange: ((AppModules) -> AppModules) -> Unit = {},
    onThemeChange: (ThemeMode) -> Unit,
    onLogoutClick: () -> Unit,
    onLogoutConfirm: () -> Unit,
    onLogoutDismiss: () -> Unit,
    onOpenLegal: (LegalDocumentId) -> Unit,
    onOpenOnboarding: () -> Unit = {},
    onOpenMailDigest: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onBackup: () -> Unit = {},
    onRestore: () -> Unit = {},
    // Gemini Nano (Asistente); null en las pruebas y donde no se pregunta a Android
    onDeviceAi: OnDeviceAiUi? = null,
    onDownloadOnDeviceAi: () -> Unit = {},
    initialPage: SettingsPage? = null,
    modifier: Modifier = Modifier
) {
    val digest = state.settings.digest
    val assistant = state.settings.assistant
    val home = state.settings.home
    // Con un módulo apagado se esconden sus ajustes (se guardan tal cual para cuando vuelva)
    val modules = state.settings.modules
    val applied = state.settings.applyModules()
    // Qué hora se está cambiando (mañana o noche)
    var editingMorning by remember { mutableStateOf<Boolean?>(null) }
    var editingPayday by remember { mutableStateOf(false) }
    // Apartado abierto; null = la lista de categorías. Sobrevive a girar la pantalla
    var page by rememberSaveable { mutableStateOf(initialPage) }
    // El botón atrás del móvil vuelve a la lista antes de salir de Ajustes
    BackHandler(enabled = page != null) { page = null }

    Column(modifier = modifier.fillMaxSize()) {
        // Misma cabecera que las demás pantallas: título grande y botón redondo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SyncroIconButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                onClick = { if (page != null) page = null else onBack() },
                contentDescription = "Volver"
            )
            Spacer(Modifier.width(16.dp))
            Text(
                page?.title ?: "Ajustes",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Los apartados entran por la derecha y vuelven por la izquierda, como una página más
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState != null
                (slideInHorizontally(tween(300)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(200)))
            },
            label = "SettingsPage"
        ) { current ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp)
            ) {
                when (current) {
                    null -> {
                        state.user?.let { user ->
                            SettingsCard {
                                ProfileHeader(user.name, user.email, user.photoUrl, onClick = { page = SettingsPage.ACCOUNT })
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        SettingsCard {
                            CategoryRow(SettingsPage.MODULES, modulesSummary(modules)) { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.NOTIFICATIONS, if (notificationsAllowed) "Activadas" else "Desactivadas") { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.DIGEST, digestSummary(digest)) { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.MAIL, "Lo importante de tu correo, cada mañana") { onOpenMailDigest() }
                            SettingsDivider()
                            CategoryRow(SettingsPage.HOME, homeSummary(applied.home, applied.assistant)) { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.ASSISTANT, assistantSummary(applied.assistant, modules)) { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.DATA, "Exportar y copias de seguridad") { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.APPEARANCE, themeLabel(state.themeMode)) { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.LEGAL, "Privacidad, términos y licencias") { page = it }
                            SettingsDivider()
                            CategoryRow(SettingsPage.ABOUT, "Versión $appVersion") { page = it }
                        }
                    }

                    SettingsPage.ACCOUNT -> state.user?.let { user ->
                        SettingsCard {
                            ProfileHeader(user.name, user.email, user.photoUrl, onClick = null)
                        }
                        Spacer(Modifier.height(16.dp))
                        SettingsCard {
                            SettingsRow(
                                title = "Cerrar sesión",
                                subtitle = "Se borran de este móvil los datos de la cuenta",
                                titleColor = MaterialTheme.colorScheme.error,
                                onClick = onLogoutClick,
                                trailing = {
                                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                }
                            )
                        }
                    }

                    SettingsPage.MODULES -> ModulesSettings(modules, onModulesChange, onOpenMailDigest)

                    SettingsPage.NOTIFICATIONS -> SettingsCard {
                        SwitchRow(
                            title = "Recibir notificaciones",
                            subtitle = if (notificationsAllowed) {
                                "Activadas. Para quitarlas te llevo a los ajustes del móvil"
                            } else {
                                "Desactivadas: no te llegará ningún aviso"
                            },
                            checked = notificationsAllowed,
                            onCheckedChange = onNotificationsToggle
                        )
                    }

                    SettingsPage.DIGEST -> SettingsCard {
                        SwitchRow(
                            title = "Resumen de la mañana",
                            subtitle = "Lo que te espera hoy",
                            checked = digest.morningEnabled,
                            onCheckedChange = { on -> onDigestChange { it.copy(morningEnabled = on) } }
                        )
                        if (digest.morningEnabled) {
                            TimeRow("Hora", digest.morningTime) { editingMorning = true }
                        }
                        SettingsDivider()
                        SwitchRow(
                            title = "Resumen de la noche",
                            subtitle = "Cómo ha ido el día y qué hacer con lo pendiente",
                            checked = digest.eveningEnabled,
                            onCheckedChange = { on -> onDigestChange { it.copy(eveningEnabled = on) } }
                        )
                        // La hora de la noche se ve siempre: también marca cuándo acaba el día para el asistente
                        TimeRow("Hora de cierre del día", digest.eveningTime) { editingMorning = false }
                    }

                    // Qué se ve en Inicio: para dejarlo tan limpio como se quiera
                    SettingsPage.HOME -> SettingsCard {
                        SwitchRow(
                            title = "Lo próximo",
                            subtitle = "El evento en curso, el siguiente y cómo van las tareas de hoy",
                            checked = home.showNextUp,
                            onCheckedChange = { on -> onHomeChange { it.copy(showNextUp = on) } }
                        )
                        if (modules.savings) {
                            SettingsDivider()
                            SwitchRow(
                                title = "Ahorros",
                                subtitle = "El balance del mes y si algún presupuesto va justo",
                                checked = assistant.homeSavingsEnabled,
                                onCheckedChange = { on -> onAssistantChange { it.copy(homeSavingsEnabled = on) } }
                            )
                        }
                        SettingsDivider()
                        SwitchRow(
                            title = "Tareas atrasadas",
                            subtitle = "Las de días anteriores sin hacer, para pasarlas a hoy de un toque",
                            checked = home.showOverdue,
                            onCheckedChange = { on -> onHomeChange { it.copy(showOverdue = on) } }
                        )
                        if (modules.workouts) {
                            SettingsDivider()
                            SwitchRow(
                                title = "Entrenos",
                                subtitle = "Los de esta semana y las semanas seguidas entrenando (eventos de Deporte)",
                                checked = home.showWorkouts,
                                onCheckedChange = { on -> onHomeChange { it.copy(showWorkouts = on) } }
                            )
                        }
                        SettingsDivider()
                        SwitchRow(
                            title = "Racha",
                            subtitle = "Los días seguidos con todas tus tareas hechas",
                            checked = home.showStreak,
                            onCheckedChange = { on -> onHomeChange { it.copy(showStreak = on) } }
                        )
                        SettingsDivider()
                        SwitchRow(
                            title = "Huecos libres",
                            subtitle = "El tiempo libre entre eventos, con un + para aprovecharlo",
                            checked = home.showFreeGaps,
                            onCheckedChange = { on -> onHomeChange { it.copy(showFreeGaps = on) } }
                        )
                        SettingsDivider()
                        SwitchRow(
                            title = "Notas",
                            subtitle = "Tus últimas notas, al final de Inicio",
                            checked = home.showNotes,
                            onCheckedChange = { on -> onHomeChange { it.copy(showNotes = on) } }
                        )
                        SettingsDivider()
                        SwitchRow(
                            title = "Estadísticas",
                            subtitle = "Cómo vas en organización, dinero y deporte, al final de Inicio",
                            checked = home.showStats,
                            onCheckedChange = { on -> onHomeChange { it.copy(showStats = on) } }
                        )
                    }

                    SettingsPage.ASSISTANT -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    onDeviceAi?.let { ai ->
                        SettingsCard {
                            OnDeviceAiCard(
                                ui = ai,
                                enabled = assistant.onDeviceAiEnabled,
                                onEnabledChange = { on -> onAssistantChange { it.copy(onDeviceAiEnabled = on) } },
                                onDownload = onDownloadOnDeviceAi
                            )
                        }
                    }
                    SettingsCard {
                        SwitchRow(
                            title = "Frase del día",
                            subtitle = "Cada mañana te escribe una frase para empezar el día con ganas",
                            checked = assistant.dailyQuoteEnabled,
                            onCheckedChange = { on -> onAssistantChange { it.copy(dailyQuoteEnabled = on) } }
                        )
                        SettingsDivider()
                        SwitchRow(
                            title = "Prioridades del día",
                            subtitle = "Cada mañana te pregunta cuáles son tus 3 tareas importantes",
                            checked = assistant.focusEnabled,
                            onCheckedChange = { on -> onAssistantChange { it.copy(focusEnabled = on) } }
                        )
                        SettingsDivider()
                        SwitchRow(
                            title = "Repaso de pendientes",
                            subtitle = "Te pregunta qué hacer con las tareas que se quedaron sin hacer",
                            checked = assistant.leftoversEnabled,
                            onCheckedChange = { on -> onAssistantChange { it.copy(leftoversEnabled = on) } }
                        )
                        if (modules.savings) {
                            SettingsDivider()
                            SwitchRow(
                                title = "Avisos de presupuesto",
                                subtitle = "Te avisa al llegar al 80 % de un presupuesto y si te pasas",
                                checked = assistant.budgetAlertsEnabled,
                                onCheckedChange = { on -> onAssistantChange { it.copy(budgetAlertsEnabled = on) } }
                            )
                        }
                        SettingsDivider()
                        SwitchRow(
                            title = "Solapes y días a tope",
                            subtitle = "Te avisa si se te pisan eventos o si un día vas muy cargado",
                            checked = assistant.dayLoadEnabled,
                            onCheckedChange = { on -> onAssistantChange { it.copy(dayLoadEnabled = on) } }
                        )
                        if (modules.workouts) {
                            SettingsDivider()
                            SwitchRow(
                                title = "Entrenos",
                                subtitle = "Cuenta tus entrenos de la semana y te anima si llevas días sin moverte",
                                checked = assistant.workoutsEnabled,
                                onCheckedChange = { on -> onAssistantChange { it.copy(workoutsEnabled = on) } }
                            )
                        }
                        SettingsDivider()
                        SwitchRow(
                            title = "Replanificar la semana",
                            subtitle = "Los lunes te propone pasar tareas de los días a tope a los más tranquilos",
                            checked = assistant.replanEnabled,
                            onCheckedChange = { on -> onAssistantChange { it.copy(replanEnabled = on) } }
                        )
                        SettingsDivider()
                        SwitchRow(
                            title = "Cosas grandes",
                            subtitle = "Te pregunta cómo vas con lo que se acerca y tiene varias subtareas (una mudanza, un viaje)",
                            checked = assistant.followUpsEnabled,
                            onCheckedChange = { on -> onAssistantChange { it.copy(followUpsEnabled = on) } }
                        )
                        if (modules.savings) {
                            SettingsDivider()
                            SwitchRow(
                                title = "Suscripciones y cargos fijos",
                                subtitle = "Te dice cuánto pagas cada mes sin darte cuenta y si sigues usando cada suscripción",
                                checked = assistant.leaksEnabled,
                                onCheckedChange = { on -> onAssistantChange { it.copy(leaksEnabled = on) } }
                            )
                            SettingsDivider()
                            SettingsRow(
                                title = "Día de nómina",
                                subtitle = "El día que cobras te ayuda a organizar el dinero del mes",
                                onClick = { editingPayday = true },
                                trailing = {
                                    Text(
                                        paydayLabel(assistant.paydayDay),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            )
                        }
                    }
                    }

                    SettingsPage.DATA -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsCard {
                            SettingsRow(
                                title = "Exportar ingresos y gastos",
                                subtitle = "Un archivo CSV para abrir en Excel o Google Sheets",
                                onClick = onExportCsv,
                                trailing = { DataActionIcon(Icons.Outlined.FileDownload) }
                            )
                            SettingsDivider()
                            SettingsRow(
                                title = "Hacer copia de seguridad",
                                subtitle = "Notas, ingresos, gastos, presupuestos, rutinas y entrenos en un archivo. Guárdalo en Drive o en tu móvil",
                                onClick = onBackup,
                                trailing = { DataActionIcon(Icons.Outlined.Backup) }
                            )
                            SettingsDivider()
                            SettingsRow(
                                title = "Restaurar una copia",
                                subtitle = "No borra nada: añade lo que falte y actualiza lo que ya tienes",
                                onClick = onRestore,
                                trailing = { DataActionIcon(Icons.Outlined.Restore) }
                            )
                        }
                        Text(
                            "Tus tareas y eventos no hace falta copiarlos: ya están en tu cuenta de Google. " +
                                "Las notas, ingresos, gastos, presupuestos, rutinas y entrenos solo están en este móvil.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }

                    SettingsPage.APPEARANCE -> SettingsCard {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("Tema", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(12.dp))
                            val options = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                options.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = state.themeMode == mode,
                                        onClick = { onThemeChange(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(index, options.size)
                                    ) { Text(themeLabel(mode)) }
                                }
                            }
                        }
                    }

                    SettingsPage.LEGAL -> SettingsCard {
                        LegalDocumentId.entries.forEachIndexed { index, doc ->
                            if (index > 0) SettingsDivider()
                            SettingsRow(
                                title = doc.title,
                                subtitle = doc.summary,
                                onClick = { onOpenLegal(doc) },
                                trailing = {
                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            )
                        }
                    }

                    // Tiene pantalla propia (MailDigestScreen); nunca se abre aquí
                    SettingsPage.MAIL -> Unit

                    SettingsPage.ABOUT -> SettingsCard {
                        SettingsRow(title = "Versión", trailing = {
                            Text(appVersion, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        })
                        SettingsDivider()
                        SettingsRow(
                            title = "Ver la guía de inicio",
                            subtitle = "Vuelve a configurar avisos, nómina, asistente y tema en un minuto",
                            onClick = onOpenOnboarding
                        )
                    }
                }
            }
        }
    }

    editingMorning?.let { morning ->
        TimePickerDialog(
            title = if (morning) "Resumen de la mañana" else "Hora de cierre del día",
            initial = if (morning) digest.morningTime else digest.eveningTime,
            onDismiss = { editingMorning = null },
            onConfirm = { time ->
                editingMorning = null
                onDigestChange { if (morning) it.copy(morningTime = time) else it.copy(eveningTime = time) }
            }
        )
    }

    if (editingPayday) {
        PaydayDialog(
            initial = assistant.paydayDay,
            onDismiss = { editingPayday = false },
            onConfirm = { day ->
                editingPayday = false
                onAssistantChange { it.copy(paydayDay = day) }
            }
        )
    }

    state.logoutPrompt?.let { loss ->
        LogoutDialog(loss = loss, isLoggingOut = state.isLoggingOut, onConfirm = onLogoutConfirm, onDismiss = onLogoutDismiss)
    }

}

// region Categorías

/** Los apartados de Ajustes: cada uno es una página propia a la que se llega desde la lista. */
enum class SettingsPage(val title: String, val icon: ImageVector) {
    ACCOUNT("Cuenta", Icons.Outlined.AccountCircle),
    /** Qué partes de la app se usan (módulos): lo que se apaga desaparece de toda la app. */
    MODULES("Qué usas", Icons.Outlined.Apps),
    NOTIFICATIONS("Notificaciones", Icons.Outlined.Notifications),
    DIGEST("Resumen del día", Icons.Outlined.WbSunny),
    /** No es un apartado de aquí: abre la pantalla del resumen del correo (con su aviso de privacidad). */
    MAIL("Resumen del correo", Icons.Outlined.Email),
    HOME("Inicio", Icons.Outlined.Home),
    ASSISTANT("Asistente", Icons.Outlined.AutoAwesome),
    DATA("Tus datos", Icons.Outlined.Backup),
    APPEARANCE("Apariencia", Icons.Outlined.Palette),
    LEGAL("Privacidad y legal", Icons.Outlined.Shield),
    ABOUT("Acerca de", Icons.Outlined.Info)
}

private fun digestSummary(digest: DigestSettings): String = listOfNotNull(
    digest.morningTime.toDisplayTime().takeIf { digest.morningEnabled },
    digest.eveningTime.toDisplayTime().takeIf { digest.eveningEnabled }
).joinToString(" · ").ifEmpty { "Desactivado" }

private fun modulesSummary(modules: AppModules): String = listOfNotNull(
    "Tareas y calendario",
    "Ahorros".takeIf { modules.savings },
    "Entrenos".takeIf { modules.workouts }
).joinToString(" · ")

/**
 * Qué partes de la app se usan. Tareas, calendario, notas y asistente no se apagan; Ahorros y
 * Entrenos desaparecen de toda la app sin borrar nada. El resumen del correo tiene su página
 * (con el aviso de privacidad que hay que ver antes de activarlo).
 */
@Composable
private fun ModulesSettings(
    modules: AppModules,
    onModulesChange: ((AppModules) -> AppModules) -> Unit,
    onOpenMailDigest: () -> Unit
) {
    SettingsCard {
        SettingsRow(
            title = "Tareas, calendario, notas y asistente",
            subtitle = "Lo esencial de Syncro: siempre activado",
            onClick = null
        )
        SettingsDivider()
        SwitchRow(
            title = "Ahorros",
            subtitle = "Ingresos, gastos, presupuestos y nómina. Si lo apagas desaparece de toda la app, pero no se borra nada",
            checked = modules.savings,
            onCheckedChange = { on -> onModulesChange { it.copy(savings = on) } }
        )
        SettingsDivider()
        SwitchRow(
            title = "Entrenos",
            subtitle = "Rutinas con series, kg y repeticiones. Si lo apagas desaparece de toda la app, pero no se borra nada",
            checked = modules.workouts,
            onCheckedChange = { on -> onModulesChange { it.copy(workouts = on) } }
        )
        SettingsDivider()
        SettingsRow(
            title = "Resumen del correo",
            subtitle = "Lo importante de tu correo, cada mañana. Se configura en su página",
            onClick = onOpenMailDigest,
            trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null) }
        )
    }
}

private fun assistantSummary(assistant: AssistantSettings, modules: AppModules): String = listOfNotNull(
    "Frase".takeIf { assistant.dailyQuoteEnabled },
    "Prioridades".takeIf { assistant.focusEnabled },
    "Pendientes".takeIf { assistant.leftoversEnabled },
    "Presupuestos".takeIf { assistant.budgetAlertsEnabled },
    "Solapes".takeIf { assistant.dayLoadEnabled },
    "Entrenos".takeIf { assistant.workoutsEnabled },
    "Semana".takeIf { assistant.replanEnabled },
    "Seguimiento".takeIf { assistant.followUpsEnabled },
    "IA en el móvil".takeIf { assistant.onDeviceAiEnabled },
    "Suscripciones".takeIf { assistant.leaksEnabled },
    assistant.paydayDay?.takeIf { modules.savings }?.let { "Nómina día $it" }
).joinToString(" · ").ifEmpty { "Sin preguntas" }

private fun homeSummary(home: HomeSettings, assistant: AssistantSettings): String = listOfNotNull(
    "Lo próximo".takeIf { home.showNextUp },
    "Ahorros".takeIf { assistant.homeSavingsEnabled },
    "Atrasadas".takeIf { home.showOverdue },
    "Entrenos".takeIf { home.showWorkouts },
    "Racha".takeIf { home.showStreak },
    "Huecos".takeIf { home.showFreeGaps },
    "Estadísticas".takeIf { home.showStats },
    "Notas".takeIf { home.showNotes }
).joinToString(" · ").ifEmpty { "Solo tu agenda" }

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "Sistema"
    ThemeMode.LIGHT -> "Claro"
    ThemeMode.DARK -> "Oscuro"
}

/** Botón de una categoría: icono en su cuadro de color, nombre, estado actual y flecha. */
@Composable
private fun CategoryRow(page: SettingsPage, summary: String, onOpen: (SettingsPage) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(page) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(page.icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(page.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Foto, nombre y correo. En la lista lleva a "Cuenta"; dentro de "Cuenta" no se toca. */
@Composable
private fun ProfileHeader(name: String, email: String, photoUrl: String?, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatar(name = name, photoUrl = photoUrl, size = 64.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                name.ifBlank { "Tu cuenta" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Sincronizado con Google Calendar y Tasks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (onClick != null) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// endregion

// region Piezas

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    titleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = titleColor)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.let {
            Spacer(Modifier.width(12.dp))
            it()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // Toda la fila activa el interruptor, no solo el botón
    SettingsRow(
        title = title,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    )
}

@Composable
private fun TimeRow(title: String, time: LocalTime, onClick: () -> Unit) {
    SettingsRow(
        title = title,
        onClick = onClick,
        trailing = {
            Text(
                time.toDisplayTime(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(title: String, initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Elegir el día de cobro: "No tengo nómina" (lo de fábrica: sin trabajo aún, autónomos…) o un día
 * del 1 al 31. En los meses más cortos se usa el último día.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaydayDialog(initial: Int?, onDismiss: () -> Unit, onConfirm: (Int?) -> Unit) {
    var selected by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Qué día cobras la nómina?") },
        text = {
            // Con scroll: en un móvil pequeño los 31 días podrían no caber
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.RadioButton) { selected = null },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected == null, onClick = { selected = null })
                    Column {
                        Text("No tengo nómina", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Si aún no trabajas o no cobras un sueldo fijo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..31).forEach { day ->
                        val isSelected = selected == day
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(role = Role.RadioButton) { selected = day }
                                .semantics { contentDescription = "Día $day" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "$day",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    "Si el mes tiene menos días, será el último día del mes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selected) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun DataActionIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
}

private fun paydayLabel(day: Int?): String = day?.let { "Día $it" } ?: "No tengo"

@Composable
private fun LogoutDialog(loss: DataLossSummary, isLoggingOut: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!isLoggingOut) onDismiss() },
        title = { Text("¿Cerrar sesión?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Se borrarán de este móvil tus tareas, eventos, notas, ingresos, gastos y presupuestos, y el chat del asistente. Lo que ya está en Google volverá al entrar de nuevo.")
                if (loss.unsyncedChanges > 0) {
                    Text(
                        "⚠️ ${changes(loss.unsyncedChanges)} aún sin subir a Google: se perderán.",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (loss.notes > 0) {
                    Text(
                        "⚠️ Las notas solo se guardan en el móvil: perderás ${notes(loss.notes)}.",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (loss.movements > 0) {
                    Text(
                        "⚠️ Los ingresos y gastos solo se guardan en el móvil: perderás ${movements(loss.movements)}.",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (loss.workouts > 0) {
                    Text(
                        "⚠️ Las rutinas y entrenos solo se guardan en el móvil: perderás ${workouts(loss.workouts)}.",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !isLoggingOut) {
                Text("Cerrar sesión", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isLoggingOut) { Text("Cancelar") } }
    )
}

private fun changes(n: Int) = if (n == 1) "Tienes 1 cambio" else "Tienes $n cambios"
private fun notes(n: Int) = if (n == 1) "1 nota" else "$n notas"
private fun movements(n: Int) = if (n == 1) "1 movimiento" else "$n movimientos"
private fun workouts(n: Int) = if (n == 1) "1 rutina o entreno" else "$n rutinas y entrenos"

// endregion

private fun Context.appVersion(): String =
    runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "—"

