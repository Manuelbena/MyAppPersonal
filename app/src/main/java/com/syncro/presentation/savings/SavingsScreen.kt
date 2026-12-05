package com.syncro.presentation.savings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.syncro.domain.model.label
import com.syncro.domain.model.emoji
import com.syncro.domain.model.Budget
import com.syncro.domain.model.MonthMovements
import com.syncro.domain.model.SavingsPeriod
import com.syncro.domain.model.SavingsAccount
import com.syncro.domain.model.SavingsAccounts
import com.syncro.domain.model.ArgbColor
import com.syncro.domain.model.budgetPlan
import com.syncro.domain.model.Movement
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.SavingsTargetProgress
import com.syncro.domain.model.MovementOccurrence
import com.syncro.domain.model.MovementType
import com.syncro.presentation.components.AddFab
import com.syncro.presentation.components.EdgeFades
import com.syncro.presentation.components.LoadingContent
import com.syncro.presentation.components.SkeletonBlock
import com.syncro.presentation.components.SkeletonCircle
import com.syncro.presentation.components.SkeletonLine
import com.syncro.presentation.components.SyncroIconButton
import com.syncro.presentation.event.IconBadge
import com.syncro.presentation.home.components.AddOptionItem
import com.syncro.presentation.home.components.AddOptionsSheet
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.Rose500
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.DocumentScanner
import com.syncro.presentation.theme.Violet500
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SPANISH = Locale("es", "ES")

@Composable
fun SavingsScreen(
    // "Apuntar nómina" desde el asistente: abrir el formulario de ingreso con la categoría Nómina
    openSalaryForm: Boolean = false,
    onSalaryFormOpened: () -> Unit = {},
    // "+ Ingreso" / "− Gasto" del widget: abrir ese formulario
    openMovementForm: MovementType? = null,
    onMovementFormOpened: () -> Unit = {},
    // "Ver desglose" de la tarjeta de presupuestos
    onOpenBudgets: () -> Unit = {},
    viewModel: SavingsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val period by viewModel.currentPeriod.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val targets by viewModel.targets.collectAsState()
    val recurringCharges by viewModel.recurringCharges.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short) }
    }

    SavingsContent(
        period = period,
        movements = state,
        today = viewModel.today,
        snackbarHostState = snackbarHostState,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        openSalaryForm = openSalaryForm,
        onSalaryFormOpened = onSalaryFormOpened,
        openMovementForm = openMovementForm,
        onMovementFormOpened = onMovementFormOpened,
        budgets = budgets,
        onOpenBudgets = onOpenBudgets,
        onShare = { scope.launch { context.shareMovementTicket(it, LocalDateTime.now()) } },
        // Con varias cuentas, el resumen dice de cuál es
        onShareMonth = { scope.launch { context.shareMonthStatement(it, budgets, LocalDateTime.now(), accounts?.takeIf { a -> a.hasSeveral }?.active?.name) } },
        accounts = accounts,
        onSelectAccount = viewModel::selectAccount,
        onSaveAccount = viewModel::saveAccount,
        onDeleteAccount = viewModel::deleteAccount,
        targets = targets,
        recurringCharges = recurringCharges,
        onSaveTarget = viewModel::saveTarget,
        onDeleteTarget = viewModel::deleteTarget
    )
}

/** Qué movimiento se está viendo en detalle: el id y el día (un mensual sale en varios meses). */
private data class SelectedOccurrence(val id: String, val date: LocalDate)

/**
 * Ahorros: el mes con su resumen (ingresos, gastos, balance y tasa de ahorro), sus movimientos
 * por día y el "+" para apuntar uno nuevo. Tocar un movimiento abre su detalle, desde donde se
 * edita, se comparte su ticket (imagen para WhatsApp, etc.) o se borra.
 */
