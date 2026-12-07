package com.syncro.presentation.home.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.syncro.presentation.components.SkeletonBlock
import com.syncro.presentation.components.SkeletonCircle
import com.syncro.presentation.components.SkeletonLine

/**
 * Inicio mientras carga: la cabecera, la tira de la semana y los bloques de Accesos rápidos y del
 * día (vistazo, tareas y unos eventos del timeline),
 * en gris y con el reflejo. Mismas medidas que lo real, para que al llegar
 * los datos nada se mueva de sitio.
 */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        // Cabecera: saludo, fecha y la foto
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                SkeletonLine(width = 170.dp, height = 28.dp)
                Spacer(Modifier.height(10.dp))
                SkeletonLine(width = 120.dp, height = 14.dp)
            }
            SkeletonCircle(48.dp)
        }

        // Tira de la semana
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(7) {
                SkeletonBlock(Modifier.weight(1f).height(64.dp), RoundedCornerShape(16.dp))
            }
        }

        Spacer(Modifier.height(16.dp))

        // Bloque "Accesos rápidos": cabecera y la fila de botones (cuadro de 52 dp y el nombre)
        SkeletonSection(titleWidth = 170.dp) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(5) {
                    Column(
                        modifier = Modifier.width(76.dp).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SkeletonBlock(Modifier.size(52.dp), RoundedCornerShape(18.dp))
                        Spacer(Modifier.height(6.dp))
                        SkeletonLine(width = 44.dp, height = 12.dp)
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // Bloque del día: dos filas "de un vistazo", la lista de tareas y unos eventos del timeline
        SkeletonSection(titleWidth = 70.dp) {
            repeat(2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonCircle(36.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        SkeletonLine(width = 150.dp, height = 16.dp)
                        Spacer(Modifier.height(6.dp))
                        SkeletonLine(width = 180.dp, height = 12.dp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // Tareas: cabecera, barra de progreso y dos filas (círculo y título)
            SkeletonLine(width = 110.dp, height = 18.dp, modifier = Modifier.padding(horizontal = 16.dp))
            SkeletonBlock(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .height(4.dp),
                RoundedCornerShape(2.dp)
            )
            repeat(2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonCircle(24.dp)
                    Spacer(Modifier.width(16.dp))
                    SkeletonLine(width = 180.dp, height = 16.dp)
                }
            }
            Spacer(Modifier.height(8.dp))

            // Eventos del timeline: hora, punto del raíl y tarjeta
            repeat(3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.width(48.dp).padding(top = 18.dp), horizontalAlignment = Alignment.End) {
                        SkeletonLine(width = 40.dp, height = 12.dp)
                    }
                    Box(Modifier.width(20.dp).padding(top = 19.dp), contentAlignment = Alignment.TopCenter) {
                        SkeletonCircle(10.dp)
                    }
                    Spacer(Modifier.width(8.dp))
                    SkeletonBlock(Modifier.weight(1f).height(96.dp), RoundedCornerShape(20.dp))
                }
            }
        }
    }
}

/**
 * Un bloque de Inicio mientras carga, con las mismas medidas que [HomeSection]: cuadro del icono,
 * título (y subtítulo) y el contenido sobre el mismo fondo suave y redondeado.
 */
@Composable
private fun SkeletonSection(
    titleWidth: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, bottom = 8.dp)
        ) {
            SkeletonBlock(Modifier.size(36.dp), RoundedCornerShape(12.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                SkeletonLine(width = titleWidth, height = 22.dp)
                Spacer(Modifier.height(6.dp))
                SkeletonLine(width = 150.dp, height = 14.dp)
            }
        }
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
