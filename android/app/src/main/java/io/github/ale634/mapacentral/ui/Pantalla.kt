package io.github.ale634.mapacentral.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.ale634.mapacentral.mapa.Ambiente
import io.github.ale634.mapacentral.mapa.Mapa
import io.github.ale634.mapacentral.radio.Radio
import kotlinx.coroutines.delay

@Composable
fun Pantalla(mapa: Mapa, ambiente: Ambiente, radio: Radio, alSeguir: () -> Unit) {
    var vistaRadio by rememberSaveable { mutableStateOf(false) }
    var lista by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ambiente.paleta) { mapa.pintar(ambiente.paleta) }
    SideEffect { mapa.vista.keepScreenOn = mapa.siguiendo || vistaRadio }
    LaunchedEffect(radio.aviso) {
        if (radio.aviso != null) { delay(4200); radio.aviso = null }
    }
    BackHandler(vistaRadio) { vistaRadio = false }
    BackHandler(lista) { lista = false }

    BoxWithConstraints(Modifier.fillMaxSize().background(Fondo)) {
        val ancha = maxWidth > maxHeight
        val alto = maxHeight
        AndroidView({ mapa.vista }, Modifier.fillMaxSize())
        if (vistaRadio) VistaRadio(radio, mapa, alTodas = { lista = true }, alMapa = { vistaRadio = false })
        // Oscurece apenas el borde de arriba para que se lean la hora y los íconos del sistema
        if (!vistaRadio) Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color(0x99100926), Color.Transparent))))

        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            if (!vistaRadio) {
                Column(Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(16.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(ambiente.hora, color = Color.White, fontFamily = Titulo, fontSize = 26.sp, lineHeight = 30.sp)
                    if (ambiente.clima.isNotEmpty()) Text(ambiente.clima, color = Suave, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
                Column(Modifier.align(Alignment.TopEnd), Arrangement.spacedBy(10.dp)) {
                    Boton(Iconos.Ubicacion, "Seguir mi ubicación", activo = mapa.siguiendo, alTocar = alSeguir)
                    Boton3d(mapa.en3d, mapa::alternar3d)
                    Boton(Iconos.Norte, "Orientar al norte", Modifier.rotate(-mapa.giro), alTocar = mapa::alNorte)
                }
                Column(
                    Modifier.align(if (ancha) Alignment.BottomStart else Alignment.BottomCenter).widthIn(max = 520.dp),
                    Arrangement.spacedBy(6.dp),
                ) {
                    Creditos()
                    BarraRadio(radio) { vistaRadio = true }
                }
            }
            radio.aviso?.let {
                Text(
                    it,
                    Modifier.align(Alignment.TopCenter).padding(top = 84.dp, start = 24.dp, end = 60.dp).widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(14.dp)).background(PanelSolido).border(1.dp, Rosa, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    color = Color.White, fontFamily = Texto, fontSize = 16.sp,
                )
            }
        }

        AnimatedVisibility(!mapa.listo && !vistaRadio, enter = fadeIn(), exit = fadeOut()) { Carga(mapa) }

        // Fondo que cierra la lista al tocar afuera
        AnimatedVisibility(lista, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(onClickLabel = "Cerrar la lista") { lista = false })
        }
        AnimatedVisibility(
            lista,
            Modifier.align(if (ancha) Alignment.CenterEnd else Alignment.BottomCenter),
            enter = if (ancha) slideInHorizontally { it } else slideInVertically { it },
            exit = if (ancha) slideOutHorizontally { it } else slideOutVertically { it },
        ) {
            val forma = if (ancha) RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            HojaRadio(
                radio, { lista = false },
                (if (ancha) Modifier.width(400.dp).fillMaxHeight() else Modifier.fillMaxWidth().height(alto * .8f))
                    .clip(forma).background(PanelSolido).border(1.dp, Linea, forma),
            )
        }
    }
}

@Composable
private fun Boton3d(activo: Boolean, alTocar: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape)
        .then(if (activo) Modifier.background(Degrade) else Modifier.background(Panel).border(1.dp, Linea, CircleShape))
        .clickable(onClick = alTocar).semantics { contentDescription = "Vista en 3D" },
    contentAlignment = Alignment.Center,
) { Text("3D", color = if (activo) Tinta else Color.White, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 18.sp) }

@Composable
private fun Creditos() {
    val abrir = LocalUriHandler.current
    Text(
        "© OpenStreetMap · OpenFreeMap · OpenMapTiles",
        Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x99100926))
            .clickable { runCatching { abrir.openUri("https://www.openstreetmap.org/copyright") } }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = Suave, fontFamily = Texto, fontSize = 11.sp,
    )
}

@Composable
private fun Carga(mapa: Mapa) = Box(
    Modifier.fillMaxSize().background(
        Brush.verticalGradient(0f to Color(0xFF2A0B4A), .48f to Color(0xFF9C1B6B), .78f to Color(0xFFFF6F61), 1f to Color(0xFFFFB347))
    ),
    contentAlignment = Alignment.Center,
) {
    Column(Modifier.padding(32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Text("CENTRAL", color = Color.White, fontFamily = Titulo, fontSize = 60.sp, lineHeight = 72.sp)
        Text(
            if (mapa.falla) "No pude cargar el mapa. Revisá tu conexión a internet. La radio la podés usar igual cuando vuelva la señal." else "Cargando el mapa…",
            color = Color.White, fontFamily = Texto, fontSize = 17.sp, textAlign = TextAlign.Center,
        )
        if (mapa.falla) Text(
            "Reintentar",
            Modifier.clip(CircleShape).background(Tinta).clickable(onClick = mapa::cargar).padding(horizontal = 28.dp, vertical = 14.dp),
            color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
        )
    }
}
