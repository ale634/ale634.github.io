package io.github.ale634.mapacentral.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ale634.mapacentral.R

/** Colores y letras de compartido/tema.css. */
val Rosa = Color(0xFFFF3EA5)
val RosaClaro = Color(0xFFFF8FCA)
val Naranja = Color(0xFFFF8A5B)
val Cian = Color(0xFF22E3FF)
val Tinta = Color(0xFF1A0628)
val Fondo = Color(0xFF140B2E)
val Panel = Color(0xE6100926)
val PanelSolido = Color(0xFA100926)
val Linea = Color(0x24FFFFFF)
val Suave = Color(0xFFCBC1E8)
val Degrade = Brush.linearGradient(listOf(Rosa, Naranja))

val Titulo = FontFamily(Font(R.font.anton))
val Condensada = FontFamily(Font(R.font.barlow_condensed, FontWeight.SemiBold))
val Texto = FontFamily(Font(R.font.barlow, FontWeight.Normal), Font(R.font.barlow_semibold, FontWeight.SemiBold))

/** Ícono de 24×24 a partir de un trazo SVG, relleno o en línea. */
private fun icono(trazo: String, lleno: Boolean = false) = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
).addPath(
    pathData = addPathNodes(trazo),
    fill = if (lleno) SolidColor(Color.White) else null,
    stroke = if (lleno) null else SolidColor(Color.White),
    strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

object Iconos {
    val Pantallita = icono("M4 5h16v11H4zM9 20h6M12 16v4")
    val Escuchar = icono("M8 5.5v13l10.5-6.5z", true)
    val Parar = icono("M7 7h10v10H7z", true)
    val Siguiente = icono("M6 5.5v13l8.5-6.5zM16.5 5.5h2.5v13h-2.5z", true)
    val Anterior = icono("M18 5.5v13l-8.5-6.5zM5 5.5h2.5v13H5z", true)
    val Estrella = icono("M12 3.2l2.7 5.6 6.1.8-4.5 4.2 1.1 6-5.4-3-5.4 3 1.1-6-4.5-4.2 6.1-.8z")
    val EstrellaLlena = icono("M12 3.2l2.7 5.6 6.1.8-4.5 4.2 1.1 6-5.4-3-5.4 3 1.1-6-4.5-4.2 6.1-.8z", true)
    val Cerrar = icono("M6 6l12 12M18 6L6 18")
    val Ubicacion = icono("M12 5a7 7 0 1 0 0 14a7 7 0 1 0 0-14zM12 2v3M12 19v3M2 12h3M19 12h3")
    val Lupa = icono("M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13zM15.5 15.5L20.5 20.5")
    val Lista = icono("M4 6.5h.01M4 12h.01M4 17.5h.01M9 6.5h11M9 12h11M9 17.5h11")
    val Trafico = icono("M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM12 7v.01M12 12v.01M12 17v.01")
    val Flecha = icono("M12 2.5l7.5 8.5H15v10.5H9V11H4.5z", true)
    val Rotonda = icono("M12 5a5 5 0 1 0 0 10a5 5 0 1 0 0-10zM12 15v7M16 5.5l3-3M19 2.5h-3.5M19 2.5V6")
    val Bandera = icono("M6 21V4M6 4.5h12l-3 4 3 4H6")
    val Norte = icono("M12 3l6 17-6-4-6 4z", true)
}

@Composable
fun Boton(
    icono: ImageVector, texto: String, modifier: Modifier = Modifier,
    tamano: Dp = 48.dp, activo: Boolean = false, alTocar: () -> Unit,
) = Box(
    modifier.size(tamano).clip(CircleShape)
        .then(if (activo) Modifier.background(Degrade) else Modifier.background(Panel).border(1.dp, Linea, CircleShape))
        .clickable(role = Role.Button, onClick = alTocar),
    contentAlignment = Alignment.Center,
) { Icon(icono, texto, Modifier.size(tamano / 2), tint = if (activo) Tinta else Color.White) }
