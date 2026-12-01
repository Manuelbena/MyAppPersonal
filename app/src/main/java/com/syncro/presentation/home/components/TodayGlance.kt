package com.syncro.presentation.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.BudgetLevel
import com.syncro.domain.model.BudgetStatus
import com.syncro.domain.model.HomeSavings
import com.syncro.domain.model.NextUp
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.model.WorkoutSummary
import com.syncro.domain.model.emoji
import com.syncro.domain.model.label
import com.syncro.maildigest.domain.model.MailDigest
import com.syncro.maildigest.domain.model.MailDigestStatus
import com.syncro.maildigest.domain.model.MailItem
import com.syncro.presentation.components.categoryIcon
import com.syncro.presentation.components.toDisplayTime
import com.syncro.presentation.event.formatDuration
import com.syncro.presentation.home.minutesLeftAt
import com.syncro.presentation.savings.formatEuros
import com.syncro.presentation.savings.title
import com.syncro.presentation.theme.Amber500
import com.syncro.presentation.theme.Amber600
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.NotebookFontFamily
import com.syncro.presentation.theme.Rose500
import com.syncro.presentation.theme.Sky500
import com.syncro.presentation.theme.toColor
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * "De un vistazo": lo que antes eran tarjetas encima de la agenda (lo próximo, prioridades, correo,
 * ahorros y la frase del día) son ahora filas finas sobre el fondo, sin bordes ni degradados, con
 * una línea de separación. Cada fila dice lo justo en una línea; lo que tiene detalle se despliega
 * en el sitio o lleva a su pantalla. Así la agenda del día sigue siendo lo que manda.
 */

/** Las filas, separadas por una línea fina alineada con el texto. Sin filas no ocupa nada. */
@Composable
fun GlanceList(rows: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = GLANCE_TEXT_START, end = 24.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
                )
            }
            row()
        }
    }
}

/**
 * Una fila: icono en un círculo suave, título, una línea de detalle y, a la derecha, una flecha
 * (lleva a otro sitio) o un chevron (se despliega [expandedContent]).
 */
@Composable
fun GlanceRow(
    title: String,
    detail: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    emoji: String? = null,
    detailColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    // Un botón a la derecha para resolverlo sin salir de Inicio ("Pasar a hoy")
    action: (@Composable () -> Unit)? = null,
    expandedContent: (@Composable () -> Unit)? = null
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val toggle = if (expandedContent != null) ({ expanded = !expanded }) else onClick
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (toggle != null) Modifier.clickable(role = Role.Button, onClick = toggle) else Modifier)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(GLANCE_ICON)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    icon != null -> Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    emoji != null -> Text(emoji, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.width(GLANCE_GAP))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                detail?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = detailColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            action?.invoke()
            when {
                expandedContent != null -> Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Plegar" else "Desplegar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                onClick != null -> Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (expandedContent != null) {
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(start = GLANCE_TEXT_START, end = 24.dp, bottom = 8.dp)) {
                    expandedContent()
                }
            }
        }
    }
}

// region Filas

/** El evento en curso ("Ahora · quedan 20 min") o, si no hay, el siguiente ("10:00 · en 25 min"). */
@Composable
fun NextUpGlance(nextUp: NextUp, now: LocalDateTime, onEventClick: (SyncroItem.Event) -> Unit) {
    val event = nextUp.current ?: nextUp.next ?: return
    val color = event.categoryColor.toColor()
    val detail = if (event == nextUp.current) {
        "Ahora · quedan ${formatDuration(event.minutesLeftAt(now) ?: 0)}"
    } else {
        "${event.startTime.toDisplayTime()} · ${startsInText(event, now)}"
    }
    GlanceRow(
        title = event.title,
        detail = listOfNotNull(detail, event.location?.takeIf { it.isNotBlank() }).joinToString(" · "),
        accent = color,
        icon = categoryIcon(event.categoryText),
        detailColor = color,
        onClick = { onEventClick(event) }
    )
}

/**
 * "2 tareas atrasadas · Llamar al banco, Enviar informe" con "Pasar a hoy" a mano. Al desplegar,
 * cada una con su día: el círculo la marca como hecha y tocarla abre su detalle (por si alguna no
 * hay que pasarla, se puede mover a otro día o borrar desde ahí).
 */