@Composable
fun SavingsContent(
    // El mes que se ve (de nómina a nómina si hay día de nómina); null mientras se lee
    period: SavingsPeriod?,
    movements: MonthMovements?,
    today: LocalDate,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSave: (type: MovementType, amountCents: Long, category: MovementCategory, date: LocalDate, note: String, repeatsMonthly: Boolean, id: String?, targetId: String?) -> Unit,
    onDelete: (id: String) -> Unit,
    onShare: (MovementOccurrence) -> Unit = {},
    onShareMonth: (MonthMovements) -> Unit = {},
    budgets: List<Budget> = emptyList(),
    onOpenBudgets: () -> Unit = {},
    openSalaryForm: Boolean = false,
    onSalaryFormOpened: () -> Unit = {},
    openMovementForm: MovementType? = null,
    onMovementFormOpened: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    // Cuentas de ahorro: la que se ve (en la cabecera) y las demás; null mientras se cargan
    accounts: SavingsAccounts? = null,
    onSelectAccount: (String) -> Unit = {},
    onSaveAccount: (name: String, color: ArgbColor, id: String?) -> Unit = { _, _, _ -> },
    onDeleteAccount: (String) -> Unit = {},
    // Objetivos de ahorro: la tarjeta y los que se ofrecen al apuntar "Ahorro e inversión"
    targets: List<SavingsTargetProgress> = emptyList(),
    onSaveTarget: (name: String, targetCents: Long, emoji: String, id: String?) -> Unit = { _, _, _, _ -> },
    onDeleteTarget: (String) -> Unit = {},
    // Cargos fijos (suscripciones, recibos): cuánto se va cada mes sin darse cuenta
    recurringCharges: com.syncro.domain.model.RecurringCharges? = null
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }
    var formType by remember { mutableStateOf<MovementType?>(null) }
    // Categoría ya elegida al abrir el formulario (la nómina que se apunta desde el asistente)
    var presetCategory by remember { mutableStateOf<MovementCategory?>(null) }
    // Lo leído de la foto de un ticket: el formulario de gasto se abre relleno para revisarlo
    var presetNote by remember { mutableStateOf<String?>(null) }
    var presetAmountCents by remember { mutableStateOf<Long?>(null) }
    var presetDate by remember { mutableStateOf<LocalDate?>(null) }
    var chooseReceiptSource by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val receiptScanner = rememberReceiptScanner(today) { draft ->
        if (draft == null) {
            scope.launch { snackbarHostState.showSnackbar("No he podido leer el ticket. Prueba con más luz o apúntalo a mano.") }
            return@rememberReceiptScanner
        }
        presetCategory = draft.category
        presetNote = draft.merchant
        presetAmountCents = draft.amountCents
        presetDate = draft.date
        formType = MovementType.EXPENSE
        if (draft.amountCents == null) scope.launch { snackbarHostState.showSnackbar("No encuentro el total: escríbelo tú") }
    }
    fun clearPresets() {
        presetCategory = null
        presetNote = null
        presetAmountCents = null
        presetDate = null
    }
    LaunchedEffect(openSalaryForm) {
        if (openSalaryForm) {
            presetCategory = MovementCategory.SALARY
            formType = MovementType.INCOME
            onSalaryFormOpened()
        }
    }
    LaunchedEffect(openMovementForm) {
        openMovementForm?.let {
            presetCategory = null
            formType = it
            onMovementFormOpened()
        }
    }
    // Se guarda el id y no el movimiento para que el detalle refleje los cambios al editarlo
    var selected by remember { mutableStateOf<SelectedOccurrence?>(null) }
    var editing by remember { mutableStateOf<Movement?>(null) }
    // El objetivo que se está creando (Nuevo) o cambiando
    var editingTarget by remember { mutableStateOf<SavingsTarget?>(null) }
    var creatingTarget by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,

        floatingActionButton = { AddFab(onClick = { showAddSheet = true }, contentDescription = "Añadir movimiento") },
        floatingActionButtonPosition = FabPosition.End
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Hasta tener el mes, la cuenta y los movimientos se ve el esqueleto (sin saltos al llegar)
            LoadingContent(
                isReady = period != null && movements != null && accounts != null,
                skeleton = { SavingsSkeleton() }
            ) {
                Column {
                    // Fija: el título y el mes; lo de debajo hace scroll
                    SavingsHeader(period, onPreviousMonth, onNextMonth, accounts?.active) { showAccounts = true }

                    // Igual que en Inicio: el contenido se desvanece bajo la cabecera y sobre la barra
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            // Arriba, aire para que la tarjeta no empiece bajo el degradado; abajo, sitio para la
                            // barra de navegación flotante y el "+"
                            contentPadding = PaddingValues(top = 8.dp, bottom = 180.dp)
                        ) {
                            if (movements != null) {
                                item(key = "summary") { MonthSummaryCard(movements, onShare = { onShareMonth(movements) }) }
                                item(key = "budgets") {
                                    BudgetsCard(plan = movements.budgetPlan(budgets), onSeeBreakdown = onOpenBudgets)
                                }
                                item(key = "targets") {
                                    SavingsTargetsCard(targets, onOpen = { editingTarget = it }, onCreate = { creatingTarget = true })
                                }
                                recurringCharges?.takeIf { it.charges.isNotEmpty() }?.let { charges ->
                                    item(key = "recurring") { RecurringChargesCard(charges) }
                                }

                                if (movements.occurrences.isEmpty()) {
                                    item(key = "empty") { EmptyMonth() }
                                } else {
                                    movements.occurrences.groupBy { it.date }.forEach { (date, dayItems) ->
                                        item(key = "day-$date") { DayHeader(date, today) }
                                        items(dayItems, key = { "${it.movement.id}-${it.date}" }) { occurrence ->
                                            MovementRow(
                                                occurrence = occurrence,
                                                isUpcoming = occurrence.date.isAfter(today),
                                                onClick = { selected = SelectedOccurrence(occurrence.movement.id, occurrence.date) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        EdgeFades()
                    }
                }
            }
        }
    }

    // Los avisos arriba, como en Inicio
    com.syncro.presentation.components.TopSnackbarHost(snackbarHostState)

    if (showAccounts && accounts != null) {
        AccountsSheet(
            accounts = accounts,
            onSelect = onSelectAccount,
            onSave = onSaveAccount,
            onDelete = onDeleteAccount,
            onDismiss = { showAccounts = false }
        )
    }

    if (showAddSheet) {
        AddMovementSheet(
            onDismiss = { showAddSheet = false },
            onScanReceipt = {
                showAddSheet = false
                chooseReceiptSource = true
            },
            onSelect = { type ->
                showAddSheet = false
                formType = type
            }
        )
    }

    if (chooseReceiptSource) {
        AlertDialog(
            onDismissRequest = { chooseReceiptSource = false },
            title = { Text("Leer un ticket") },
            text = { Text("Haz una foto del ticket entero, con luz, o elige una de la galería. Se lee en el móvil: la foto no sale de él.") },
            confirmButton = {
                TextButton(onClick = {
                    chooseReceiptSource = false
                    receiptScanner.takePhoto()
                }) { Text("Hacer foto") }
            },
            dismissButton = {
                TextButton(onClick = {
                    chooseReceiptSource = false
                    receiptScanner.pickPhoto()
                }) { Text("Elegir de la galería") }
            }
        )
    }

    if (receiptScanner.isReading) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Leyendo el ticket…") },
            text = { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        )
    }

    formType?.let { type ->
        MovementSheet(
            type = type,
            today = today,
            presetCategory = presetCategory,
            presetNote = presetNote,
            presetAmountCents = presetAmountCents,
            presetDate = presetDate,
            targets = targets.map { it.target },
            onDismiss = {
                formType = null
                clearPresets()
            },
            onSave = { amountCents, category, date, note, repeatsMonthly, targetId ->
                formType = null
                clearPresets()
                onSave(type, amountCents, category, date, note, repeatsMonthly, null, targetId)
            }
        )
    }

    editing?.let { movement ->
        MovementSheet(
            type = movement.type,
            today = today,
            initial = movement,
            targets = targets.map { it.target },
            onDismiss = { editing = null },
            onSave = { amountCents, category, date, note, repeatsMonthly, targetId ->
                editing = null
                onSave(movement.type, amountCents, category, date, note, repeatsMonthly, movement.id, targetId)
            }
        )
    }

    if (creatingTarget || editingTarget != null) {
        val existing = editingTarget
        SavingsTargetSheet(
            existing = existing,
            onDismiss = {
                creatingTarget = false
                editingTarget = null
            },
            onSave = { name, targetCents, emoji ->
                creatingTarget = false
                editingTarget = null
                onSaveTarget(name, targetCents, emoji, existing?.id)
            },
            onDelete = {
                editingTarget = null
                existing?.let { onDeleteTarget(it.id) }
            }
        )
    }

    selected
        ?.let { sel -> movements?.occurrences?.firstOrNull { it.movement.id == sel.id && it.date == sel.date } }
        ?.let { occurrence ->
            MovementDetailSheet(
                occurrence = occurrence,
                onDismiss = { selected = null },
                onEdit = {
                    selected = null
                    editing = occurrence.movement
                },
                onShare = { onShare(occurrence) },
                onDelete = {
                    selected = null
                    onDelete(occurrence.movement.id)
                }
            )
        }
}

/** Hoja del "+" de Ahorros, con el mismo aspecto que la de "Crear nuevo" de Inicio. */
@Composable
fun AddMovementSheet(onDismiss: () -> Unit, onSelect: (MovementType) -> Unit, onScanReceipt: (() -> Unit)? = null) {
    AddOptionsSheet(title = "Nuevo movimiento", onDismiss = onDismiss) {
        AddOptionItem(
            title = "Nuevo ingreso",
            description = "Nómina, ventas, devoluciones… El dinero que entra.",
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            iconColor = Emerald500,
            onClick = { onSelect(MovementType.INCOME) }
        )

        Spacer(modifier = Modifier.height(16.dp))

        AddOptionItem(
            title = "Nuevo gasto",
            description = "Compras, facturas, suscripciones… El dinero que sale.",
            icon = Icons.AutoMirrored.Rounded.TrendingDown,
            iconColor = Rose500,
            onClick = { onSelect(MovementType.EXPENSE) }
        )

        onScanReceipt?.let { onClick ->
            Spacer(modifier = Modifier.height(16.dp))

            AddOptionItem(
                title = "Leer un ticket",
                description = "Haz una foto y se rellena el gasto: importe, fecha y tienda.",
                icon = Icons.Rounded.DocumentScanner,
                iconColor = Violet500,
                onClick = onClick
            )
        }
    }
}

/**
 * Título y el mes que se ve, con flechas para ir al anterior o al siguiente. Sin margen propio
 * para la barra de estado: ya lo deja el Scaffold de la pantalla (con los dos el hueco de arriba
 * salía doble y la cabecera no quedaba a la altura de las demás).
 */
@Composable
private fun SavingsHeader(
    period: SavingsPeriod?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    account: SavingsAccount?,
    onAccountClick: () -> Unit
) {
    // Misma cabecera que Asistente: título y subtítulo a la izquierda, botones redondos a la derecha
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Ahorros",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                period?.title().orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
            // La cuenta que se ve: tocarla deja cambiar de cuenta o crear otra
            account?.let { AccountSwitcher(it, onClick = onAccountClick, modifier = Modifier.padding(top = 8.dp)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SyncroIconButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                onClick = onPrevious,
                contentDescription = "Mes anterior"
            )
            SyncroIconButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                onClick = onNext,
                contentDescription = "Mes siguiente"
            )
        }
    }
}

