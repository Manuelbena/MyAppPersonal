package com.syncro.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

/**
 * Lo que hace deslizar una fila hacia un lado: el icono y el texto que aparecen debajo, su color y
 * si la fila se va (borrar) o vuelve a su sitio (completar).
 */
data class SwipeAction(
    val icon: ImageVector,
    val label: String,
    val color: Color,
    val removesItem: Boolean,
    val onAction: () -> Unit
)

/** Lo que hay que deslizar para que cuente; hasta ahí, al soltar vuelve a su sitio. */
private val SWIPE_ACTION_THRESHOLD = 112.dp

/** Lo que espera fuera de la pantalla una fila que se quita antes de volver si sigue ahí. */
private const val REMOVED_RESET_MS = 1_500L

/**
 * Atajo de deslizar en una fila o tarjeta: a la derecha [onSwipeRight] (en Inicio, eliminar) y a la
 * izquierda [onSwipeLeft] (completar). Debajo se ve qué va a pasar y, al pasar el umbral, vibra:
 * se suelta ahí y se hace. Como el gesto lo consume la fila, no cambia de día (ver swipeBetweenDays).
 * Las acciones también están para TalkBack como acciones de la fila.
 */
@Composable
fun SwipeActions(
    onSwipeRight: SwipeAction?,
    onSwipeLeft: SwipeAction?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    // Margen vertical del fondo, para que no asome por el hueco que deja la fila alrededor de la tarjeta
    backgroundInset: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val right by rememberUpdatedState(onSwipeRight)
    val left by rememberUpdatedState(onSwipeLeft)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(0) }
    var armed by remember { mutableStateOf(false) }
    val thresholdPx = with(LocalDensity.current) { SWIPE_ACTION_THRESHOLD.toPx() }

    val showing = when {
        offset.value > 0 -> right
        offset.value < 0 -> left
        else -> null
    }

    Box(
        modifier = modifier
            .onSizeChanged { width = it.width }
            .semantics {
                customActions = listOfNotNull(onSwipeRight, onSwipeLeft).map { action ->
                    CustomAccessibilityAction(action.label) { action.onAction(); true }
                }
            }
    ) {
        if (showing != null) {
            val progress = (abs(offset.value) / thresholdPx).coerceAtMost(1f)
            Row(
                horizontalArrangement = if (offset.value > 0) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .matchParentSize()
                    .padding(vertical = backgroundInset)
                    .clip(shape)
                    .background(showing.color.copy(alpha = 0.15f + 0.85f * progress))
                    .padding(horizontal = 20.dp)
            ) {
                val tint = if (progress >= 1f) Color.White else showing.color
                Icon(showing.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(showing.label, color = tint, fontWeight = FontWeight.Bold)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .pointerInput(Unit) {
                    val threshold = thresholdPx
                    detectHorizontalDragGestures(
                        onDragStart = { armed = false },
                        onHorizontalDrag = { change, amount ->
                            val next = offset.value + amount
                            // Solo hacia los lados que tienen acción
                            val allowed = when {
                                next > 0 -> right != null
                                next < 0 -> left != null
                                else -> true
                            }
                            if (!allowed) return@detectHorizontalDragGestures
                            change.consume()
                            scope.launch { offset.snapTo(next) }
                            val over = abs(next) >= threshold
                            if (over != armed) {
                                armed = over
                                if (over) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDragEnd = {
                            val action = when {
                                offset.value >= threshold -> right
                                offset.value <= -threshold -> left
                                else -> null
                            }
                            scope.launch {
                                if (action != null && action.removesItem) {
                                    // Sale por su lado y luego se quita (vuelve con "Deshacer")
                                    val out = if (offset.value > 0) width.toFloat() else -width.toFloat()
                                    offset.animateTo(out, tween(180))
                                    action.onAction()
                                    // Si al final no se quitó (falló o no se pudo), vuelve a su sitio
                                    delay(REMOVED_RESET_MS)
                                    offset.animateTo(0f)
                                } else {
                                    offset.animateTo(0f)
                                    action?.onAction()
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } }
                    )
                }
        ) {
            content()
        }
    }
}
