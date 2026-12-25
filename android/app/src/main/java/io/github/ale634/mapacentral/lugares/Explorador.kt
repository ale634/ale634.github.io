package io.github.ale634.mapacentral.lugares

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.bajarTexto
import io.github.ale634.mapacentral.mapa.Mapa
import io.github.ale634.mapacentral.radio.normalizar
import io.github.ale634.mapacentral.rutas.Punto
import io.github.ale634.mapacentral.rutas.metros
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import kotlin.coroutines.cancellation.CancellationException

enum class Panel { FICHA, RUTA, LISTA, GUARDADOS, TRAFICO, PANTALLA }

/** Lugares del mapa: ficha, guardados, categorías y buscador. También qué panel está abierto. */
class Explorador(ctx: Context, private val mapa: Mapa, val categorias: Categorias, private val alcance: CoroutineScope) {
    private val prefs = ctx.getSharedPreferences("mapa", Context.MODE_PRIVATE)

    var panel by mutableStateOf<Panel?>(null); private set
    var lugar by mutableStateOf<Lugar?>(null); private set
    /** null mientras se buscan. */
    var detalles by mutableStateOf<List<Dato>?>(null); private set
    var guardados by mutableStateOf(leerGuardados()); private set
    var categoria by mutableStateOf(prefs.getString("categoria", null)?.takeIf { id -> categorias.todas.any { it.id == id } }); private set
    var trafico by mutableStateOf(prefs.getBoolean("trafico", true)); private set
    var lista by mutableStateOf<List<Pair<Lugar, Double>>>(emptyList()); private set
    var listaLejos by mutableStateOf(false); private set

    val campo = TextFieldState()
    val texto get() = campo.text.toString()
    var enMapa by mutableStateOf<List<Lugar>>(emptyList()); private set
    var enZona by mutableStateOf<List<Lugar>>(emptyList()); private set
    var nota by mutableStateOf(""); private set

    private var buscado = ""
    private var trabajoBusqueda: Job? = null
    private var trabajoDetalles: Job? = null

    init {
        mapa.filtrar(categorias.filtro(categoria))
        mapa.mostrarTrafico(trafico)
        mapa.mostrarGuardados(guardados)
    }

    fun abrir(p: Panel) {
        if (p == Panel.LISTA) refrescarLista()
        if (p != Panel.FICHA) mapa.elegido(null)
        panel = p
    }

    fun cerrar() {
        panel = null
        mapa.elegido(null)
    }

    fun ver(l: Lugar) {
        lugar = l
        panel = Panel.FICHA
        mapa.elegido(Punto(l.lon, l.lat))
        trabajoDetalles?.cancel()
        detalles = null
        if (l.marcado) { detalles = emptyList(); return }
        trabajoDetalles = alcance.launch {
            detalles = try {
                withContext(Dispatchers.IO) { leerDetalles(bajarTexto(Ajustes.DETALLES, consultaDetalles(l), 14000)) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        }
    }

    fun esGuardado(l: Lugar) = guardados.any { it.id == l.id }
    fun guardar(l: Lugar) {
        guardados = if (esGuardado(l)) guardados.filter { it.id != l.id } else listOf(l) + guardados
        prefs.edit { putString("guardados", JSONArray(guardados.map { it.aJson() }).toString()) }
        mapa.mostrarGuardados(guardados)
    }
    private fun leerGuardados(): List<Lugar> = try {
        JSONArray(prefs.getString("guardados", "[]")).let { a -> List(a.length()) { Lugar.deJson(a.getJSONObject(it)) } }
    } catch (e: Exception) { emptyList() }

    /** Muestra solo una categoría; tocarla de nuevo muestra todo. */
    fun filtrar(id: String?) {
        categoria = if (id == categoria) null else id
        prefs.edit { putString("categoria", categoria) }
        mapa.filtrar(categorias.filtro(categoria))
        if (categoria != null) mapa.acercar(14.5)
        if (panel == Panel.LISTA) refrescarLista()
    }

    fun verTrafico(si: Boolean) {
        trafico = si
        prefs.edit { putBoolean("trafico", si) }
        mapa.mostrarTrafico(si)
    }

    /** Lugares en pantalla, del más cercano al centro al más lejano. */
    fun refrescarLista() {
        listaLejos = mapa.zoom() < 13.5
        val c = mapa.centro()
        lista = if (listaLejos) emptyList() else mapa.lugares(soloVisibles = true).filter { categoria == null || it.grupo == categoria }
            .map { it to metros(c, Punto(it.lon, it.lat)) }.sortedBy { it.second }.take(80)
    }
    fun acercarLista() {
        mapa.acercar(15.0)
        alcance.launch { delay(1800); if (panel == Panel.LISTA) refrescarLista() }
    }

    /* ---------- Buscador ---------- */
    /** Mientras escribís: entre los lugares ya cargados en el mapa. */
    fun escribir(t: String) {
        if (t == buscado) return            // la pantalla volvió a aparecer con el mismo texto
        buscado = t
        trabajoBusqueda?.cancel()
        enZona = emptyList()
        val q = normalizar(t.trim())
        if (q.length < 2) { enMapa = emptyList(); nota = ""; return }
        trabajoBusqueda = alcance.launch {
            delay(220)
            val c = mapa.centro()
            enMapa = mapa.lugares(soloVisibles = false).filter { q in normalizar(it.nombre) }
                .sortedBy { metros(c, Punto(it.lon, it.lat)) }.take(6)
            nota = "Tocá la lupa del teclado para buscar en todo ${Ajustes.BUSCAR_ZONA}."
        }
    }

    /** Al tocar la lupa del teclado: en toda la zona. */
    fun buscar() {
        val q = texto.trim()
        if (q.length < 2) return
        trabajoBusqueda?.cancel()
        trabajoBusqueda = alcance.launch {
            nota = "Buscando…"
            try {
                enZona = withContext(Dispatchers.IO) { leerBusqueda(bajarTexto(direccionBusqueda(q)), categorias) }
                nota = if (enZona.isEmpty() && enMapa.isEmpty()) "No encontré nada con ese nombre en ${Ajustes.BUSCAR_ZONA}." else ""
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                nota = "No pude buscar ahora. Revisá tu conexión."
            }
        }
    }
}
