package com.syncro.presentation.home.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.HomeStats
import com.syncro.domain.model.MoneyStats
import com.syncro.domain.model.OrganizationStats
import com.syncro.domain.model.SportStats
import com.syncro.domain.model.emoji
import com.syncro.domain.model.euros
import com.syncro.domain.model.formatVolume
import com.syncro.domain.model.label
import com.syncro.presentation.theme.Emerald500
import com.syncro.presentation.theme.Indigo500
import com.syncro.presentation.theme.Pink500
import com.syncro.presentation.theme.toColor
import java.time.format.TextStyle
import java.util.Locale

/** Las tres partes de las estadísticas, cada una con su color (uno solo por gráfico). */
private enum class StatsTab(val title: String, val icon: ImageVector, val color: Color) {
    ORGANIZATION("Organización", Icons.Rounded.Checklist, Indigo500),
    MONEY("Dinero", Icons.Rounded.Euro, Emerald500),
    SPORT("Deporte", Icons.Rounded.FitnessCenter, Pink500)
}

private val SPANISH = Locale.forLanguageTag("es-ES")

/**
 * "Tus estadísticas", al final de Inicio: una pestaña por parte (solo las que tienen algo que
 * contar), con sus cifras principales, cómo va frente a la vez anterior y un gráfico pequeño.
 */
