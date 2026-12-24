package io.github.ale634.mapacentral.rutas

import android.content.Context
import android.location.Location
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.ErrorHttp
import io.github.ale634.mapacentral.bajarTexto
import io.github.ale634.mapacentral.lugares.Lugar
import io.github.ale634.mapacentral.mapa.Mapa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.roundToInt

/** Calcula la ruta hacia un lugar y te guía mientras te movés. */
class Guia(ctx: Context, private val mapa: Mapa, private val alcance: CoroutineScope, private val avisar: (String) -> Unit) {
    private val prefs = ctx.getSharedPreferences("mapa", Context.MODE_PRIVATE)

    var modo by mutableStateOf(Modo.entries.find { it.id == prefs.getString("modo", null) } ?: Modo.AUTO); private set
    var destino by mutableStateOf<Lugar?>(null); private set
    var ruta by mutableStateOf<Ruta?>(null); private set
    var otras by mutableStateOf<List<Ruta>>(emptyList()); private set
    var calculando by mutableStateOf(false); private set
    /** La ruta sale de tu ubicación y no del centro del mapa. */
    var desdeMi by mutableStateOf(false); private set
    /** La ruta vino de Mapbox (hay que mostrar su crédito). */
    var deMapbox by mutableStateOf(false); private set

    var navegando by mutableStateOf(false); private set
    var recalculando by mutableStateOf(false); private set
    /** Todavía no llegó una posición desde que empezó la navegación. */
    var esperando by mutableStateOf(false); private set
    var proximo by mutableIntStateOf(0); private set
    var faltaPaso by mutableDoubleStateOf(0.0); private set
    var falta by mutableDoubleStateOf(0.0); private set
    val faltaSegundos get() = ruta?.let { it.segundos * falta / it.total } ?: 0.0

    private var origen: Punto? = null
    private var trabajo: Job? = null
    private var pedido = 0
    private var recorrido: Double? = null
    private var fuera = 0
    private var ultimoRecalculo = 0L
    private var ultimaRevision = 0L

    fun ir(l: Lugar) {
        if (navegando) parar()
        destino = l
        origen = null
        mostrar(null, emptyList())
        mapa.destino(Punto(l.lon, l.lat))
        calcular()
    }

    fun reintentar() { origen = null; calcular() }

    fun cambiarModo(m: Modo) {
        if (m == modo) return
        modo = m
        prefs.edit { putString("modo", m.id) }
        calcular()
    }

    fun elegir(r: Ruta) {
        val antes = ruta ?: return
        if (r === antes) return
        mostrar(r, otras.filter { it !== r } + antes)
    }

    fun quitar() {
        parar()
        trabajo?.cancel()
        pedido++
        calculando = false
        destino = null
        mapa.destino(null)
        mostrar(null, emptyList())
    }

    fun iniciar() {
        val r = ruta ?: return
        recorrido = null
        fuera = 0
        ultimaRevision = SystemClock.elapsedRealtime()
        proximo = r.proximo(0.0)
        faltaPaso = r.pasos[proximo].desde
        falta = r.total
        esperando = true
        navegando = true
        mapa.navegar = true
        mapa.seguir()?.let(avisar)
        mapa.ultima?.let { if (mapa.edadUbicacion() < 30_000) alUbicar(it) }
    }

    fun parar() {
        if (!navegando) return
        navegando = false
        recalculando = false
        mapa.rumboRuta = null
        mapa.soltar()
    }

    private fun mostrar(r: Ruta?, resto: List<Ruta>) {
        ruta = r
        otras = resto
        mapa.dibujarRuta(r, resto)
    }

    /* ---------- Calcular ---------- */
    private fun calcular() {
        val d = destino ?: return
        trabajo?.cancel()
        val este = ++pedido
        trabajo = alcance.launch {
            calculando = true
            try {
                val a = origen ?: buscarOrigen().also { origen = it }
                val rs = pedir(a, Punto(d.lon, d.lat))
                if (rs.isEmpty()) {
                    if (!navegando) mostrar(null, emptyList())
                } else {
                    recorrido = null
                    mostrar(rs[0], rs.drop(1))
                }
            } finally {
                if (este == pedido) {       // si no, ya hay otro cálculo en marcha
                    calculando = false
                    recalculando = false
                }
            }
        }
    }

    /** Tu posición, esperándola unos segundos si hace falta; si no llega, el centro del mapa. */
    private suspend fun buscarOrigen(): Punto {
        withTimeoutOrNull(8000) { while (mapa.edadUbicacion() > 30_000) delay(250) }
        val l = mapa.ultima
        desdeMi = l != null && mapa.ubicado && mapa.edadUbicacion() < 10 * 60_000
        return if (desdeMi) Punto(l!!.longitude, l.latitude) else mapa.centro()
    }