@Composable
fun OverdueGlance(
    tasks: List<SyncroItem.Task>,
    today: java.time.LocalDate,
    onMoveToToday: () -> Unit,
    onToggle: (SyncroItem.Task) -> Unit,
    onClick: (SyncroItem.Task) -> Unit
) {
    if (tasks.isEmpty()) return
    GlanceRow(
        title = if (tasks.size == 1) "1 tarea atrasada" else "${tasks.size} tareas atrasadas",
        detail = tasks.joinToString(", ") { it.title },
        accent = Amber500,
        emoji = "📌",
        action = {
            TextButton(onClick = onMoveToToday) {
                Text("Pasar a hoy", fontWeight = FontWeight.SemiBold, color = Amber600)
            }
        },
        expandedContent = {
            tasks.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClick(task) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onToggle(task) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = "Marcar como hecha",
                            tint = Amber500,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        task.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        overdueDayLabel(task.date, today),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}

/** "Ayer", "lun 23" o "23 sep" si es de hace más de una semana. */
internal fun overdueDayLabel(date: java.time.LocalDate, today: java.time.LocalDate): String {
    val days = java.time.temporal.ChronoUnit.DAYS.between(date, today)
    return when {
        days == 1L -> "Ayer"
        days < 7 -> date.format(DateTimeFormatter.ofPattern("EEE d", Locale("es", "ES"))).removeSuffix(".").replaceFirstChar { it.uppercase() }
        else -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale("es", "ES"))).removeSuffix(".")
    }
}

/**
 * "Entrenos · 🔥 6 semanas seguidas" con "2 de 3 esta semana · Próximo: Gimnasio, jue 19:00".
 * Cuenta lo marcado como hecho; tocarla abre el próximo entreno (si hay).
 */
@Composable
fun WorkoutGlance(summary: WorkoutSummary, today: java.time.LocalDate, onOpenEvent: (SyncroItem.Event) -> Unit) {
    val accent = Emerald500
    val next = summary.next
    val week = when {
        summary.plannedThisWeek == 0 -> "Ninguno apuntado esta semana"
        summary.doneThisWeek == summary.plannedThisWeek -> "${summary.doneThisWeek} de ${summary.plannedThisWeek} esta semana ✅"
        else -> "${summary.doneThisWeek} de ${summary.plannedThisWeek} esta semana"
    }
    val nextText = next?.let { event ->
        val day = when (event.date) {
            today -> "hoy"
            today.plusDays(1) -> "mañana"
            else -> event.date.format(DateTimeFormatter.ofPattern("EEE", Locale("es", "ES"))).removeSuffix(".")
        }
        val time = if (event.isAllDay) "" else " ${event.startTime.toDisplayTime()}"
        "Próximo: ${event.title}, $day$time"
    }
    GlanceRow(
        title = if (summary.streakWeeks >= MIN_WORKOUT_STREAK_SHOWN) "Entrenos · 🔥 ${summary.streakWeeks} semanas seguidas" else "Entrenos",
        detail = listOfNotNull(week, nextText).joinToString(" · "),
        accent = accent,
        emoji = "🏋️",
        onClick = next?.let { event -> { onOpenEvent(event) } }
    )
}

/** Una racha de una semana no dice nada todavía: se enseña desde dos. */
private const val MIN_WORKOUT_STREAK_SHOWN = 2