/**
 * Resumen del mes como lo vería un banco: el balance en grande, lo que entra y lo que sale, y la
 * tasa de ahorro (qué parte de lo que entra se queda).
 */
@Composable
private fun MonthSummaryCard(movements: MonthMovements, onShare: (() -> Unit)? = null) {
    val balance = movements.balanceCents
    val balanceColor = when {
        balance > 0 -> Emerald500
        balance < 0 -> Rose500
        else -> MaterialTheme.colorScheme.onSurface
    }
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.12f), Color.Transparent)))
                .padding(20.dp)
        ) {
            Text(
                "Balance del mes",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                (if (balance > 0) "+" else if (balance < 0) "−" else "") + formatEuros(kotlin.math.abs(balance)),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = balanceColor
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TotalTile("Ingresos", formatEuros(movements.incomeCents), Emerald500, Modifier.weight(1f))
                TotalTile("Gastos", formatEuros(movements.spendingCents), Rose500, Modifier.weight(1f))
            }
            // Lo apartado a un fondo o la hucha: sale de la cuenta, pero no es gasto, es ahorro
            if (movements.savedCents > 0) {
                Spacer(Modifier.height(12.dp))
                TotalTile(
                    "${MovementCategory.SAVINGS.emoji} ${MovementCategory.SAVINGS.label}",
                    formatEuros(movements.savedCents),
                    MovementCategory.SAVINGS.color,
                    Modifier.fillMaxWidth()
                )
            }
            movements.savingsRatePercent?.let { rate ->
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        rate >= 20 -> "💪 Ahorras el $rate % de lo que ingresas. ¡Muy bien!"
                        rate > 0 -> "Ahorras el $rate % de lo que ingresas. Un buen objetivo es el 20 %."
                        rate == 0 -> "Este mes gastas todo lo que ingresas."
                        else -> "⚠️ Este mes gastas más de lo que ingresas."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            // El extracto del mes (imagen para WhatsApp, etc.); sin movimientos no hay nada que resumir
            if (onShare != null && movements.occurrences.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Compartir resumen del mes", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TotalTile(label: String, amount: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.1f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        Text(
            amount,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private val DAY_HEADER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", SPANISH)

@Composable
private fun DayHeader(date: LocalDate, today: LocalDate) {
    Text(
        when (date) {
            today -> "Hoy"
            today.minusDays(1) -> "Ayer"
            else -> date.format(DAY_HEADER).replaceFirstChar { it.uppercase() }
        },
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp)
    )
}

/**
 * Un movimiento: icono de su categoría, concepto (o la categoría si no tiene), y el importe con
 * signo y color. Los que aún no han llegado este mes (un recibo a final de mes) salen atenuados
 * como "Previsto". También en la hoja de un presupuesto (sin [onClick] ni margen lateral propio).
 */
@Composable
internal fun MovementRow(
    occurrence: MovementOccurrence,
    isUpcoming: Boolean,
    onClick: (() -> Unit)?,
    horizontalPadding: Dp = 24.dp
) {
    val movement = occurrence.movement
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (isUpcoming) 0.6f else 1f)
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(movement.category.icon, movement.category.color)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                movement.note ?: movement.category.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(
                    // La categoría solo si no es ya el título (sin concepto, o "Nómina" en Nómina)
                    movement.category.label.takeIf { movement.note != null && !movement.note.equals(it, ignoreCase = true) },
                    "Cada mes".takeIf { movement.repeatsMonthly },
                    "Previsto".takeIf { isUpcoming }
                ).joinToString(" · ").ifEmpty { if (movement.type == MovementType.INCOME) "Ingreso" else "Gasto" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            formatSignedEuros(movement.amountCents, movement.type),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = movement.type.color
        )
    }
}

