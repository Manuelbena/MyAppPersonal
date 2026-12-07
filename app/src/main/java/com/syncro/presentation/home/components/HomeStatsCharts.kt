package com.syncro.presentation.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syncro.domain.model.euros
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val SHORT_DATE = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-ES"))

// region Círculo por categorías

/** Una parte del círculo: su nombre, cuánto es y su color (null = "Otros", en gris). */
internal data class DonutSlice(
    val label: String,
    val value: Float,
    val color: Color?,
    val valueText: String,
    val percent: Int
)

/**
 * Un anillo con una parte por categoría (cada una con el color de su categoría, el mismo que en
 * los eventos) separadas por un hueco fino, el total en el centro y al lado la leyenda con horas y
 * %, que es también su lectura en texto. Tocar una categoría la resalta y pone sus horas en el centro.
 */
@Composable
internal fun CategoryDonut(slices: List<DonutSlice>, centerValue: String, centerLabel: String) {
    val total = slices.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f)
    val otherColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    var selected by remember(slices) { mutableStateOf<Int?>(null) }
    val grow = remember(slices) { Animatable(0f) }
    LaunchedEffect(slices) { grow.animateTo(1f, tween(700)) }
    val description = slices.joinToString(". ") { "${it.label}: ${it.valueText}, ${it.percent} %" }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(132.dp)
                .semantics { contentDescription = description }
        ) {
            Canvas(Modifier.size(132.dp)) {
                val strokeWidth = 18.dp.toPx()
                val inset = strokeWidth / 2 + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                // Hueco entre partes: 2 dp del perímetro, en grados (solo si hay más de una)
                val gap = if (slices.size > 1) (2.dp.toPx() + strokeWidth / 2) / (Math.PI.toFloat() * arcSize.width) * 360f else 0f
                var start = -90f
                slices.forEachIndexed { index, slice ->
                    val sweep = slice.value / total * 360f * grow.value
                    val isSelected = selected == index
                    val dim = selected != null && !isSelected
                    val color = (slice.color ?: otherColor).let { if (dim) it.copy(alpha = it.alpha * 0.35f) else it }
                    val width = if (isSelected) strokeWidth + 6.dp.toPx() else strokeWidth
                    if (sweep - gap > 0.5f) {
                        drawArc(
                            color = color,
                            startAngle = start + gap / 2,
                            sweepAngle = sweep - gap,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = width, cap = StrokeCap.Butt)
                        )
                    }
                    start += sweep
                }
            }
            val shown = selected?.let { slices.getOrNull(it) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    shown?.valueText ?: centerValue,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    shown?.label ?: centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(80.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // Leyenda (siempre: más de una serie) con los valores en texto
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            slices.forEachIndexed { index, slice ->
                val isSelected = selected == index
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f) else Color.Transparent)
                        .clickable { selected = if (isSelected) null else index }
                        .heightIn(min = 36.dp)
                        .padding(horizontal = 6.dp)
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(slice.color ?: otherColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        slice.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${slice.valueText} · ${slice.percent} %",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// endregion

// region Ritmo del mes

/**
 * El ritmo del mes: el gasto acumulado día a día de este mes (línea de color, hasta hoy), el del mes
 * pasado entero (gris) y por dónde acabaría este mes a este ritmo (discontinua). Un solo eje (euros)
 * y la leyenda debajo; tocar el gráfico dice cuánto se llevaba gastado ese día en cada mes.
 */
@Composable
internal fun PaceChart(
    pace: List<Long>,
    previousPace: List<Long>,
    periodDays: Int,
    projectedCents: Long,
    periodStart: LocalDate,
    color: Color
) {
    if (pace.isEmpty() || periodDays < 2) return
    val previousColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val surface = MaterialTheme.colorScheme.surface
    val maxValue = maxOf(pace.last(), previousPace.maxOrNull() ?: 0L, projectedCents).coerceAtLeast(100L).toFloat() * 1.08f
    var selectedDay by remember(pace, previousPace) { mutableStateOf<Int?>(null) }
    val grow = remember(pace) { Animatable(0f) }
    LaunchedEffect(pace) { grow.animateTo(1f, tween(800)) }
    val today = pace.lastIndex

    val caption = selectedDay?.let { day ->
        val date = periodStart.plusDays(day.toLong()).format(SHORT_DATE)
        val now = pace.getOrNull(day)?.let { "este mes ${euros(it)}" }
        val before = previousPace.getOrNull(day)?.let { "el anterior ${euros(it)}" }
        "$date: " + (listOfNotNull(now, before).joinToString(" · ").ifEmpty { "sin datos" })
    } ?: "Toca el gráfico para ver un día"
    Text(
        caption,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 6.dp)
    )

    val description = "Gastado hasta hoy ${euros(pace.last())}; a este ritmo, ${euros(projectedCents)} a fin de mes" +
        (previousPace.lastOrNull()?.let { "; el mes anterior, ${euros(it)}" } ?: "")
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(132.dp)
            .semantics { contentDescription = description }
            .pointerInput(periodDays) {
                detectTapGestures { offset ->
                    val day = (offset.x / size.width * (periodDays - 1)).roundToInt().coerceIn(0, periodDays - 1)
                    selectedDay = if (selectedDay == day) null else day
                }
            }
    ) {
        val top = 8.dp.toPx()
        val bottom = size.height - 2.dp.toPx()
        fun x(day: Int) = day.toFloat() / (periodDays - 1) * size.width
        fun y(cents: Long) = bottom - (cents / maxValue) * (bottom - top) * grow.value
        val line = 2.dp.toPx()

        // Rejilla discreta: la base y la mitad
        drawLine(gridColor, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
        drawLine(
            gridColor, Offset(0f, (top + bottom) / 2), Offset(size.width, (top + bottom) / 2), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        )

        fun pathOf(values: List<Long>) = Path().apply {
            values.forEachIndexed { day, cents ->
                if (day == 0) moveTo(x(day), y(cents)) else lineTo(x(day), y(cents))
            }
        }
        if (previousPace.size > 1) {
            drawPath(pathOf(previousPace.take(periodDays)), previousColor, style = Stroke(line, cap = StrokeCap.Round))
        }
        // Por dónde acabaría a este ritmo
        if (today < periodDays - 1) {
            drawLine(
                color.copy(alpha = 0.55f),
                Offset(x(today), y(pace.last())),
                Offset(x(periodDays - 1), y(projectedCents)),
                line,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            )
        }
        if (pace.size > 1) drawPath(pathOf(pace), color, style = Stroke(line, cap = StrokeCap.Round))
        // Hoy: punto con anillo del color del fondo
        drawCircle(surface, radius = 6.dp.toPx(), center = Offset(x(today), y(pace.last())))
        drawCircle(color, radius = 4.dp.toPx(), center = Offset(x(today), y(pace.last())))

        selectedDay?.let { day ->
            drawLine(gridColor, Offset(x(day), top), Offset(x(day), bottom), 1.dp.toPx())
            pace.getOrNull(day)?.let {
                drawCircle(surface, 6.dp.toPx(), Offset(x(day), y(it)))
                drawCircle(color, 4.dp.toPx(), Offset(x(day), y(it)))
            }
            previousPace.getOrNull(day)?.let {
                drawCircle(surface, 6.dp.toPx(), Offset(x(day), y(it)))
                drawCircle(previousColor.copy(alpha = 1f), 4.dp.toPx(), Offset(x(day), y(it)))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(periodStart.format(SHORT_DATE), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(
            periodStart.plusDays(periodDays - 1L).format(SHORT_DATE),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    // Leyenda: qué es cada línea (el color nunca va solo: el trazo también cambia)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 6.dp)) {
        LegendItem(color, dashed = false, "Este mes")
        if (previousPace.size > 1) LegendItem(previousColor, dashed = false, "Mes anterior")
        if (today < periodDays - 1) LegendItem(color.copy(alpha = 0.55f), dashed = true, "A este ritmo")
    }
}

@Composable
private fun LegendItem(color: Color, dashed: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 18.dp, height = 8.dp)) {
            drawLine(
                color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// endregion
