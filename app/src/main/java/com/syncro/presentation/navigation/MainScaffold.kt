package com.syncro.presentation.navigation

import android.annotation.SuppressLint
import com.syncro.domain.model.MovementType
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.EaseInOutQuart
import androidx.compose.animation.core.EaseOutQuart
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.syncro.presentation.workouts.WorkoutsScreen
import com.syncro.presentation.workouts.WorkoutCoachBar
import com.syncro.presentation.workouts.WorkoutCoachViewModel
import com.syncro.domain.model.WorkoutCoach
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.Dp
import android.widget.Toast
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.imePadding
import com.syncro.presentation.assistant.AssistantInputMode
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.syncro.presentation.AuthViewModel
import com.syncro.presentation.SessionState
import com.syncro.presentation.assistant.AssistantMainScreen
import com.syncro.presentation.assistant.AssistantViewModel
import com.syncro.presentation.assistant.TrackAssistantOnResume
import com.syncro.presentation.calendar.CalendarScreen
import com.syncro.presentation.components.ProvideWidthClass
import com.syncro.presentation.components.ReadableWidth
import com.syncro.presentation.event.AddEventScreen
import com.syncro.presentation.home.HomeScreen
import com.syncro.presentation.login.LoginScreen
import com.syncro.presentation.notes.NotesListScreen
import com.syncro.presentation.savings.BudgetBreakdownScreen
import com.syncro.presentation.savings.SavingsScreen
import com.syncro.presentation.settings.SettingsPage
import com.syncro.presentation.settings.SettingsScreen
import com.syncro.presentation.onboarding.OnboardingScreen
import com.syncro.presentation.onboarding.OnboardingViewModel
import com.syncro.presentation.legal.LegalDocumentId
import com.syncro.presentation.legal.LegalDocumentScreen
import com.syncro.presentation.maildigest.MailDigestScreen
import com.syncro.data.preferences.ThemeMode
import androidx.compose.foundation.isSystemInDarkTheme
import com.syncro.presentation.theme.SyncroTheme
import com.syncro.presentation.theme.ThemeViewModel

/** Pantallas que se abren "encima" de otra (entran por la derecha) y ocultan la barra inferior. */
private val PAGE_ROUTES = setOf(
    AppScreen.NotesList.route, AppScreen.Settings.route, AppScreen.Legal.route, AppScreen.SavingsBudgets.route,
    AppScreen.MailDigest.route, AppScreen.Workouts.route
)

/** Ritmo de las transiciones de página (libreta) y de la barra inferior, que van a la vez. */
private fun <T> pushSpec() = tween<T>(durationMillis = 400, easing = FastOutSlowInEasing)