@Composable
private fun EmptyMonth() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Savings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Aún no hay movimientos",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Registra tus ingresos y gastos con el botón + para saber cuánto ahorras cada mes.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Ahorros mientras carga: la cabecera con el mes, la tarjeta del resumen, la de presupuestos y unos
 * movimientos, en gris con el reflejo.
 */
@Composable
private fun SavingsSkeleton() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Título, cuenta y el selector del mes
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            SkeletonLine(width = 150.dp, height = 28.dp)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonCircle(36.dp)
                Spacer(Modifier.weight(1f))
                SkeletonLine(width = 130.dp, height = 16.dp)
                Spacer(Modifier.weight(1f))
                SkeletonCircle(36.dp)
            }
        }
        Spacer(Modifier.height(8.dp))
        SkeletonBlock(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(170.dp),
            RoundedCornerShape(24.dp)
        )
        Spacer(Modifier.height(12.dp))
        SkeletonBlock(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(110.dp),
            RoundedCornerShape(24.dp)
        )
        SkeletonLine(width = 90.dp, modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp))
        repeat(3) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonCircle(40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SkeletonLine(width = 140.dp, height = 14.dp)
                    Spacer(Modifier.height(6.dp))
                    SkeletonLine(width = 90.dp, height = 10.dp)
                }
                SkeletonLine(width = 64.dp, height = 14.dp)
            }
        }
    }
}
