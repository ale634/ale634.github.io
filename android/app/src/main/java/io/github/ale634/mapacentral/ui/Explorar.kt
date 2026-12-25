package io.github.ale634.mapacentral.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.ale634.mapacentral.lugares.Explorador
import io.github.ale634.mapacentral.lugares.Lugar
import io.github.ale634.mapacentral.lugares.Panel as PanelAbierto
import io.github.ale634.mapacentral.rutas.textoDistancia
import java.util.Locale

/* ---------- Buscador ---------- */
@Composable
fun BarraBusqueda(e: Explorador, enfocado: Boolean, alEnfocar: (Boolean) -> Unit) {
    val teclado = LocalSoftwareKeyboardController.current
    val estilo = TextStyle(color = Color.White, fontFamily = Texto, fontSize = 17.sp)
    LaunchedEffect(e) { snapshotFlow { e.texto }.collect(e::escribir) }
    val buscar = { e.buscar(); teclado?.hide(); Unit }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(50.dp).clip(CircleShape).background(Panel).border(1.dp, if (enfocado) Rosa else Linea, CircleShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Buscar en toda la zona", onClick = buscar), Alignment.Center) {
                Icon(Iconos.Lupa, "Buscar", Modifier.size(22.dp), tint = Suave)
            }
            BasicTextField(
                e.campo, Modifier.weight(1f).onFocusChanged { alEnfocar(it.isFocused) },
                textStyle = estilo, lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(Rosa),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), onKeyboardAction = { buscar() },
                decorator = { campo ->
                    Box(Modifier.heightIn(min = 48.dp), Alignment.CenterStart) {
                        if (e.texto.isEmpty()) Text("Buscar un lugar", style = estilo.copy(color = Suave), maxLines = 1)
                        campo()
                    }
                },
            )
            if (e.texto.isNotEmpty()) Box(Modifier.size(48.dp).clip(CircleShape).clickable { e.campo.clearText() }, Alignment.Center) {
                Icon(Iconos.Cerrar, "Borrar la búsqueda", Modifier.size(20.dp), tint = Suave)
            }
        }
        Boton(Iconos.Estrella, "Mis lugares", tamano = 50.dp, activo = e.panel == PanelAbierto.GUARDADOS) {
            if (e.panel == PanelAbierto.GUARDADOS) e.cerrar() else e.abrir(PanelAbierto.GUARDADOS)
        }
    }
}

@Composable
fun Resultados(e: Explorador, alElegir: (Lugar) -> Unit) {
    if (e.enMapa.isEmpty() && e.enZona.isEmpty() && e.nota.isEmpty()) return
    val forma = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(forma).background(PanelSolido).border(1.dp, Linea, forma)
            .verticalScroll(rememberScrollState()).padding(8.dp),
    ) {
        if (e.enMapa.isNotEmpty()) Subtitulo("En el mapa")
        e.enMapa.forEach { FilaLugar(it, e) { alElegir(it) } }
        if (e.enZona.isNotEmpty()) Subtitulo("En toda la zona")
        e.enZona.forEach { FilaLugar(it, e) { alElegir(it) } }
        if (e.nota.isNotEmpty()) Nota(e.nota, Modifier.padding(8.dp))
    }
}

/* ---------- Categorías ---------- */
@Composable
fun Categorias(e: Explorador) = LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    item { Etiqueta("Lista", null, false) { e.abrir(PanelAbierto.LISTA) } }
    // La elegida va primero, así se ve cuál está puesta
    val orden = e.categorias.todas.sortedByDescending { it.id == e.categoria }
    items(orden, key = { it.id }) { c -> Etiqueta(c.nombre, c.id, c.id == e.categoria) { e.filtrar(c.id) } }
}

