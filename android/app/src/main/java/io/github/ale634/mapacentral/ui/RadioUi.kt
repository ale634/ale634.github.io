package io.github.ale634.mapacentral.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.ale634.mapacentral.radio.Emisora
import io.github.ale634.mapacentral.radio.Estado
import io.github.ale634.mapacentral.radio.Radio
import io.github.ale634.mapacentral.radio.normalizar

@Composable
fun BarraRadio(radio: Radio, alAbrir: () -> Unit) {
    val e = radio.actual
    val suena = radio.estado != Estado.PARADA
    val forma = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(forma).background(Panel).border(1.dp, if (suena) Rosa else Linea, forma)
            .clickable(onClickLabel = "Abrir la lista de emisoras", onClick = alAbrir).padding(8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Logo(e?.nombre ?: "R", e?.logo.orEmpty(), 48.dp)
        Column(Modifier.weight(1f)) {
            Linea1(e?.nombre ?: "Radio", 17)
            Text(
                when {
                    e == null -> "Tocá para elegir una emisora"
                    radio.estado == Estado.SONANDO && radio.cancion.isNotEmpty() -> "♪ " + radio.cancion
                    else -> listOf(radio.estado.texto, e.frecuencia).filter { it.isNotEmpty() }.joinToString(" · ")
                },
                color = if (radio.estado == Estado.SONANDO) Cian else Suave,
                fontFamily = Texto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (e != null) Controles(radio)
    }
}

@Composable
private fun Controles(radio: Radio) {
    val suena = radio.estado != Estado.PARADA
    Boton(Iconos.Anterior, "Emisora anterior", alTocar = radio::anterior)
    Boton(if (suena) Iconos.Parar else Iconos.Escuchar, if (suena) "Parar" else "Escuchar", tamano = 54.dp, activo = true, alTocar = radio::alternar)
    Boton(Iconos.Siguiente, "Emisora siguiente", alTocar = radio::siguiente)
}

@Composable
fun HojaRadio(radio: Radio, alCerrar: () -> Unit, modifier: Modifier) {
    var soloFavoritas by rememberSaveable { mutableStateOf(radio.favoritas.isNotEmpty()) }
    var filtro by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { radio.actualizarLista() }

    val visibles = remember(radio.lista, radio.favoritas, soloFavoritas, filtro) {
        val base = if (soloFavoritas) radio.favoritas.mapNotNull { id -> radio.lista.find { it.id == id } } else radio.lista
        val f = normalizar(filtro.trim())
        if (f.isEmpty()) base else base.filter { f in normalizar("${it.nombre} ${it.info} ${it.frecuencia}") }
    }
    // El clickable vacío evita que un toque acá llegue al fondo y cierre la lista
    Column(modifier.clickable(interactionSource = null, indication = null) {}.imePadding().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("RADIO", Modifier.weight(1f), color = Color.White, fontFamily = Titulo, fontSize = 30.sp, lineHeight = 40.sp)
            Boton(Iconos.Cerrar, "Cerrar", alTocar = alCerrar)
        }
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
            Pestana("Favoritas", soloFavoritas) { soloFavoritas = true }
            Pestana("Todas (${radio.lista.size})", !soloFavoritas) { soloFavoritas = false }
        }
        Buscador(filtro) { filtro = it }
        if (visibles.isEmpty()) Text(
            when {
                radio.lista.isEmpty() && radio.sinLista -> "No pude traer las emisoras. Revisá tu conexión y volvé a abrir la lista."
                radio.lista.isEmpty() -> "Buscando emisoras…"
                filtro.isNotBlank() -> "No encontré emisoras con ese nombre."
                else -> "Todavía no tenés favoritas. Tocá la estrella de una emisora para sumarla acá."
            },
            Modifier.padding(vertical = 20.dp), color = Suave, fontFamily = Texto, fontSize = 16.sp,
        )
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(vertical = 10.dp)) {
            items(visibles, key = { it.id }) { Fila(it, radio) }
        }
    }
}

@Composable
private fun Fila(e: Emisora, radio: Radio) {
    val actual = e.id == radio.actual?.id
    val favorita = e.id in radio.favoritas
    val forma = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(forma)
            .then(if (actual) Modifier.background(Color(0x33FF3EA5)).border(1.dp, Rosa, forma) else Modifier)
            .clickable { if (actual && radio.estado != Estado.PARADA) radio.alternar() else radio.elegir(e) }
            .padding(8.dp).alpha(if (e.id in radio.caidas) .5f else 1f),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Logo(e.nombre, e.logo, 46.dp)
        Column(Modifier.weight(1f)) {
            Linea1(e.nombre, 17)
            val detalle = when {
                e.id in radio.caidas -> "No responde ahora"
                actual -> radio.estado.texto
                else -> e.info.ifEmpty { "Paraguay" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.frecuencia.isNotEmpty()) Text(e.frecuencia, color = Cian, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                Text(detalle, color = if (actual) RosaClaro else Suave, fontFamily = Texto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Boton(
            if (favorita) Iconos.EstrellaLlena else Iconos.Estrella,
            if (favorita) "Quitar de favoritas" else "Agregar a favoritas", activo = favorita,
        ) { radio.marcarFavorita(e) }
    }
}

@Composable
private fun Pestana(texto: String, activa: Boolean, alTocar: () -> Unit) = Box(
    Modifier.heightIn(min = 44.dp).clip(CircleShape)
        .then(if (activa) Modifier.background(Degrade) else Modifier.background(Linea))
        .clickable(onClick = alTocar).padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center,
) { Text(texto, color = if (activa) Tinta else Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }

@Composable
private fun Buscador(valor: String, alCambiar: (String) -> Unit) {
    val estilo = TextStyle(color = Color.White, fontFamily = Texto, fontSize = 17.sp)
    BasicTextField(
        valor, alCambiar, Modifier.fillMaxWidth(), textStyle = estilo, singleLine = true, cursorBrush = SolidColor(Rosa),
        decorationBox = { campo ->
            Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(Linea).padding(horizontal = 14.dp), Alignment.CenterStart) {
                if (valor.isEmpty()) Text("Buscar emisora o ciudad", style = estilo.copy(color = Suave))
                campo()
            }
        },
    )
}

@Composable
private fun Linea1(t: String, tam: Int) = Text(
    t, color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = tam.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/** Logo de la emisora; si no tiene o no carga, queda la inicial. */
@Composable
private fun Logo(nombre: String, url: String, tamano: Dp) = Box(
    Modifier.size(tamano).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A1C78), Color(0xFF8A1F6B)))),
    contentAlignment = Alignment.Center,
) {
    Text(nombre.trim().take(1).uppercase(), color = Color(0xFFFFD9EE), fontFamily = Titulo, fontSize = 20.sp)
    if (url.isNotEmpty()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}
