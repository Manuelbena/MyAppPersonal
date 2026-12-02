package com.syncro.presentation.navigation


import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.syncro.presentation.legal.LegalDocumentId

// Usamos una sealed class para representar nuestras rutas de forma segura
sealed class AppScreen(val route: String, val title: String, val icon: ImageVector) {
    object Home : AppScreen("home", "Inicio", Icons.Outlined.Home)
    object Calendar : AppScreen("calendar", "Calendario", Icons.Outlined.DateRange)
    object Savings : AppScreen("savings", "Ahorros", Icons.Outlined.Savings)
    /** El desglose de presupuestos, encima de Ahorros (comparte su ViewModel). */
    object SavingsBudgets : AppScreen("savings/budgets", "Presupuestos", Icons.Outlined.Savings)
    object Assistant : AppScreen("assistant", "Asistente", Icons.Outlined.AutoAwesome)
    object Login : AppScreen("login", "Login", Icons.Outlined.Person)
    object NotesList : AppScreen("notes_list", "Mis Notas", Icons.Outlined.Home)
    object Settings : AppScreen("settings", "Ajustes", Icons.Outlined.Settings)
    /** La guía de inicio: tras el primer inicio de sesión (o desde Ajustes). */
    object Onboarding : AppScreen("onboarding", "Bienvenida", Icons.Outlined.AutoAwesome)
    /** Activar y gestionar el resumen del correo (desde Ajustes y desde su tarjeta en Inicio). */
    object MailDigest : AppScreen("mail_digest", "Resumen del correo", Icons.Outlined.Settings)
    /** Entrenos: rutinas, entreno en curso e historial; con un evento de Deporte se abre con [workoutsRoute]. */
    object Workouts : AppScreen("workouts?eventId={eventId}", "Entrenos", Icons.Outlined.Home)
    /** Un documento legal; se abre con [legalRoute]. */
    object Legal : AppScreen("legal/{doc}", "Legal", Icons.Outlined.Settings)
}

// Lista que usaremos para pintar el menú
val bottomNavItems = listOf(
    AppScreen.Home,
    AppScreen.Calendar,
    AppScreen.Savings,
    AppScreen.Assistant
)
fun legalRoute(document: LegalDocumentId) = "legal/${document.name}"

/** Entrenos; con [eventId], el entreno que se empiece queda unido a ese evento de Deporte. */
fun workoutsRoute(eventId: String? = null) = if (eventId == null) "workouts" else "workouts?eventId=$eventId"