@Composable
private fun Etiqueta(texto: String, icono: String?, activa: Boolean, alTocar: () -> Unit) = Row(
    Modifier.height(44.dp).clip(CircleShape)
        .then(if (activa) Modifier.background(Degrade) else Modifier.background(Panel).border(1.dp, Linea, CircleShape))
        .clickable(onClick = alTocar).padding(start = 8.dp, end = 14.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    if (icono == null) Icon(Iconos.Lista, null, Modifier.padding(start = 4.dp).size(20.dp), tint = Color.White) else IconoLugar(icono, 28.dp)
    Text(texto, color = if (activa) Tinta else Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
}

/* ---------- Paneles ---------- */
@Composable
fun PanelFicha(e: Explorador, alIr: (Lugar) -> Unit) {
    val l = e.lugar ?: return
    val abrir = LocalUriHandler.current
    fun ir(u: String) { runCatching { abrir.openUri(u) } }
    val punto = String.format(Locale.ROOT, "%.6f,%.6f", l.lat, l.lon)
    Encabezado(l.nombre, e::cerrar)
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            IconoLugar(l.grupo, 30.dp)
            Text(if (l.marcado) "Punto marcado en el mapa" else e.categorias.tipo(l.sub, l.clase), color = Suave, fontFamily = Texto, fontSize = 16.sp)
        }
        if (l.direccion.isNotEmpty()) Nota(l.direccion)
        Acciones {
            Accion("Cómo llegar", true) { alIr(l) }
            Accion(if (e.esGuardado(l)) "Quitar de guardados" else "Guardar") { e.guardar(l) }
            Accion("Waze") { ir("https://waze.com/ul?ll=$punto&navigate=yes") }
            Accion("Google Maps") { ir("https://www.google.com/maps/dir/?api=1&destination=$punto") }
        }
        when {
            l.marcado -> {}
            e.detalles == null -> Nota("Buscando horarios y contacto…")
            e.detalles!!.isEmpty() -> Nota("OpenStreetMap no tiene horarios ni contacto de este lugar.")
            else -> e.detalles!!.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().then(d.enlace?.let { u -> Modifier.clip(RoundedCornerShape(10.dp)).clickable { ir(u) }.heightIn(min = 44.dp) } ?: Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.nombre, Modifier.width(92.dp), color = Suave, fontFamily = Texto, fontSize = 15.sp)
                    Text(d.valor, Modifier.weight(1f), color = if (d.enlace != null) Cian else Color.White, fontFamily = Texto, fontSize = 16.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}

@Composable
fun PanelLista(e: Explorador) {
    Encabezado(e.categoria?.let(e.categorias::nombre) ?: "Lugares en pantalla", e::cerrar)
    if (e.listaLejos) {
        Nota("Acercá un poco el mapa para ver la lista de lugares.", Modifier.padding(bottom = 12.dp))
        Accion("Acercar", true, e::acercarLista)
    } else if (e.lista.isEmpty()) Nota("No hay lugares de esta categoría en esta zona. Mové el mapa o elegí otra categoría.")
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
        items(e.lista) { (l, d) -> FilaLugar(l, e, textoDistancia(d)) { e.ver(l) } }
    }
}

@Composable
fun PanelGuardados(e: Explorador) {
    Encabezado("Mis lugares", e::cerrar)
    if (e.guardados.isEmpty()) Nota("Todavía no guardaste lugares. Tocá un ícono en el mapa y elegí «Guardar». También podés mantener apretado cualquier punto, por ejemplo tu casa.")
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
        items(e.guardados, key = { it.id }) { FilaLugar(it, e) { e.ver(it) } }
    }
}

@Composable
fun PanelTrafico(e: Explorador) {
    Encabezado("Tráfico", e::cerrar)
    Nota("Tráfico en vivo de Mapbox. Las rutas en auto y la hora de llegada ya lo tienen en cuenta.", Modifier.padding(bottom = 12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pestana("Mostrar", e.trafico) { e.verTrafico(true) }
        Pestana("Ocultar", !e.trafico) { e.verTrafico(false) }
    }
    Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
        for ((c, t) in listOf(0xFF2BDC8C to "Libre", 0xFFFFD23F to "Más lento de lo normal", 0xFFFF8A1F to "Lento", 0xFFFF1F4B to "Parado o cerrado")) {
            Row(Modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.size(30.dp, 7.dp).clip(CircleShape).background(Color(c)))
                Text(t, color = Color.White, fontFamily = Texto, fontSize = 16.sp)
            }
        }
    }
}

/* ---------- Piezas ---------- */
@Composable
fun Encabezado(titulo: String, alCerrar: () -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(titulo, Modifier.weight(1f), color = Color.White, fontFamily = Titulo, fontSize = 25.sp, lineHeight = 33.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Boton(Iconos.Cerrar, "Cerrar", alTocar = alCerrar)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Acciones(contenido: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { contenido() }

@Composable
fun Accion(texto: String, principal: Boolean = false, alTocar: () -> Unit) = Pestana(texto, principal, alTocar)

@Composable
fun Subtitulo(t: String) = Text(t, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), color = RosaClaro, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)

@Composable
fun Nota(t: String, modifier: Modifier = Modifier) = Text(t, modifier, color = Suave, fontFamily = Texto, fontSize = 15.sp, lineHeight = 21.sp)

@Composable
fun IconoLugar(grupo: String, tamano: Dp) = AsyncImage("file:///android_asset/iconos/$grupo.png", null, Modifier.size(tamano))

@Composable
private fun FilaLugar(l: Lugar, e: Explorador, distancia: String = "", alTocar: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = alTocar).padding(8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    IconoLugar(l.grupo, 34.dp)
    Column(Modifier.weight(1f)) {
        Text(l.nombre, color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            l.direccion.ifEmpty { if (l.marcado) "Punto marcado en el mapa" else e.categorias.tipo(l.sub, l.clase) },
            color = Suave, fontFamily = Texto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    if (distancia.isNotEmpty()) Text(distancia, color = Cian, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
}