/** "Prioridades · 1 de 3 hechas"; al desplegar, las tareas con su círculo para marcarlas. */
@Composable
fun FocusGlance(
    tasks: List<SyncroItem.Task>,
    isToday: Boolean,
    onToggle: (SyncroItem.Task) -> Unit,
    onClick: (SyncroItem.Task) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val done = tasks.count { it.isCompleted }
    GlanceRow(
        title = if (isToday) "Prioridades de hoy" else "Prioridades",
        detail = if (done == tasks.size) "¡Todas hechas! 🎉" else "$done de ${tasks.size} hechas · ${tasks.first { !it.isCompleted }.title}",
        accent = accent,
        emoji = "🎯",
        expandedContent = {
            tasks.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClick(task) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onToggle(task) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (task.isCompleted) "Marcar como pendiente" else "Marcar como hecha",
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        task.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    )
}

/**
 * "Correo · 2 importantes (Ana, BBVA) · 3 para saber"; al desplegar, los correos (tocar uno abre
 * la app de correo). Sin acceso a notificaciones lo dice y lleva a activarlo. Apagado no se ve.
 */
@Composable
fun MailGlance(
    status: MailDigestStatus,
    digest: MailDigest?,
    onOpenMail: (MailItem) -> Unit,
    onFixAccess: () -> Unit
) {
    when (status) {
        MailDigestStatus.DISABLED -> Unit
        MailDigestStatus.NEEDS_ACCESS -> GlanceRow(
            title = "Correo",
            detail = "Falta el acceso a las notificaciones · Activar",
            accent = Amber500,
            emoji = "📬",
            detailColor = Amber500,
            onClick = onFixAccess
        )
        MailDigestStatus.READY -> {
            val mail = digest ?: return
            val hasMails = mail.important.isNotEmpty() || mail.toKnow.isNotEmpty()
            GlanceRow(
                title = "Correo",
                detail = mail.summary,
                accent = Sky500,
                emoji = "📬",
                expandedContent = if (!hasMails) null else ({
                    MailGroup("Importante", mail.important, onOpenMail)
                    MailGroup("Para saber", mail.toKnow, onOpenMail)
                    if (mail.ignoredCount > 0) {
                        Text(
                            "${mail.ignoredCount} " + if (mail.ignoredCount == 1) "promoción ignorada" else "promociones ignoradas",
                            modifier = Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                })
            )
        }
    }
}

/** "Ahorros de octubre · +320,00 €" y, si hay, el presupuesto que va más justo. Lleva a Ahorros. */
@Composable
fun SavingsGlance(savings: HomeSavings, onOpenSavings: () -> Unit) {
    val period = savings.period
    val month = if (period.isCalendarMonth) {
        "de " + period.month.month.getDisplayName(TextStyle.FULL, Locale("es", "ES"))
    } else {
        "· " + period.title()
    }
    val tightest = savings.tightBudgets.firstOrNull()
    val accent = when {
        tightest?.level == BudgetLevel.EXCEEDED -> Rose500
        tightest != null -> Amber500
        savings.balanceCents >= 0 -> Emerald500
        else -> Rose500
    }
    GlanceRow(
        title = "Ahorros $month" + (savings.accountName?.let { " · $it" } ?: ""),
        detail = when {
            !savings.hasMovements -> "Aún no has apuntado nada este mes"
            tightest != null -> "${balanceText(savings.balanceCents)} · ${budgetLine(tightest)}"
            savings.savedCents > 0 -> "${balanceText(savings.balanceCents)} · 🐷 ahorrado ${formatEuros(savings.savedCents)}"
            else -> "${balanceText(savings.balanceCents)} · entra ${formatEuros(savings.incomeCents)}, sale ${formatEuros(savings.expenseCents)}"
        },
        accent = accent,
        emoji = "💶",
        onClick = onOpenSavings
    )
}

/** La frase del día como una línea en cursiva, sin tarjeta. La ✕ la oculta hasta mañana. */
@Composable
fun QuoteLine(quote: String, author: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "«$quote» — $author",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = NotebookFontFamily,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Ocultar la frase de hoy",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// endregion

// region Piezas y textos

@Composable
private fun MailGroup(title: String, mails: List<MailItem>, onOpenMail: (MailItem) -> Unit) {
    if (mails.isEmpty()) return
    Text(
        "$title (${mails.size})",
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    mails.take(MAX_MAILS_PER_GROUP).forEach { mail ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Abrir en ${mail.app.label}") { onOpenMail(mail) }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    mail.sender,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(mail.subject, mail.snippet).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                mail.receivedAt.atZone(ZoneId.systemDefault()).format(MAIL_TIME),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    val more = mails.size - MAX_MAILS_PER_GROUP
    if (more > 0) {
        Text("…y $more más", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "en 25 min", "en 1 h 20 min" o "empieza ya" (redondeando hacia arriba, como el "quedan"). */
internal fun startsInText(event: SyncroItem.Event, now: LocalDateTime): String {
    val minutes = (Duration.between(now, event.date.atTime(event.startTime)).seconds + 59) / 60
    return if (minutes <= 0) "empieza ya" else "en ${formatDuration(minutes)}"
}

/** "+1.234,56 €" o "−45,90 €": el signo dice si el mes va bien o mal. */
internal fun balanceText(cents: Long): String =
    if (cents >= 0) "+${formatEuros(cents)}" else "−${formatEuros(-cents)}"

/** "⚠️ 🛒 Supermercado · 85 % · quedan 45,00 €" o "⛔ 🎉 Ocio · te has pasado 12,00 €". */
internal fun budgetLine(status: BudgetStatus): String {
    val category = "${status.budget.category.emoji} ${status.budget.category.label}"
    return if (status.level == BudgetLevel.EXCEEDED) {
        "⛔ $category · te has pasado ${formatEuros(-status.remainingCents)}"
    } else {
        "⚠️ $category · ${status.percent} % · quedan ${formatEuros(status.remainingCents)}"
    }
}

private val GLANCE_ICON = 36.dp
private val GLANCE_GAP = 14.dp
/** Donde empieza el texto de las filas: ahí se alinean las líneas de separación y lo desplegado. */
private val GLANCE_TEXT_START = 24.dp + GLANCE_ICON + GLANCE_GAP
private const val MAX_MAILS_PER_GROUP = 5
private val MAIL_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

// endregion