// Diseño a pantalla completa: la barra inferior flota sobre el contenido, así que el padding del
// Scaffold se ignora a propósito (cada pantalla deja su propio margen inferior)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScaffold(
    // La notificación de pendientes pide abrir el chat del asistente
    openAssistant: Boolean = false,
    onAssistantOpened: () -> Unit = {},
    // Abrir el chat escribiendo o dictando (aviso del día, widget)
    assistantInput: AssistantInputMode? = null,
    onAssistantInputHandled: () -> Unit = {},
    // El "+" del widget pide abrir la hoja de nueva tarea en Inicio
    addTask: Boolean = false,
    onAddTaskOpened: () -> Unit = {},
    // El widget de Ahorros pide abrir Ahorros y, con [addMovement], el formulario de ese tipo
    openSavings: Boolean = false,
    addMovement: MovementType? = null,
    onSavingsOpened: () -> Unit = {},
    themeViewModel: ThemeViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
    // Uno solo para el chat y el número de la barra, así nunca se desincronizan
    assistantViewModel: AssistantViewModel = hiltViewModel(),
    // Decide si se abre la guía de inicio y la comparte con su pantalla
    onboardingViewModel: OnboardingViewModel = hiltViewModel(),
    // Qué módulos se usan (Ajustes > Qué usas): pestaña de Ahorros y accesos a Entrenos
    modulesViewModel: ModulesViewModel = hiltViewModel(),
    // El entreno en curso: su barra (qué toca y el descanso) sale en todas las pantallas
    coachViewModel: WorkoutCoachViewModel = hiltViewModel()
) {
    val themeMode by themeViewModel.themeMode.collectAsState()
    val isDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val session by authViewModel.session.collectAsState()
    val needsOnboarding by onboardingViewModel.needsOnboarding.collectAsState()
    val modules by modulesViewModel.modules.collectAsState()
    val navItems = bottomNavItemsFor(modules)
    val coach by coachViewModel.coach.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(coachViewModel) {
        coachViewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    TrackAssistantOnResume(assistantViewModel)
    val assistantUnread = assistantViewModel.uiState.collectAsState().value?.unreadCount ?: 0
    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    
    val showBottomBar = currentRoute != AppScreen.Login.route &&
                       currentRoute != AppScreen.NotesList.route &&
                       currentRoute != AppScreen.Settings.route &&
                       currentRoute != AppScreen.Legal.route &&
                       currentRoute != AppScreen.SavingsBudgets.route &&
                       currentRoute != AppScreen.MailDigest.route &&
                       currentRoute != AppScreen.Workouts.route &&
                       currentRoute != AppScreen.Onboarding.route
    // En la pantalla del entreno ya se ve todo; con el teclado abierto se aparta como la barra
    val showCoach = coach != null && session is SessionState.LoggedIn && !WindowInsets.isImeVisible &&
        currentRoute != AppScreen.Workouts.route && currentRoute != AppScreen.Login.route && currentRoute != AppScreen.Onboarding.route
    // Lo que ocupa la barra del coach encima de la de navegación (para el "+" y la caja del chat)
    var coachSpace by remember { mutableStateOf(0.dp) }
    val coachExtra = if (showCoach) coachSpace else 0.dp
    // Mientras la barra se oculta con animación, sigue marcando la sección de la que se viene
    var lastBottomRoute by remember { mutableStateOf(currentRoute) }
    // "Apuntar nómina" en el chat: Ahorros abre el formulario de ingreso con la categoría Nómina
    var openSalaryForm by remember { mutableStateOf(false) }
    // Lo que tapa la barra flotante desde abajo: el chat deja su caja de escribir justo encima
    var floatingNavSpace by remember { mutableStateOf(120.dp) }
    // Ingreso o gasto pedido desde el widget de Ahorros: Ahorros abre ese formulario
    var openMovementForm by remember { mutableStateOf<MovementType?>(null) }
    // "Hacer copia" en el chat: Ajustes se abre en "Tus datos"
    var settingsPage by remember { mutableStateOf<SettingsPage?>(null) }
    if (navItems.any { it.route == currentRoute }) lastBottomRoute = currentRoute

    SyncroTheme(darkTheme = isDarkTheme) {
        ProvideWidthClass {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Mientras se lee la sesión no se muestra nada: evita el parpadeo del login
                if (session == SessionState.Loading) return@Box
                // Con sesión, también hay que saber si toca la guía antes de elegir la primera pantalla
                if (session is SessionState.LoggedIn && needsOnboarding == null) return@Box
                // Se decide una sola vez; después, login -> inicio lo gestiona la propia navegación
                val startDestination = remember {
                    when {
                        session !is SessionState.LoggedIn -> AppScreen.Login.route
                        needsOnboarding == true -> AppScreen.Onboarding.route
                        else -> AppScreen.Home.route
                    }
                }
                val navigateToTab: (AppScreen) -> Unit = { screen ->
                    navController.navigate(screen.route) {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                // Entrenos, desde Inicio y Calendario; sin el módulo se les pasa null y no lo ofrecen
                val openWorkouts: (String?) -> Unit = { eventId -> navController.navigate(workoutsRoute(eventId)) }
                // Tras montar el NavHost (los efectos van después de la composición); sin sesión no hay chat
                // Al cerrar sesión (desde Ajustes) se vuelve al login y no se puede volver atrás
                LaunchedEffect(session) {
                    if (session == SessionState.LoggedOut && navController.currentDestination?.route != AppScreen.Login.route) {
                        navController.navigate(AppScreen.Login.route) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    }
                }
                LaunchedEffect(addTask, session) {
                    if (addTask && session is SessionState.LoggedIn) {
                        // En frío (desde el widget o un aviso) el NavHost aún no tiene grafo: se espera a que lo tenga
                        navController.currentBackStackEntryFlow.first()
                        if (navController.currentDestination?.route == AppScreen.Home.route) return@LaunchedEffect
                        navigateToTab(AppScreen.Home)
                    }
                }
                LaunchedEffect(openSavings, addMovement, session) {
                    if ((openSavings || addMovement != null) && session is SessionState.LoggedIn) {
                        navController.currentBackStackEntryFlow.first()
                        // Con Ahorros apagado el widget no abre nada (sus datos siguen ahí si se vuelve a encender)
                        if (modules.savings) {
                            addMovement?.let { openMovementForm = it }
                            navigateToTab(AppScreen.Savings)
                        }
                        onSavingsOpened()
                    }
                }
                LaunchedEffect(openAssistant, assistantInput, session) {
                    if ((openAssistant || assistantInput != null) && session is SessionState.LoggedIn) {
                        navController.currentBackStackEntryFlow.first()
                        navigateToTab(AppScreen.Assistant)
                        onAssistantOpened()
                    }
                }

                Scaffold(
                    bottomBar = {
                        // Entra y sale deslizándose al ritmo de la pantalla, en vez de aparecer de golpe
                        AnimatedVisibility(
                            // Con el teclado abierto (escribiendo en el chat, una tarea…) la barra se aparta
                            visible = showBottomBar && !WindowInsets.isImeVisible,
                            enter = slideInVertically(pushSpec()) { it } + fadeIn(pushSpec()),
                            exit = slideOutVertically(pushSpec()) { it } + fadeOut(pushSpec())
                        ) {
                            // En tablet no se estira de lado a lado: queda centrada con el ancho de un móvil
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                FloatingBottomNav(
                                    items = navItems,
                                    currentRoute = lastBottomRoute,
                                    badges = mapOf(AppScreen.Assistant.route to assistantUnread),
                                    onItemClick = navigateToTab,
                                    modifier = Modifier.widthIn(max = 560.dp),
                                    onOccupiedHeight = { floatingNavSpace = it }
                                )
                            }
                        }
                    },
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { _ ->
                    // Sin padding a propósito: el contenido va a pantalla completa y la barra flota encima
                    CompositionLocalProvider(LocalCoachBarSpace provides coachExtra) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        // Con el teclado abierto, las pantallas acaban justo encima de él (la ventana no se
                        // desplaza: adjustResize en el manifiesto); los formularios en hojas llevan lo suyo
                        modifier = Modifier.fillMaxSize().imePadding(),
                        enterTransition = {
                            val initialRoute = initialState.destination.route
                            val targetRoute = targetState.destination.route

                            val initialIndex = navItems.indexOfFirst { it.route == initialRoute }
                            val targetIndex = navItems.indexOfFirst { it.route == targetRoute }

                            if (initialRoute in PAGE_ROUTES) {
                                // Volviendo de la libreta: Inicio regresa desde la izquierda
                                slideInHorizontally(pushSpec()) { -it / 4 } + fadeIn(pushSpec())
                            } else if (initialIndex != -1 && targetIndex != -1 && initialIndex != targetIndex) {
                                if (targetIndex > initialIndex) {
                                    slideInHorizontally(
                                        initialOffsetX = { it / 3 },
                                        animationSpec = tween(900, easing = EaseOutQuart)
                                    ) + fadeIn(animationSpec = tween(800, easing = EaseInOutQuart))
                                } else {
                                    slideInHorizontally(
                                        initialOffsetX = { -it / 3 },
                                        animationSpec = tween(900, easing = EaseOutQuart)
                                    ) + fadeIn(animationSpec = tween(800, easing = EaseInOutQuart))
                                }
                            } else {
                                fadeIn(animationSpec = tween(900, easing = EaseInOutQuart)) + 
                                scaleIn(initialScale = 0.95f, animationSpec = tween(900, easing = EaseOutQuart))
                            }
                        },
                        exitTransition = {
                            val initialRoute = initialState.destination.route
                            val targetRoute = targetState.destination.route
                            
                            val initialIndex = navItems.indexOfFirst { it.route == initialRoute }
                            val targetIndex = navItems.indexOfFirst { it.route == targetRoute }

                            if (targetRoute in PAGE_ROUTES) {
                                // Abriendo la libreta: Inicio se aparta un poco hacia la izquierda
                                slideOutHorizontally(pushSpec()) { -it / 4 } + fadeOut(pushSpec())
                            } else if (initialIndex != -1 && targetIndex != -1 && initialIndex != targetIndex) {
                                if (targetIndex > initialIndex) {
                                    slideOutHorizontally(
                                        targetOffsetX = { -it / 3 },
                                        animationSpec = tween(900, easing = EaseOutQuart)
                                    ) + fadeOut(animationSpec = tween(700, easing = EaseInOutQuart))
                                } else {
                                    slideOutHorizontally(
                                        targetOffsetX = { it / 3 },
                                        animationSpec = tween(900, easing = EaseOutQuart)
                                    ) + fadeOut(animationSpec = tween(700, easing = EaseInOutQuart))
                                }
                            } else {
                                fadeOut(animationSpec = tween(700, easing = EaseInOutQuart))
                            }
                        }
                    ) {
                    // Login, ajustes, textos legales y chat son de lectura: en tablet van centrados
                    composable(AppScreen.Login.route) {
                        ReadableWidth {
                            LoginScreen(
                                onOpenLegal = { navController.navigate(legalRoute(it)) },
                                onLoginSuccess = {
                                    // La primera vez, la guía de inicio; después, directamente a Inicio
                                    val next = if (needsOnboarding == true) AppScreen.Onboarding.route else AppScreen.Home.route
                                    navController.navigate(next) {
                                        popUpTo(AppScreen.Login.route) { inclusive = true }
                                    }
                                }
                            )
                        }
                    }
                    // La guía de inicio: al acabar o saltarla se va a Inicio (si se abrió desde Ajustes, se vuelve a él)
                    composable(AppScreen.Onboarding.route) {
                        ReadableWidth {
                            OnboardingScreen(
                                viewModel = onboardingViewModel,
                                onFinished = {
                                    if (!navController.popBackStack(AppScreen.Home.route, inclusive = false)) {
                                        navController.navigate(AppScreen.Home.route) {
                                            popUpTo(AppScreen.Onboarding.route) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }
                    }
                    composable(AppScreen.Home.route) {
                         HomeScreen(
                             onOpenSettings = { navController.navigate(AppScreen.Settings.route) },
                             openQuickTask = addTask && session is SessionState.LoggedIn,
                             onQuickTaskOpened = onAddTaskOpened,
                             onNavigateToNotes = { navController.navigate(AppScreen.NotesList.route) },
                             onNavigateToSavings = { navigateToTab(AppScreen.Savings) },
                             onOpenMailDigest = { navController.navigate(AppScreen.MailDigest.route) },
                             onOpenWorkouts = openWorkouts.takeIf { modules.workouts }
                         )
                    }
                    // Entrenos: una página encima de Inicio o del Calendario (con el evento de Deporte, si viene de uno)
                    composable(
                        AppScreen.Workouts.route,
                        arguments = listOf(navArgument("eventId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                        enterTransition = { slideInHorizontally(pushSpec()) { it } },
                        popExitTransition = { slideOutHorizontally(pushSpec()) { it } }
                    ) { entry ->
                        ReadableWidth(maxWidth = 720.dp) {
                            WorkoutsScreen(
                                eventId = entry.arguments?.getString("eventId"),
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                    // Resumen del correo: una página encima de Inicio o de Ajustes
                    composable(
                        AppScreen.MailDigest.route,
                        enterTransition = { slideInHorizontally(pushSpec()) { it } },
                        popExitTransition = { slideOutHorizontally(pushSpec()) { it } }
                    ) {
                        ReadableWidth {
                            MailDigestScreen(onBack = { navController.popBackStack() })
                        }
                    }
                    // La libreta es una página "encima" de Inicio: entra por la derecha y sale por ella
                    composable(
                        AppScreen.NotesList.route,
                        enterTransition = { slideInHorizontally(pushSpec()) { it } },
                        popExitTransition = { slideOutHorizontally(pushSpec()) { it } }
                    ) {
                        NotesListScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                    // Ajustes, igual que la libreta: una página encima de Inicio
                    composable(
                        AppScreen.Settings.route,
                        enterTransition = { slideInHorizontally(pushSpec()) { it } },
                        popExitTransition = { slideOutHorizontally(pushSpec()) { it } }
                    ) {
                        ReadableWidth {
                            SettingsScreen(
                                onBack = { navController.popBackStack() },
                                onOpenLegal = { navController.navigate(legalRoute(it)) },
                                onOpenOnboarding = {
                                    onboardingViewModel.restart()
                                    navController.navigate(AppScreen.Onboarding.route)
                                },
                                onOpenMailDigest = { navController.navigate(AppScreen.MailDigest.route) },
                                initialPage = remember { settingsPage.also { settingsPage = null } }
                            )
                        }
                    }
                    // Documentos legales: desde Ajustes y desde el inicio de sesión (sin sesión)
                    composable(
                        AppScreen.Legal.route,
                        enterTransition = { slideInHorizontally(pushSpec()) { it } },
                        popExitTransition = { slideOutHorizontally(pushSpec()) { it } }
                    ) { entry ->
                        val document = entry.arguments?.getString("doc")
                            ?.let { name -> LegalDocumentId.entries.firstOrNull { it.name == name } }
                            ?: LegalDocumentId.PRIVACY
                        ReadableWidth {
                            LegalDocumentScreen(documentId = document, onBack = { navController.popBackStack() })
                        }
                    }
                    composable(AppScreen.Calendar.route) {
                         CalendarScreen(onOpenWorkouts = openWorkouts.takeIf { modules.workouts })
                    }
                    composable(AppScreen.Savings.route) {
                        ReadableWidth(maxWidth = 720.dp) {
                            SavingsScreen(
                                openSalaryForm = openSalaryForm,
                                onSalaryFormOpened = { openSalaryForm = false },
                                openMovementForm = openMovementForm,
                                onMovementFormOpened = { openMovementForm = null },
                                onOpenBudgets = { navController.navigate(AppScreen.SavingsBudgets.route) }
                            )
                        }
                    }
                    // El desglose de presupuestos: una página encima de Ahorros con su mismo ViewModel (mismo mes y cuenta)
                    composable(
                        AppScreen.SavingsBudgets.route,
                        enterTransition = { slideInHorizontally(pushSpec()) { it } },
                        popExitTransition = { slideOutHorizontally(pushSpec()) { it } }
                    ) { entry ->
                        val savingsEntry = remember(entry) { navController.getBackStackEntry(AppScreen.Savings.route) }
                        ReadableWidth(maxWidth = 720.dp) {
                            BudgetBreakdownScreen(
                                onBack = { navController.popBackStack() },
                                viewModel = hiltViewModel(savingsEntry)
                            )
                        }
                    }
                    composable(AppScreen.Assistant.route) {
                        // El chat deja su caja de escribir justo encima de la barra flotante (medida, no supuesta)
                        CompositionLocalProvider(LocalFloatingNavSpace provides floatingNavSpace + coachExtra) { ReadableWidth {
                            AssistantMainScreen(
                                viewModel = assistantViewModel,
                                inputMode = assistantInput,
                                onInputModeHandled = onAssistantInputHandled,
                                onOpenBackup = {
                                    settingsPage = SettingsPage.DATA
                                    navController.navigate(AppScreen.Settings.route)
                                },
                                onRegisterSalary = {
                                    openSalaryForm = true
                                    navigateToTab(AppScreen.Savings)
                                }
                            )
                        } }
                    }
                    }
                    }
                }

                // El entreno en curso, en cualquier pantalla (menos la del propio entreno): qué toca y el descanso
                WorkoutCoachHost(
                    coach = coach,
                    visible = showCoach,
                    aboveNav = showBottomBar,
                    navSpace = floatingNavSpace,
                    onCompleteSet = coachViewModel::completeSet,
                    onAdjustRest = coachViewModel::adjustRest,
                    onSkipRest = coachViewModel::skipRest,
                    onOpenWorkout = { navController.navigate(workoutsRoute(null)) },
                    onHeight = { coachSpace = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/**
 * La barra del coach del entreno en curso, flotando justo encima de la barra de navegación (o del
 * borde de abajo en las páginas sin ella). Se queda con el último entreno mientras se va, para que
 * salga con su texto en vez de vaciarse. [onHeight] da lo que ocupa (con su margen) para que el "+"
 * y la caja del chat se aparten.
 */
@Composable
private fun WorkoutCoachHost(
    coach: WorkoutCoach?,
    visible: Boolean,
    aboveNav: Boolean,
    navSpace: Dp,
    onCompleteSet: () -> Unit,
    onAdjustRest: (Long) -> Unit,
    onSkipRest: () -> Unit,
    onOpenWorkout: () -> Unit,
    onHeight: (Dp) -> Unit,
    modifier: Modifier = Modifier
) {
    var shown by remember { mutableStateOf(coach) }
    if (coach != null) shown = coach
    val systemBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom by animateDpAsState(
        targetValue = if (aboveNav) navSpace + 8.dp else systemBar + 12.dp,
        animationSpec = pushSpec(),
        label = "coachBottom"
    )
    val density = LocalDensity.current
    AnimatedVisibility(
        visible = visible && coach != null,
        enter = slideInVertically(pushSpec()) { it } + fadeIn(pushSpec()),
        exit = slideOutVertically(pushSpec()) { it } + fadeOut(pushSpec()),
        modifier = modifier
    ) {
        val current = shown ?: return@AnimatedVisibility
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            WorkoutCoachBar(
                coach = current,
                onCompleteSet = onCompleteSet,
                onAdjustRest = onAdjustRest,
                onSkipRest = onSkipRest,
                onOpenWorkout = onOpenWorkout,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = bottom)
                    .widthIn(max = 560.dp)
                    .onSizeChanged { with(density) { onHeight(it.height.toDp() + 8.dp) } }
            )
        }
    }
}
