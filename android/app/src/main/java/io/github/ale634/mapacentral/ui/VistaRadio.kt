package io.github.ale634.mapacentral.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.mapa.Mapa
import io.github.ale634.mapacentral.radio.Emisora
import io.github.ale634.mapacentral.radio.Estado
import io.github.ale634.mapacentral.radio.Nivel
import io.github.ale634.mapacentral.radio.Niveles
import io.github.ale634.mapacentral.radio.Radio
import io.github.ale634.mapacentral.radio.nombreSolo
import io.github.ale634.mapacentral.rutas.Guia
import io.github.ale634.mapacentral.rutas.textoDistancia
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private val RADIO_MINI = 26.dp

/**
 * Vista de radio a pantalla completa. El minimapa es el mismo mapa de siempre: el fondo de
 * esta vista lo tapa todo menos un recuadro, y el mapa se centra en ese recuadro.
 */
@Composable
fun VistaRadio(radio: Radio, mapa: Mapa, guia: Guia, alTodas: () -> Unit, alMapa: () -> Unit) {
    var hueco by remember { mutableStateOf(Rect.Zero) }
    var pantalla by remember { mutableStateOf(Size.Zero) }
    LaunchedEffect(Unit) { radio.actualizarLista() }
    LaunchedEffect(hueco, pantalla) {
        if (!hueco.isEmpty && !pantalla.isEmpty()) mapa.entrarMini(
            hueco.left.toDouble(), hueco.top.toDouble(),
            (pantalla.width - hueco.right).toDouble(), (pantalla.height - hueco.bottom).toDouble(),
        )
    }
    DisposableEffect(Unit) { onDispose { mapa.salirMini() } }
    val pulso = remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .onGloballyPositioned { pantalla = Size(it.size.width.toFloat(), it.size.height.toFloat()) }
            .drawBehind {
                val r = CornerRadius(RADIO_MINI.toPx())
                val todo = Path().apply { addRect(Rect(Offset.Zero, size)) }
                val fondo = if (hueco.isEmpty) todo
                    else Path.combine(PathOperation.Difference, todo, Path().apply { addRoundRect(RoundRect(hueco, r)) })
                drawPath(fondo, Fondo)
                drawPath(fondo, Brush.radialGradient(listOf(Color(0xFF541650), Color.Transparent), Offset(size.width * .5f, size.height * .42f), size.maxDimension * .5f))
            }
            .clickable(interactionSource = null, indication = null) {}      // los toques no pasan al mapa de atrás
    ) {
        val ancha = maxWidth > maxHeight
        val baja = maxHeight < 480.dp
        val corta = maxHeight < 720.dp
        val lado = minOf(maxWidth * .46f, 180.dp)
        val medir = Modifier.onGloballyPositioned { hueco = it.boundsInRoot() }
        if (ancha) Row(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f)) {
                EncabezadoRadio(alTodas, alMapa)
                Ahora(radio, pulso::floatValue, if (baja) 64.dp else 96.dp)
                if (!baja) Cancion(radio)
                Row(Modifier.weight(1f), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Ondas(radio.estado, Modifier.weight(1f).fillMaxHeight()) { pulso.floatValue = it }
                    Mandos(radio)
                }
                Dial(radio, chico = baja)
            }
            Column(Modifier.fillMaxHeight().width(if (baja) 190.dp else 300.dp), Arrangement.spacedBy(12.dp)) {
                Minimapa(mapa, alMapa, Modifier.fillMaxWidth().weight(1f), medir)
                Lugar(mapa, guia)
            }
        } else Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            EncabezadoRadio(alTodas, alMapa)
            Ahora(radio, pulso::floatValue, 96.dp)
            Cancion(radio)
            Ondas(radio.estado, Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)) { pulso.floatValue = it }
            Mandos(radio, Modifier.align(Alignment.CenterHorizontally))
            Dial(radio, chico = corta)
            Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
                Minimapa(mapa, alMapa, Modifier.size(lado), medir)
                Lugar(mapa, guia)
            }
        }
    }
}

