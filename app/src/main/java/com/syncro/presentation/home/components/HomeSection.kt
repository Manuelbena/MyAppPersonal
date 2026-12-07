package com.syncro.presentation.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Un bloque de Inicio (Accesos rápidos, Hoy, Mi libreta, Estadísticas): cabecera con su icono de
 * color, título y, si hace falta, una acción a la derecha; debajo su contenido sobre un fondo
 * suave y redondeado, para que cada bloque se distinga de un vistazo del siguiente.
 */
@Composable
fun HomeSection(
    title: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    // Siempre hay subtítulo: así todas las cabeceras miden lo mismo y se reconocen igual
    subtitle: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth()) {
        HomeSectionHeader(title, icon, accent, subtitle, action)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f))
                .padding(vertical = 12.dp),
            content = content
        )
    }
}

/**
 * La cabecera de un bloque de Inicio, igual en todos: cuadro del icono de 36 dp, título grande en
 * negrita y subtítulo. Los títulos de dentro de un bloque (p. ej. "Tareas") van un escalón por
 * debajo, para que nunca se confundan con el de un bloque.
 */
@Composable
fun HomeSectionHeader(
    title: String,
    icon: ImageVector,
    accent: Color,
    subtitle: String,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, bottom = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f))
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        action?.invoke()
    }
}

/** Un acceso rápido: icono en su cuadro de color y el nombre debajo. */
data class QuickAction(val label: String, val icon: ImageVector, val color: Color, val onClick: () -> Unit)

/** Los accesos rápidos en una fila que se desliza si no caben (con la letra grande del sistema). */
@Composable
fun QuickActionsRow(actions: List<QuickAction>, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
    ) {
        actions.forEach { action ->
            Surface(
                onClick = action.onClick,
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                modifier = Modifier.width(76.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(action.color.copy(alpha = 0.16f))
                    ) {
                        Icon(action.icon, contentDescription = null, tint = action.color, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(
                        action.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
