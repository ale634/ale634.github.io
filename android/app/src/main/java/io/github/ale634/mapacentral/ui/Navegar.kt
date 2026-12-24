package io.github.ale634.mapacentral.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.rutas.Dibujo
import io.github.ale634.mapacentral.rutas.Guia
import io.github.ale634.mapacentral.rutas.Modo
import io.github.ale634.mapacentral.rutas.Paso
import io.github.ale634.mapacentral.rutas.Punto
import io.github.ale634.mapacentral.rutas.Ruta
import io.github.ale634.mapacentral.rutas.textoDistancia
import io.github.ale634.mapacentral.rutas.textoDuracion
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun llegada(seg: Double) = ZonedDateTime.now(ZoneId.of(Ajustes.ZONA_HORARIA)).plusSeconds(seg.toLong()).let { "%02d:%02d".format(it.hour, it.minute) }

@Composable
fun PanelRuta(guia: Guia, alCerrar: () -> Unit, alIniciar: () -> Unit, alVerPaso: (Punto) -> Unit) {
    val d = guia.destino ?: return
    val r = guia.ruta
    val abrir = LocalUriHandler.current
    val punto = String.format(Locale.ROOT, "%.6f,%.6f", d.lat, d.lon)
    Encabezado(d.nombre, alCerrar)
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Modo.entries.forEach { m -> Pestana(m.texto, m == guia.modo) { guia.cambiarModo(m) } }
        }
        if (guia.calculando) Nota("Calculando la ruta…")
        else if (r == null) {
            Nota("No pude calcular la ruta ahora. Revisá tu conexión.")
            Acciones { Accion("Reintentar", true, guia::reintentar); Accion("Quitar destino") { guia.quitar(); alCerrar() } }
        }
        if (r != null && !guia.calculando) {
            Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.Bottom) {
                Text(textoDuracion(r.segundos), color = Color.White, fontFamily = Titulo, fontSize = 34.sp, lineHeight = 42.sp)
                Text("${textoDistancia(r.distancia)} · llegás ${llegada(r.segundos)}", Modifier.padding(bottom = 6.dp), color = Suave, fontFamily = Texto, fontSize = 16.sp)
            }
            r.demora?.takeIf { guia.modo == Modo.AUTO }?.let {
                Text(
                    if (it < 60) "Tráfico en vivo: sin demoras" else "Tráfico en vivo: ${textoDuracion(it)} más de lo normal",
                    color = if (it < 60) Color(0xFF2BDC8C) else Color(0xFFFFD23F), fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                )
            }
            Acciones {
                Accion(if (guia.navegando) "Volver a la navegación" else "Iniciar", true, alIniciar)
                Accion("Quitar ruta") { guia.quitar(); alCerrar() }
                Accion("Waze") { runCatching { abrir.openUri("https://waze.com/ul?ll=$punto&navigate=yes") } }
            }
            Nota(listOf(if (r.por.isNotEmpty()) "Por ${r.por}." else "", if (guia.desdeMi) "Desde tu ubicación." else "Desde el centro del mapa, porque no pude leer tu ubicación.").filter { it.isNotEmpty() }.joinToString(" "))
            if (guia.otras.isNotEmpty()) {
                Subtitulo("Otros caminos")
                guia.otras.forEach { FilaRuta(it, r) { guia.elegir(it) } }
            }
            Subtitulo("Indicaciones")
            r.pasos.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).clickable { alVerPaso(p.lugar) }.padding(8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Giro(p, 26.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.texto, color = Color.White, fontFamily = Texto, fontSize = 16.sp, lineHeight = 21.sp)
                        if (p.largo > 0) Nota(textoDistancia(p.largo))
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaRuta(otra: Ruta, actual: Ruta, alTocar: () -> Unit) {
    val dif = ((otra.segundos - actual.segundos) / 60).roundToInt()
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(forma).background(Linea).clickable(onClick = alTocar).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${textoDuracion(otra.segundos)} · ${textoDistancia(otra.distancia)}", color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Nota((if (dif == 0) "Mismo tiempo" else "${abs(dif)} min ${if (dif > 0) "más" else "menos"}") + if (otra.por.isNotEmpty()) " · por ${otra.por}" else "")
        }
        Text("Usar", color = RosaClaro, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

/** Cartel de arriba mientras navegás: qué hacer y a cuánto. */
@Composable
fun CartelGiro(guia: Guia, alTocar: () -> Unit) {
    val r = guia.ruta ?: return
    val p = r.pasos[guia.proximo.coerceAtMost(r.pasos.lastIndex)]
    val forma = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(forma).background(PanelSolido).border(2.dp, Rosa, forma).clickable(onClickLabel = "Ver la ruta", onClick = alTocar).padding(14.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Giro(p, 52.dp)
        Column(Modifier.weight(1f)) {
            if (guia.esperando || guia.recalculando) Text(
                if (guia.recalculando) "Recalculando la ruta…" else "Buscando tu ubicación…",
                color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
            ) else {
                Text(textoDistancia(guia.faltaPaso), color = Color.White, fontFamily = Titulo, fontSize = 32.sp, lineHeight = 40.sp)
                Text(p.texto, color = RosaClaro, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Renglón de abajo mientras navegás: cuánto falta. */
@Composable
fun BarraViaje(guia: Guia, alTerminar: () -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(forma).background(Panel).border(1.dp, Linea, forma).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(textoDuracion(guia.faltaSegundos), color = Cian, fontFamily = Titulo, fontSize = 24.sp, lineHeight = 31.sp)
            Text("${textoDistancia(guia.falta)} · llegás ${llegada(guia.faltaSegundos)}", color = Color.White, fontFamily = Texto, fontSize = 15.sp, maxLines = 1)
        }
        Accion("Terminar", alTocar = alTerminar)
    }
}

/** Recordatorio de que hay una ruta marcada, con su panel cerrado. */
@Composable
fun BarraRuta(guia: Guia, alTocar: () -> Unit) {
    val d = guia.destino ?: return
    val forma = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(forma).background(Panel).border(1.dp, Rosa, forma).clickable(onClickLabel = "Ver la ruta", onClick = alTocar).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Icon(Iconos.Bandera, null, Modifier.size(22.dp), tint = RosaClaro)
        Text("Ruta a ${d.nombre}", Modifier.weight(1f), color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        guia.ruta?.let { Text(textoDuracion(it.segundos), color = Cian, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 18.sp) }
    }
}

@Composable
fun Giro(p: Paso, tamano: Dp) = when (p.dibujo) {
    Dibujo.LLEGADA -> Icon(Iconos.Bandera, null, Modifier.size(tamano), tint = RosaClaro)
    Dibujo.ROTONDA -> Icon(Iconos.Rotonda, null, Modifier.size(tamano), tint = RosaClaro)
    Dibujo.FLECHA -> Icon(Iconos.Flecha, null, Modifier.size(tamano).rotate(p.angulo), tint = RosaClaro)
}