@Composable
private fun EncabezadoRadio(alTodas: () -> Unit, alMapa: () -> Unit) = Row(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Text(
        "RADIO", Modifier.weight(1f), style = TextStyle(brush = Brush.horizontalGradient(listOf(Color.White, RosaClaro), endX = 300f)),
        fontFamily = Titulo, fontSize = 36.sp, lineHeight = 46.sp,
    )
    Pestana("Todas", false, alTodas)
    Pestana("Mapa", true, alMapa)
}

@Composable
private fun Ahora(radio: Radio, pulso: () -> Float, lado: Dp) {
    val e = radio.actual
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(
            Modifier.size(lado)
                .graphicsLayer { val s = 1f + pulso() * .06f; scaleX = s; scaleY = s }
                .drawBehind {
                    // Resplandor que late con la música
                    val p = pulso()
                    drawCircle(
                        Brush.radialGradient(listOf(Rosa.copy(alpha = .25f + p * .55f), Color.Transparent), radius = size.width * (.78f + p * .25f)),
                        size.width * (.78f + p * .25f),
                    )
                }
                .clip(RoundedCornerShape(lado * .27f)).background(Degrade).padding(4.dp),
        ) { Logo(e?.nombre ?: "♪", e?.logo.orEmpty(), lado - 8.dp) }
        Column(Modifier.weight(1f)) {
            Text(
                if (e == null) "Radio" else radio.estado.texto,
                color = if (radio.estado == Estado.SONANDO) Cian else Suave, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
            )
            Text(
                e?.nombreSolo() ?: "Elegí una emisora", color = Color.White, fontFamily = Titulo,
                fontSize = if (lado < 80.dp) 22.sp else 28.sp, lineHeight = if (lado < 80.dp) 28.sp else 36.sp, maxLines = if (lado < 80.dp) 1 else 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    e == null -> "Tocá una del dial de abajo"
                    lado < 80.dp && radio.cancion.isNotEmpty() -> "♪ " + radio.cancion
                    else -> e.info.ifEmpty { "Paraguay" }
                },
                color = Suave, fontFamily = Texto, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (e != null && e.frecuencia.isNotEmpty()) {
            val forma = RoundedCornerShape(14.dp)
            Column(
                Modifier.align(Alignment.Top).clip(forma).background(Cian.copy(alpha = .08f)).border(1.dp, Cian.copy(alpha = .45f), forma).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(e.frecuencia.substringBefore(' '), color = Cian, fontFamily = Titulo, fontSize = 22.sp, lineHeight = 28.sp)
                Text(e.frecuencia.substringAfter(' '), color = Suave, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun Cancion(radio: Radio) {
    if (radio.cancion.isEmpty() || radio.estado == Estado.PARADA) return
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(Rosa.copy(alpha = .24f), Naranja.copy(alpha = .12f))))
            .drawBehind { drawRect(Rosa, size = Size(3.dp.toPx(), size.height)) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text("Está sonando", color = RosaClaro, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text(radio.cancion, color = Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Cuatro ondas: graves en rosa, medios en cian y naranja, agudos en ámbar. Se mueven con el sonido real. */
@Composable
private fun Ondas(estado: Estado, modifier: Modifier, alLatir: (Float) -> Unit) {
    val ahora by rememberUpdatedState(estado)
    var t by remember { mutableFloatStateOf(0f) }
    var n by remember { mutableStateOf(Nivel.SILENCIO) }
    LaunchedEffect(Unit) {
        val inicio = withFrameNanos { it }
        var antes = inicio
        while (true) withFrameNanos { f ->
            val dt = ((f - antes) / 1e9f).coerceIn(0f, .1f)
            antes = f
            t = (f - inicio) / 1e9f
            val meta = if (ahora == Estado.SONANDO) Niveles.ahora() else Nivel.SILENCIO
            // Sube rápido con el golpe y baja suave
            fun ir(a: Float, b: Float) = a + (b - a) * (1 - (if (b > a) 1e-9f else 2e-3f).pow(dt))
            n = Nivel(ir(n.graves, meta.graves), ir(n.medios, meta.medios), ir(n.agudos, meta.agudos))
            alLatir(n.graves)
        }
    }
    val camino = remember { Path() }
    Canvas(modifier.heightIn(min = 40.dp)) {
        val buscando = estado == Estado.CARGANDO
        val piso = if (buscando) .3f else .05f
        val ondas = listOf(
            Triple(Rosa, n.graves * 1.15f, .7f), Triple(Cian, n.medios, 1f),
            Triple(Naranja, (n.graves + n.medios) * .45f, 1.3f), Triple(Color(0xFFFFB347), n.agudos * .8f, 1.8f),
        )
        ondas.forEachIndexed { i, (color, fuerza, vel) ->
            val amp = piso + fuerza
            val forma = floatArrayOf(1.15f, 1f, .8f, .55f)[i]
            camino.rewind()
            val paso = 3.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                val u = x / size.width
                val borde = sin(PI.toFloat() * u).coerceAtLeast(0f).pow(1.6f)       // las puntas quedan quietas
                var y = sin(u * 9 * forma + t * 2.2f * vel + i) * .55f + sin(u * 23 / forma - t * 3.1f * vel) * .3f + sin(u * 4 + t * vel) * .4f
                if (buscando) y += (Random.nextFloat() - .5f) * 1.4f
                val py = size.height / 2 + (y * borde * size.height * .42f * amp).coerceIn(-size.height / 2, size.height / 2)
                if (x == 0f) camino.moveTo(x, py) else camino.lineTo(x, py)
                x += paso
            }
            val grosor = (2.8f - i * .35f).dp.toPx()
            for ((g, a) in listOf(6f to .07f, 3f to .16f, 1f to .9f)) {     // resplandor y trazo
                drawPath(camino, color, alpha = a, style = Stroke(grosor * g, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
            }
        }
    }
}

@Composable
private fun Mandos(radio: Radio, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
    val suena = radio.estado != Estado.PARADA
    Boton(Iconos.Anterior, "Emisora anterior", tamano = 56.dp, alTocar = radio::anterior)
    Boton(if (suena) Iconos.Parar else Iconos.Escuchar, if (suena) "Parar" else "Escuchar", tamano = 74.dp, activo = true) {
        if (radio.actual == null) radio.lista.firstOrNull()?.let(radio::elegir) else radio.alternar()
    }
    Boton(Iconos.Siguiente, "Emisora siguiente", tamano = 56.dp, alTocar = radio::siguiente)
}

@Composable
private fun Dial(radio: Radio, chico: Boolean) {
    val emisoras = remember(radio.lista, radio.favoritas) {
        val favs = radio.favoritas.mapNotNull { id -> radio.lista.find { it.id == id } }
        (favs + radio.lista.filter { it.id !in radio.favoritas }).take(Ajustes.EMISORAS_DIAL)
    }
    val estado = rememberLazyListState()
    LaunchedEffect(radio.actual?.id, emisoras.size) {
        val i = emisoras.indexOfFirst { it.id == radio.actual?.id }
        if (i >= 0) estado.animateScrollToItem((i - 1).coerceAtLeast(0))
    }
    if (emisoras.isEmpty()) Text(
        if (radio.sinLista) "No pude traer las emisoras. Revisá tu conexión." else "Buscando emisoras…",
        Modifier.padding(top = 16.dp), color = Suave, fontFamily = Texto, fontSize = 16.sp,
    ) else LazyRow(Modifier.fillMaxWidth().padding(top = 14.dp), estado, PaddingValues(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(emisoras, key = { it.id }) { Ficha(it, radio, chico) }
    }
}

@Composable
private fun Ficha(e: Emisora, radio: Radio, chico: Boolean) {
    val actual = e.id == radio.actual?.id
    val forma = RoundedCornerShape(18.dp)
    Column(
        Modifier.width(if (chico) 92.dp else 100.dp).height(if (chico) 98.dp else 128.dp).clip(forma)
            .background(if (actual) Rosa.copy(alpha = .2f) else Color(0x0FFFFFFF)).border(1.dp, if (actual) Rosa else Linea, forma)
            .clickable { if (actual) radio.alternar() else radio.elegir(e) }
            .alpha(if (e.id in radio.caidas) .45f else 1f).padding(horizontal = 6.dp, vertical = 8.dp),
        Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
    ) {
        Logo(e.nombre, e.logo, if (chico) 34.dp else 50.dp)
        Text(
            e.nombreSolo(), color = Color.White, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 16.sp,
            textAlign = TextAlign.Center, maxLines = if (chico) 1 else 2, overflow = TextOverflow.Ellipsis,
        )
        val pie = (if (e.id in radio.favoritas) "★ " else "") + e.frecuencia
        if (pie.isNotBlank()) Text(pie.trim(), color = Cian, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 14.sp, maxLines = 1)
    }
}

@Composable
private fun Minimapa(mapa: Mapa, alTocar: () -> Unit, modifier: Modifier, medir: Modifier) = Box(modifier, Alignment.Center) {
    val forma = RoundedCornerShape(RADIO_MINI)
    Box(
        Modifier.fillMaxSize().then(medir).clip(forma)
            .background(Brush.radialGradient(0f to Color.Transparent, .7f to Color.Transparent, 1f to Color(0x8C0A041A)))
            .border(2.dp, Rosa, forma).border(5.dp, Fondo, forma)
            .clickable(onClickLabel = "Volver al mapa", onClick = alTocar),
    )
    if (mapa.ubicado) Canvas(Modifier.size(18.dp, 24.dp).offset(y = (-2).dp)) {
        val flecha = Path().apply { moveTo(size.width / 2, 0f); lineTo(size.width, size.height); lineTo(size.width / 2, size.height * .78f); lineTo(0f, size.height); close() }
        drawPath(flecha, Rosa, style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
        drawPath(flecha, Color.White)
    }
    // La N da la vuelta al recuadro según el giro del mapa
    Box(Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true).rotate(-mapa.giro)) {
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-8).dp).size(26.dp).rotate(mapa.giro).clip(CircleShape).background(PanelSolido).border(2.dp, Rosa, CircleShape),
            Alignment.Center,
        ) { Text("N", color = Color.White, fontFamily = Titulo, fontSize = 12.sp, lineHeight = 14.sp) }
    }
}

@Composable
private fun Lugar(mapa: Mapa, guia: Guia) = Column {
    if (mapa.velocidad >= 0) Row(verticalAlignment = Alignment.Bottom) {
        Text("${mapa.velocidad}", color = Cian, fontFamily = Titulo, fontSize = 40.sp, lineHeight = 48.sp)
        Spacer(Modifier.width(6.dp))
        Text("km/h", Modifier.padding(bottom = 8.dp), color = Suave, fontFamily = Condensada, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
    val paso = guia.ruta?.pasos?.getOrNull(guia.proximo)
    if (guia.navegando && paso != null) {       // navegando, la próxima indicación reemplaza al barrio
        Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Giro(paso, 28.dp)
            Text(textoDistancia(guia.faltaPaso), color = Color.White, fontFamily = Titulo, fontSize = 24.sp, lineHeight = 32.sp)
        }
        Text(paso.texto, color = RosaClaro, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    } else Text(mapa.zona.uppercase(), color = Color.White, fontFamily = Titulo, fontSize = 22.sp, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text("© OpenStreetMap · OpenFreeMap", color = Suave, fontFamily = Texto, fontSize = 11.sp)
}