    /** Primero Mapbox (tráfico en vivo y otros caminos); si no responde, OSRM. */
    private suspend fun pedir(a: Punto, b: Punto): List<Ruta> {
        val rs = pedirMapbox(a, b)
        if (rs.isNotEmpty()) { deMapbox = true; return rs }
        val c = "%.6f,%.6f;%.6f,%.6f".format(Locale.ROOT, a.lon, a.lat, b.lon, b.lat)
        for (base in modo.osrm) {
            val r = intentar { leerRutas(bajarTexto("$base$c?overview=full&geometries=geojson&steps=true", esperaMs = 15000)) }
            if (!r.isNullOrEmpty()) { deMapbox = false; return r }
        }
        return emptyList()
    }

    private suspend fun pedirMapbox(a: Punto, b: Punto): List<Ruta> {
        val c = "%.6f,%.6f;%.6f,%.6f".format(Locale.ROOT, a.lon, a.lat, b.lon, b.lat)
        return intentar { leerRutas(bajarTexto("${Ajustes.INTERMEDIARIO}/mapbox/ruta?c=$c&modo=${modo.id}", esperaMs = 15000)) }.orEmpty()
    }

    private suspend fun <T> intentar(que: () -> T): T? = try {
        withContext(Dispatchers.IO) { que() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ErrorHttp) {
        if (e.codigo == 429) avisar("Se llegó al tope diario de tráfico. Uso rutas sin tráfico hasta mañana.")
        null
    } catch (e: Exception) { null }

    /* ---------- Navegación ---------- */
    /** Se llama con cada posición nueva, antes de mover el mapa. */
    fun alUbicar(l: Location) {
        val r = ruta ?: return
        val d = destino ?: return
        if (!navegando) return
        esperando = false
        val yo = Punto(l.longitude, l.latitude)
        val exacta = !l.hasAccuracy() || l.accuracy <= Ajustes.PRECISION_MAX_M
        val s = r.ubicar(yo, recorrido, modo.desvio)
        val enRuta = s.desvio <= modo.desvio
        val resta = max(0.0, r.total - s.metros)

        if (exacta && (metros(yo, Punto(d.lon, d.lat)) < Ajustes.LLEGADA_M || enRuta && resta < Ajustes.LLEGADA_M)) {
            avisar("¡Llegaste a ${d.nombre}!")
            quitar()
            return
        }
        // Yendo despacio el GPS no sabe hacia dónde mirás: se usa el rumbo de la calle
        mapa.rumboRuta = if (enRuta) r.rumbo(s.tramo) else null

        if (!enRuta && exacta) {
            fuera++
            val ahora = SystemClock.elapsedRealtime()
            if (fuera >= 2 && !calculando && (ultimoRecalculo == 0L || ahora - ultimoRecalculo > Ajustes.ESPERA_RECALCULO_SEG * 1000)) {
                ultimoRecalculo = ahora
                fuera = 0
                origen = yo
                desdeMi = true
                recalculando = true
                calcular()
            }
        } else if (enRuta) fuera = 0

        if (enRuta) recorrido = s.metros
        proximo = r.proximo(s.metros)
        faltaPaso = max(0.0, r.pasos[proximo].desde - s.metros)
        falta = resta
        if (enRuta) revisarMejor(yo, resta)
    }

    /** Cada tanto mira si apareció un camino más rápido por el tráfico. */
    private fun revisarMejor(yo: Punto, resta: Double) {
        val ahora = SystemClock.elapsedRealtime()
        if (modo != Modo.AUTO || calculando || ahora - ultimaRevision < Ajustes.REVISAR_MIN * 60_000L) return
        ultimaRevision = ahora
        val actual = ruta ?: return
        val d = destino ?: return
        trabajo = alcance.launch {
            val rs = pedirMapbox(yo, Punto(d.lon, d.lat))
            val mejor = rs.firstOrNull() ?: return@launch
            if (!navegando || ruta !== actual) return@launch
            val ahorro = actual.segundos * resta / actual.total - mejor.segundos
            if (ahorro < Ajustes.AHORRO_MIN * 60) return@launch
            origen = yo
            recorrido = null
            deMapbox = true
            mostrar(mejor, rs.drop(1))
            avisar("Encontré un camino ${(ahorro / 60).roundToInt()} min más rápido por el tráfico.")
        }
    }
}