@Composable
fun HomeStatsSection(
    stats: HomeStats,
    modifier: Modifier = Modifier,
    // Sin título cuando va dentro del bloque "Estadísticas" de Inicio, que ya lo pone
    showTitle: Boolean = true
) {
    val tabs = buildList {
        if (stats.organization != null) add(StatsTab.ORGANIZATION)
        if (stats.money != null) add(StatsTab.MONEY)
        if (stats.sport != null) add(StatsTab.SPORT)
    }
    if (tabs.isEmpty()) return
    var selectedName by rememberSaveable { mutableStateOf(tabs.first().name) }
    val selected = tabs.firstOrNull { it.name == selectedName } ?: tabs.first()

    Column(modifier) {
        if (showTitle) {
            Text("Tus estadísticas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Cómo vas esta semana y este mes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
        }
        if (tabs.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEach { tab ->
                    val isSelected = tab == selected
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedName = tab.name },
                        label = { Text(tab.title, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                        leadingIcon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tab.color.copy(alpha = 0.16f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                            selectedLeadingIconColor = tab.color,
                            iconColor = tab.color
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            selectedBorderColor = tab.color.copy(alpha = 0.5f)
                        )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "statsTab"
            ) { tab ->
                Column(Modifier.padding(16.dp)) {
                    when (tab) {
                        StatsTab.ORGANIZATION -> stats.organization?.let { OrganizationPanel(it, tab.color) }
                        StatsTab.MONEY -> stats.money?.let { MoneyPanel(it, tab.color) }
                        StatsTab.SPORT -> stats.sport?.let { SportPanel(it, tab.color) }
                    }
                }
            }
        }
    }
}

// region Paneles

@Composable
private fun OrganizationPanel(stats: OrganizationStats, color: Color) {
    StatTiles(
        listOf(
            StatTile(stats.completionPercent?.let { "$it %" } ?: "—", "tareas hechas", "${stats.tasksDone} de ${stats.tasksTotal}"),
            StatTile("🔥 ${stats.streakDays}", if (stats.streakDays == 1) "día de racha" else "días de racha"),
            StatTile(hoursText(stats.busyMinutes), "con eventos", "${stats.eventCount} eventos")
        )
    )
    val now = stats.completionPercent
    val before = stats.lastWeekPercent
    if (now != null && before != null) {
        val diff = now - before
        Trend(
            diff = diff,
            text = when {
                diff > 0 -> "$diff puntos más que la semana pasada ($before %)"
                diff < 0 -> "${-diff} puntos menos que la semana pasada ($before %)"
                else -> "Igual que la semana pasada"
            },
            upIsGood = true
        )
    }
    if (stats.hoursByCategory.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        ChartLabel("Dónde van tus horas esta semana")
        CategoryDonut(
            slices = stats.hoursByCategory.map { hours ->
                DonutSlice(
                    label = hours.name,
                    value = hours.minutes.toFloat(),
                    color = hours.color?.toColor(),
                    valueText = hoursText(hours.minutes),
                    percent = hours.percent
                )
            },
            centerValue = hoursText(stats.busyMinutes),
            centerLabel = "con eventos"
        )
    }
    Spacer(Modifier.height(16.dp))
    ChartLabel("Tareas por día")
    ColumnChart(
        columns = stats.days.map { day ->
            ChartColumn(
                label = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, SPANISH).uppercase(),
                value = day.done.toFloat(),
                track = day.total.toFloat(),
                highlight = day.date == stats.today,
                detail = "${day.date.dayOfWeek.getDisplayName(TextStyle.FULL, SPANISH).replaceFirstChar { it.uppercase() }}: " +
                    "${day.done} de ${day.total} tareas hechas"
            )
        },
        color = color
    )
}

@Composable
private fun MoneyPanel(stats: MoneyStats, color: Color) {
    StatTiles(
        listOf(
            StatTile(euros(stats.spentToDateCents), "gastado", "${euros(stats.dailyAverageCents)} al día"),
            StatTile(euros(stats.projectedCents), "a fin de mes", "a este ritmo"),
            StatTile(stats.savingsRatePercent?.let { "$it %" } ?: "—", "ahorrado", "de lo que entra")
        )
    )
    stats.changePercent?.let { change ->
        val previous = stats.previousSpentToDateCents ?: 0
        Trend(
            diff = change,
            text = when {
                change > 0 -> "Vas $change % por encima del mes pasado a estas alturas (${euros(previous)})"
                change < 0 -> "Vas ${-change} % por debajo del mes pasado a estas alturas (${euros(previous)})"
                else -> "Vas al mismo ritmo que el mes pasado"
            },
            // Gastar menos es lo bueno
            upIsGood = false
        )
    }
    Spacer(Modifier.height(16.dp))
    ChartLabel("Ritmo del mes · gasto acumulado")
    PaceChart(
        pace = stats.pace,
        previousPace = stats.previousPace,
        periodDays = stats.periodDays,
        projectedCents = stats.projectedCents,
        periodStart = stats.period.start,
        color = color
    )
    val leftover = stats.projectedLeftoverCents
    if (leftover != null && stats.spentToDateCents > 0) {
        Text(
            if (leftover >= 0) "A este ritmo te quedarían ${euros(leftover)} de lo que ha entrado"
            else "A este ritmo gastarías ${euros(-leftover)} más de lo que ha entrado",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
    if (stats.topCategories.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        ChartLabel("En qué se va")
        val max = stats.topCategories.maxOf { it.cents }.coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            stats.topCategories.forEach { total ->
                BarRow(
                    label = "${total.category.emoji} ${total.category.label}",
                    value = "${euros(total.cents)} · ${total.percent} %",
                    fraction = total.cents.toFloat() / max,
                    color = color
                )
            }
        }
    }
}

@Composable
private fun SportPanel(stats: SportStats, color: Color) {
    val thisMonth = stats.months.last()
    StatTiles(
        listOf(
            StatTile(
                "${stats.doneThisMonth}",
                if (stats.doneThisMonth == 1) "entreno este mes" else "entrenos este mes",
                if (thisMonth.planned > 0) "de ${thisMonth.planned} apuntados" else null
            ),
            StatTile(stats.completionPercent?.let { "$it %" } ?: "—", "cumplidos", "de los que tocaban"),
            StatTile("🔥 ${stats.streakWeeks}", if (stats.streakWeeks == 1) "semana seguida" else "semanas seguidas")
        )
    )
    val diff = stats.doneThisMonth - stats.doneLastMonthToDate
    if (stats.doneThisMonth > 0 || stats.doneLastMonthToDate > 0) {
        Trend(
            diff = diff,
            text = when {
                diff > 0 -> "$diff ${if (diff == 1) "entreno" else "entrenos"} más que el mes pasado a estas alturas"
                diff < 0 -> "${-diff} ${if (diff == -1) "entreno" else "entrenos"} menos que el mes pasado a estas alturas"
                else -> "Los mismos entrenos que el mes pasado a estas alturas"
            },
            upIsGood = true
        )
    }
    Spacer(Modifier.height(16.dp))
    ChartLabel("Entrenos por mes · hechos de los apuntados")
    val lastIndex = stats.months.lastIndex
    ColumnChart(
        columns = stats.months.mapIndexed { index, month ->
            val name = month.month.month.getDisplayName(TextStyle.FULL, SPANISH)
            ChartColumn(
                label = month.month.month.getDisplayName(TextStyle.SHORT, SPANISH).trimEnd('.'),
                value = month.done.toFloat(),
                track = month.planned.toFloat(),
                highlight = index == lastIndex,
                detail = "${name.replaceFirstChar { it.uppercase() }}: ${month.done} de ${month.planned} " +
                    (if (month.planned == 1) "entreno" else "entrenos") +
                    (if (month.planned > 0) " (${month.done * 100 / month.planned} %)" else "")
            )
        },
        color = color
    )
    stats.monthlyAverage?.let { average ->
        Text(
            "Tu media: ${formatAverage(average)} entrenos al mes" +
                if (stats.doneThisMonth > average) " · este mes ya la superas 💪" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/** "6", "6,5": la media con un decimal solo si hace falta. */
private fun formatAverage(value: Double): String {
    val tenths = Math.round(value * 10)
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
}

// endregion

// region Piezas

private data class StatTile(val value: String, val label: String, val detail: String? = null)

/** Las cifras principales: el número grande y debajo qué es (en los colores de texto, nunca en el de la serie). */
@Composable
private fun StatTiles(tiles: List<StatTile>) {
    Row(Modifier.fillMaxWidth()) {
        tiles.forEach { tile ->
            Column(Modifier.weight(1f)) {
                Text(
                    tile.value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(tile.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                tile.detail?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

/** Cómo va frente a la vez anterior: flecha y frase (el color dice si es bueno, la frase lo explica). */
@Composable
private fun Trend(diff: Int, text: String, upIsGood: Boolean) {
    val good = if (upIsGood) diff > 0 else diff < 0
    val icon = when {
        diff > 0 -> Icons.AutoMirrored.Rounded.TrendingUp
        diff < 0 -> Icons.AutoMirrored.Rounded.TrendingDown
        else -> Icons.AutoMirrored.Rounded.TrendingFlat
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        Icon(
            icon,
            contentDescription = null,
            tint = when {
                diff == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                good -> Emerald500
                else -> MaterialTheme.colorScheme.error
            },
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ChartLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

/** Una columna: [value] relleno sobre [track] (lo previsto) si lo hay; [detail] se lee al tocarla. */
private data class ChartColumn(
    val label: String,
    val value: Float,
    val track: Float? = null,
    val detail: String,
    /** Hoy o esta semana: su etiqueta va en negrita. */
    val highlight: Boolean = false
)

/**
 * Columnas finas con la punta redondeada y la base recta, sobre la misma línea. Al tocar una se
 * enseña su detalle encima (en un móvil no hay ratón para pasar por encima).
 */
@Composable
private fun ColumnChart(columns: List<ChartColumn>, color: Color) {
    val max = columns.maxOf { maxOf(it.value, it.track ?: 0f) }.coerceAtLeast(1f)
    var selected by remember(columns) { mutableStateOf<Int?>(null) }
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Text(
        selected?.let { columns[it].detail } ?: "Toca una columna para ver el detalle",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    Row(Modifier.fillMaxWidth().height(96.dp)) {
        columns.forEachIndexed { index, column ->
            val fill by animateFloatAsState(column.value / max, label = "column")
            val isSelected = selected == index
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) color.copy(alpha = 0.06f) else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        selected = if (isSelected) null else index
                    }
                    .semantics { contentDescription = column.detail }
            ) {
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .weight(1f)
                        .width(14.dp)
                        .padding(top = 4.dp)
                ) {
                    column.track?.takeIf { it > 0 }?.let { total ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(total / max)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(track)
                        )
                    }
                    if (fill > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fill)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(color)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    column.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected || column.highlight) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/** Una barra horizontal con su nombre a la izquierda y su valor a la derecha (en texto, no en color). */
@Composable
private fun BarRow(label: String, value: String, fraction: Float, color: Color) {
    val width by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "bar")
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        ) {
            if (width > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(width)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(color)
                )
            }
        }
    }
}

/** "14 h", "1 h 30 min", "45 min". */
internal fun hoursText(minutes: Long): String = when {
    minutes <= 0 -> "0 h"
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0L || minutes >= 600 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

// endregion
