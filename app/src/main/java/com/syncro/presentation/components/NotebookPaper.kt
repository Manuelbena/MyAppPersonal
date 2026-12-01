package com.syncro.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncro.presentation.theme.Rose500
import com.syncro.presentation.theme.Sky500

/*
 * Papel de libreta para las notas: renglones horizontales finos, la línea roja del margen y el
 * texto escrito sobre los renglones.
 *
 * Para que cada línea de texto caiga sobre un renglón, todo el texto de la hoja usa el mismo
 * interlineado ([NotebookLineHeight], con la línea centrada y sin recortar arriba ni abajo: cada
 * línea ocupa exactamente un renglón) y los renglones se dibujan con ese mismo paso. Va en sp, no en
 * dp: si el usuario agranda la letra del sistema, los renglones se separan con ella y no se descuadran.
 * Los huecos entre textos de la hoja deben ser 0 o múltiplos de un renglón.
 */

/** Alto de un renglón. */
val NotebookLineHeight: TextUnit = 24.sp

/** Dónde cae el renglón dentro de su línea (desde arriba): justo bajo las letras, como al escribir. */
private const val RULE_POSITION = 0.84f

/** Este estilo ajustado a los renglones de la libreta (mismo interlineado que el paso de los renglones). */
fun TextStyle.onNotebookLines(): TextStyle = copy(
    lineHeight = NotebookLineHeight,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None
    )
)

/** Colores del papel: un poco del color de la nota sobre la superficie, renglones azulados y margen rojo. */
data class NotebookColors(val paper: Color, val rule: Color, val margin: Color)

@Composable
@ReadOnlyComposable
fun notebookColors(noteColor: Color): NotebookColors {
    val surface = MaterialTheme.colorScheme.surface
    return NotebookColors(
        paper = noteColor.copy(alpha = 0.14f).compositeOver(surface),
        rule = Sky500.copy(alpha = 0.28f),
        margin = Rose500.copy(alpha = 0.55f)
    )
}

/**
 * Una hoja de libreta suelta (detalle y editor de notas): al menos [minLines] renglones, que siguen
 * hasta abajo si el contenido es más largo. El texto de [content] debe usar [onNotebookLines].
 */
@Composable
fun NotebookSheet(
    noteColor: Color,
    modifier: Modifier = Modifier,
    minLines: Int = 6,
    content: @Composable ColumnScope.() -> Unit
) {
    val paper = notebookColors(noteColor)
    val minHeight = with(LocalDensity.current) { (NotebookLineHeight * minLines).toDp() } + SHEET_TOP * 2
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = paper.paper,
        border = BorderStroke(1.dp, noteColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .notebookPaper(paper, textTop = SHEET_TOP)
                .padding(start = NotebookTextStart, end = 16.dp, top = SHEET_TOP, bottom = SHEET_TOP),
            content = content
        )
    }
}

private val SHEET_TOP = 12.dp

/** Dónde va la línea del margen; el texto empieza un poco a su derecha ([NotebookTextStart]). */
val NotebookMargin: Dp = 28.dp
val NotebookTextStart: Dp = NotebookMargin + 12.dp

/**
 * Dibuja los renglones (y el margen) detrás del contenido, hasta el final de la hoja.
 * [textTop] es donde empieza la primera línea de texto dentro de este elemento (su padding de
 * arriba): ahí empieza la rejilla.
 */
fun Modifier.notebookPaper(colors: NotebookColors, textTop: Dp, showMargin: Boolean = true): Modifier = drawBehind {
    val step = NotebookLineHeight.toPx()
    val stroke = 1.dp.toPx()
    var y = textTop.toPx() + step * RULE_POSITION
    // Sin renglones pegados al borde de abajo (quedarían cortados por las esquinas redondeadas)
    val last = size.height - 6.dp.toPx()
    while (y < last) {
        drawLine(colors.rule, Offset(0f, y), Offset(size.width, y), stroke)
        y += step
    }
    if (showMargin) {
        val x = NotebookMargin.toPx()
        drawLine(colors.margin, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
    }
}
