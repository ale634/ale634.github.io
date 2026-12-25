package io.github.ale634.mapacentral.mapa

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.location.Location
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Gravity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.lugares.Categorias
import io.github.ale634.mapacentral.lugares.Lugar
import io.github.ale634.mapacentral.rutas.Punto
import io.github.ale634.mapacentral.rutas.Ruta
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PaintPropertyValue
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

/** El mapa: carga el estilo de la web, lo pinta según la hora y sigue tu ubicación. */
class Mapa(private val ctx: Context, private val colores: Colores, private val categorias: Categorias) {
    var listo by mutableStateOf(false); private set
    var falla by mutableStateOf(false); private set
    var siguiendo by mutableStateOf(false); private set
    var en3d by mutableStateOf(true); private set
    var giro by mutableFloatStateOf(Ajustes.GIRO.toFloat()); private set

    var zona by mutableStateOf("Gran Asunción"); private set
    /** km/h, o -1 si el GPS no la informa. */
    var velocidad by mutableIntStateOf(-1); private set
    var ubicado by mutableStateOf(false); private set

    /** Vista de radio: el mapa se centra en un recuadro y te sigue siempre. */
    private var mini: DoubleArray? = null
    private var camaraAntes: CameraPosition? = null
    private var siguiendoAntes = false

    private var mapa: MapLibreMap? = null
    private var estilo: Style? = null
    private var paleta: Paleta = emptyMap()
    var ultima: Location? = null; private set

    /** Navegando: la cámara va más cerca e inclinada. [rumboRuta] es hacia dónde va la calle de la ruta. */
    var navegar = false
    var rumboRuta: Double? = null

    /** Qué hacer con los toques en el mapa. */
    var alTocarLugar: (Lugar) -> Unit = {}
    var alTocarGuardado: (String) -> Unit = {}
    var alTocarRuta: () -> Unit = {}
    var alTocarOtraRuta: (Int) -> Unit = {}
    var alTocarVacio: () -> Unit = {}
    var alMarcar: (Punto) -> Unit = {}

    /** Píxeles tapados por paneles, para centrar en lo que queda a la vista: izquierda, arriba, derecha, abajo. */
    private var margen = doubleArrayOf(0.0, 0.0, 0.0, 0.0)

    // Lo que hay dibujado encima, para reponerlo si el estilo se vuelve a cargar
    private var filtro = ""
    private var trafico = false
    private var guardados: List<Lugar> = emptyList()
    private var puntoElegido: Punto? = null
    private var puntoDestino: Punto? = null
    private var ruta: Ruta? = null
    private var otras: List<Ruta> = emptyList()

    val vista: MapView

    init {
        MapLibre.getInstance(ctx)
        vista = MapView(ctx)
        vista.addOnDidFailLoadingMapListener { if (!listo) falla = true }
        vista.addOnDidFinishLoadingMapListener { falla = false }
        vista.getMapAsync(::preparar)
    }

    private fun preparar(m: MapLibreMap) {
        mapa = m
        m.setMinZoomPreference(Ajustes.ZOOM_MIN)
        m.setMaxZoomPreference(Ajustes.ZOOM_MAX)
        m.setLatLngBoundsForCameraTarget(
            LatLngBounds.from(Ajustes.NORTE, Ajustes.ESTE, Ajustes.SUR, Ajustes.OESTE)
        )
        m.cameraPosition = CameraPosition.Builder()
            .target(LatLng(Ajustes.LAT, Ajustes.LON)).zoom(Ajustes.ZOOM)
            .tilt(Ajustes.INCLINACION).bearing(Ajustes.GIRO).build()
        m.uiSettings.apply {
            isCompassEnabled = false
            isLogoEnabled = false
            // El crédito de OpenStreetMap se muestra siempre en pantalla (ver Pantalla.kt)
            isAttributionEnabled = false
            attributionGravity = Gravity.TOP or Gravity.START
        }
        m.addOnCameraMoveListener { giro = m.cameraPosition.bearing.toFloat() }
        m.addOnCameraMoveStartedListener { motivo ->
            if (motivo == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) siguiendo = false
        }
        m.addOnCameraIdleListener { buscarZona(m) }
        m.addOnMapClickListener { tocar(m, it); true }
        m.addOnMapLongClickListener { alMarcar(Punto(it.longitude, it.latitude)); true }
        aplicarMini()
        cargar()
    }

    fun cargar() {
        val m = mapa ?: return
        falla = false
        m.setStyle(Style.Builder().fromJson(leer("estilo.json"))) { s ->
            ctx.assets.list("iconos")!!.forEach { archivo ->
                val img = ctx.assets.open("iconos/$archivo").use { BitmapFactory.decodeStream(it) }
                img.density = DisplayMetrics.DENSITY_XHIGH      // dibujados al doble de tamaño
                s.addImage("b-" + archivo.removeSuffix(".png"), img)
            }
            estilo = s
            ponerTrafico(s)
            pintar(paleta)
            ultima?.let(::marcar)
            filtrar(filtro)
            mostrarGuardados(guardados)
            elegido(puntoElegido)
            destino(puntoDestino)
            dibujarRuta(ruta, otras)
            listo = true
        }
    }

    fun pintar(p: Paleta) {
        paleta = p
        val s = estilo ?: return
        for (x in colores.pintura) {
            val v = p[x.color] ?: continue
            s.getLayer(x.capa)?.setProperties(PaintPropertyValue(x.propiedad, if (v is Double) v.toFloat() else v))
        }
    }

    /** [aLaVista]: si la app no se ve, solo toma nota de la posición sin mover el mapa. */
    fun ubicar(l: Location, aLaVista: Boolean = true) {
        ultima = l
        ubicado = enArea(l)
        velocidad = if (l.hasSpeed()) (l.speed * 3.6f).roundToInt() else -1
        if (!aLaVista) return
        marcar(l)
        if (mini != null) enfocarMini(950) else if (siguiendo) enfocar(l, 950)
    }

    private fun marcar(l: Location) {
        estilo?.getSourceAs<GeoJsonSource>("me")?.setGeoJson(Point.fromLngLat(l.longitude, l.latitude))
    }

    private fun enArea(l: Location) =
        l.longitude in Ajustes.OESTE..Ajustes.ESTE && l.latitude in Ajustes.SUR..Ajustes.NORTE

    /** Empieza a seguirte. Devuelve un aviso si no se puede. */
    fun seguir(): String? {
        val l = ultima
        if (l != null && !enArea(l)) return "Estás fuera del área del mapa (Asunción y Central)."
        siguiendo = true
        if (l == null) return "Buscando tu ubicación…"
        enfocar(l, 1200)
        return null
    }

    /** Deja de navegar y vuelve a la vista de siempre. */
    fun soltar() {
        navegar = false
        siguiendo = false
        if (mini != null) { siguiendoAntes = false; return }
        val m = mapa ?: return
        val c = CameraPosition.Builder(m.cameraPosition).padding(margen).zoom(minOf(m.cameraPosition.zoom, 15.5))
        if (en3d) c.tilt(Ajustes.INCLINACION)
        m.easeCamera(CameraUpdateFactory.newCameraPosition(c.build()), 700)
    }

    private fun enfocar(l: Location, ms: Int) {
        val m = mapa ?: return
        if (!enArea(l)) { siguiendo = false; return }
        val c = CameraPosition.Builder(m.cameraPosition).target(LatLng(l.latitude, l.longitude)).padding(margen)
        if (navegar) c.zoom(Ajustes.ZOOM_NAVEGAR) else if (m.cameraPosition.zoom < 15) c.zoom(Ajustes.ZOOM_SEGUIR)
        if (en3d) c.tilt(if (navegar) Ajustes.INCLINACION_NAVEGAR else Ajustes.INCLINACION_SEGUIR)
        if (l.hasBearing() && l.speed > Ajustes.VELOCIDAD_GIRO) c.bearing(l.bearing.toDouble())
        else rumboRuta?.let { if (navegar) c.bearing(it) }
        val u = CameraUpdateFactory.newCameraPosition(c.build())
        if (ms > 0) m.easeCamera(u, ms, false) else m.moveCamera(u)
    }

    /** Muestra el mapa como minimapa. Márgenes en píxeles entre el recuadro y los bordes de la pantalla. */
    fun entrarMini(izq: Double, arriba: Double, der: Double, abajo: Double) {
        val primera = mini == null
        mini = doubleArrayOf(izq, arriba, der, abajo)
        if (primera) { siguiendoAntes = siguiendo; siguiendo = false; camaraAntes = mapa?.cameraPosition }
        aplicarMini()
    }

    private fun aplicarMini() {
        val m = mapa ?: return
        val p = mini ?: return
        vista.setMaximumFps(30)          // es chico: menos trabajo para la batería
        m.moveCamera(CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder(m.cameraPosition).padding(p).zoom(Ajustes.ZOOM_MINI).tilt(Ajustes.INCLINACION_MINI).build()
        ))
        enfocarMini(0)
    }

    private fun enfocarMini(ms: Int) {
        val m = mapa ?: return
        val l = ultima ?: return
        if (!enArea(l)) return
        val c = CameraPosition.Builder(m.cameraPosition).target(LatLng(l.latitude, l.longitude))
        if (l.hasBearing() && l.speed > Ajustes.VELOCIDAD_GIRO) c.bearing(l.bearing.toDouble())
        val u = CameraUpdateFactory.newCameraPosition(c.build())
        if (ms > 0) m.easeCamera(u, ms, false) else m.moveCamera(u)
    }

    fun salirMini() {
        if (mini == null) return
        mini = null
        val m = mapa ?: return
        vista.setMaximumFps(0)           // sin tope
        val c = CameraPosition.Builder(camaraAntes ?: m.cameraPosition).padding(margen).build()
        m.moveCamera(CameraUpdateFactory.newCameraPosition(c))
        siguiendo = siguiendoAntes
        ultima?.let { if (siguiendo) enfocar(it, 0) }
    }

    /** Barrio más cercano al centro, o la ciudad. Misma regla que controles.js en la web. */
    private fun buscarZona(m: MapLibreMap) {
        val fuente = estilo?.getSourceAs<VectorSource>("omt") ?: return
        val c = m.cameraPosition.target ?: return
        var barrio: String? = null; var db = 3.2
        var ciudad: String? = null; var dc = 14.0
        for (f in fuente.querySourceFeatures(arrayOf("place"), null)) {
            val g = f.geometry() as? Point ?: continue
            val nombre = f.texto("name:es") ?: f.texto("name") ?: continue
            val km = hypot((g.longitude() - c.longitude) * cos(Math.toRadians(c.latitude)) * 111.32, (g.latitude() - c.latitude) * 110.57)
            when (f.texto("class")) {
                "suburb", "neighbourhood", "quarter" -> if (km < db) { db = km; barrio = nombre }
                "city", "town", "village" -> if (km < dc) { dc = km; ciudad = nombre }
            }
        }
        (barrio ?: ciudad)?.let { zona = it }
    }
    private fun Feature.texto(k: String) = if (hasNonNullValueForProperty(k)) getStringProperty(k) else null

    /* ---------- Cámara para los paneles ---------- */
    fun ponerMargen(izq: Double, arriba: Double, der: Double, abajo: Double) {
        val nuevo = doubleArrayOf(izq, arriba, der, abajo)
        if (nuevo.contentEquals(margen)) return
        margen = nuevo
        val m = mapa ?: return
        if (mini != null) return
        val l = ultima
        if (siguiendo && l != null) enfocar(l, 500)
        else m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).padding(margen).build()), 400)
    }

    fun volar(p: Punto) {
        siguiendo = false
        val m = mapa ?: return
        val c = CameraPosition.Builder(m.cameraPosition).target(LatLng(p.lat, p.lon)).padding(margen).zoom(maxOf(m.cameraPosition.zoom, 16.0))
        m.animateCamera(CameraUpdateFactory.newCameraPosition(c.build()), 1100)
    }

    /** Muestra la ruta entera, vista de arriba, en la parte libre de la pantalla. */
    fun encuadrar(r: Ruta) {
        siguiendo = false
        val m = mapa ?: return
        val d = ctx.resources.displayMetrics.density
        val aire = 56 * d
        val ancho = (vista.width - margen[0] - margen[2] - 2 * aire) / d
        val alto = (vista.height - margen[1] - margen[3] - 2 * aire) / d
        val (centro, zoom) = encuadre(r.puntos, ancho, alto)
        val c = CameraPosition.Builder().target(LatLng(centro.lat, centro.lon)).padding(margen)
            .zoom(zoom.coerceIn(Ajustes.ZOOM_MIN, 16.5)).tilt(0.0).bearing(0.0)
        m.animateCamera(CameraUpdateFactory.newCameraPosition(c.build()), 900)
    }

    fun centro() = mapa?.cameraPosition?.target.let { Punto(it?.longitude ?: Ajustes.LON, it?.latitude ?: Ajustes.LAT) }
    fun zoom() = mapa?.cameraPosition?.zoom ?: Ajustes.ZOOM
    fun acercar(z: Double) {
        if (zoom() < z - .5) mapa?.animateCamera(CameraUpdateFactory.zoomTo(z), 700)
    }

    /** La velocidad, o -1 si la última posición ya es vieja. */
    fun velocidadReciente() = if (edadUbicacion() < 5000) velocidad else -1

    /** Milisegundos desde la última posición recibida. */
    fun edadUbicacion() = ultima?.let { SystemClock.elapsedRealtime() - it.elapsedRealtimeNanos / 1_000_000 } ?: Long.MAX_VALUE

    /* ---------- Lugares ---------- */
    private fun tocar(m: MapLibreMap, donde: LatLng) {
        val p = m.projection.toScreenLocation(donde)
        val r = 22 * ctx.resources.displayMetrics.density
        val caja = RectF(p.x - r, p.y - r, p.x + r, p.y + r)
        // De los que caen cerca del dedo, el más próximo
        fun cerca(capa: String) = m.queryRenderedFeatures(caja, capa).filter { it.geometry() is Point }.minByOrNull {
            val g = it.geometry() as Point
            m.projection.toScreenLocation(LatLng(g.latitude(), g.longitude())).let { q -> hypot(q.x - p.x, q.y - p.y) }
        }
        cerca("fav")?.let { alTocarGuardado(it.getStringProperty("id")); return }
        cerca("poi")?.let { f -> aLugar(f)?.let { alTocarLugar(it); return } }
        if (m.queryRenderedFeatures(caja, "dest", "route-line").isNotEmpty()) { alTocarRuta(); return }
        m.queryRenderedFeatures(caja, "route-alt").firstOrNull()?.let { alTocarOtraRuta(it.getNumberProperty("i").toInt()); return }
        alTocarVacio()
    }

    private fun aLugar(f: Feature): Lugar? {
        val g = f.geometry() as? Point ?: return null
        val nombre = f.texto("name:es") ?: f.texto("name") ?: return null
        val sub = f.texto("subclass").orEmpty()
        val clase = f.texto("class").orEmpty()
        return Lugar(nombre, categorias.grupo(sub, clase), sub, clase, g.latitude(), g.longitude())
    }

    /** Lugares con nombre que el mapa ya tiene cargados. */
    fun lugares(soloVisibles: Boolean): List<Lugar> {
        val fuente = estilo?.getSourceAs<VectorSource>("omt") ?: return emptyList()
        val zona = if (soloVisibles) mapa?.projection?.visibleRegion?.latLngBounds else null
        return fuente.querySourceFeatures(arrayOf("poi"), null).mapNotNull(::aLugar)
            .filter { zona == null || zona.contains(LatLng(it.lat, it.lon)) }
            .distinctBy { "%s %.3f %.3f".format(it.nombre, it.lat, it.lon) }
    }

    fun filtrar(expresion: String) {
        filtro = expresion
        if (expresion.isNotEmpty()) (estilo?.getLayer("poi") as? SymbolLayer)?.setFilter(Expression.raw(expresion))
    }

    fun mostrarGuardados(l: List<Lugar>) {
        guardados = l
        datos("fav", l.map { g -> Feature.fromGeometry(Point.fromLngLat(g.lon, g.lat)).apply { addStringProperty("id", g.id) } })
    }
    fun elegido(p: Punto?) { puntoElegido = p; datos("sel", listOfNotNull(p?.aFeature())) }
    fun destino(p: Punto?) { puntoDestino = p; datos("dest", listOfNotNull(p?.aFeature())) }

    private fun Punto.aFeature() = Feature.fromGeometry(Point.fromLngLat(lon, lat))
    private fun datos(fuente: String, f: List<Feature>) {
        estilo?.getSourceAs<GeoJsonSource>(fuente)?.setGeoJson(FeatureCollection.fromFeatures(f))
    }

    /* ---------- Ruta y tráfico ---------- */
    fun dibujarRuta(r: Ruta?, resto: List<Ruta>) {
        ruta = r
        otras = resto
        fun linea(p: List<Punto>) = Feature.fromGeometry(LineString.fromLngLats(p.map { Point.fromLngLat(it.lon, it.lat) }))
        datos("route", listOfNotNull(r?.let { linea(it.puntos) }))
        datos("route-traf", r?.tramos.orEmpty().map { t -> linea(r!!.puntos.subList(t.de, t.hasta + 1)).apply { addStringProperty("c", t.trafico) } })
        datos("route-alt", resto.mapIndexed { i, x -> linea(x.puntos).apply { addNumberProperty("i", i) } })
    }

    /** Mismos colores y grosores que mapa/js/trafico.js. */
    private fun ponerTrafico(s: Style) {
        s.addSource(VectorSource("trafico", TileSet("2.2.0", "${Ajustes.INTERMEDIARIO}/mapbox/trafico/{z}/{x}/{y}").apply { setMinZoom(6f); setMaxZoom(16f) }))
        val color = """["case",["==",["get","closed"],"yes"],"#ff1f4b",["match",["get","congestion"],"severe","#ff1f4b","heavy","#ff8a1f","moderate","#ffd23f","#2bdc8c"]]"""
        fun ancho(k: Double) = """["interpolate",["exponential",1.6],["zoom"],10,${1.2 * k},14,${3 * k},17,${7 * k},19,${12 * k}]"""
        fun capa(id: String, k: Double, borroso: Double, opacidad: Float) = LineLayer(id, "trafico").withSourceLayer("traffic").withProperties(
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND), PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineColor(Expression.raw(color)), PropertyFactory.lineWidth(Expression.raw(ancho(k))),
            PropertyFactory.lineBlur(Expression.raw(ancho(borroso))), PropertyFactory.lineOpacity(opacidad),
            PropertyFactory.visibility(if (trafico) Property.VISIBLE else Property.NONE),
        )
        s.addLayerBelow(capa("trafico-brillo", 2.6, 1.2, .35f), "route-alt")
        s.addLayerBelow(capa("trafico", 1.0, 0.0, .9f), "route-alt")
    }

    fun mostrarTrafico(si: Boolean) {
        trafico = si
        for (id in listOf("trafico-brillo", "trafico")) {
            estilo?.getLayer(id)?.setProperties(PropertyFactory.visibility(if (si) Property.VISIBLE else Property.NONE))
        }
    }

    fun alternar3d() {
        en3d = !en3d
        estilo?.getLayer("bld")?.setProperties(PropertyFactory.visibility(if (en3d) Property.VISIBLE else Property.NONE))
        mapa?.animateCamera(CameraUpdateFactory.tiltTo(if (en3d) Ajustes.INCLINACION else 0.0), 700)
    }

    fun alNorte() {
        mapa?.animateCamera(CameraUpdateFactory.bearingTo(0.0), 600)
    }

    private fun leer(archivo: String) = ctx.assets.open(archivo).bufferedReader().use { it.readText() }
}

/** Centro y acercamiento para que entren todos los puntos en [ancho]×[alto] dp, con el norte arriba. */
fun encuadre(puntos: List<Punto>, ancho: Double, alto: Double): Pair<Punto, Double> {
    fun y(lat: Double) = ln(tan(PI / 4 + Math.toRadians(lat) / 2))
    val o = puntos.minOf { it.lon }; val e = puntos.maxOf { it.lon }
    val s = y(puntos.minOf { it.lat }); val n = y(puntos.maxOf { it.lat })
    val centro = Punto((o + e) / 2, Math.toDegrees(2 * atan(exp((s + n) / 2)) - PI / 2))
    // En el acercamiento 0 el mundo entero mide 512 dp
    val fx = ancho.coerceAtLeast(80.0) / (512 * (e - o) / 360).coerceAtLeast(1e-9)
    val fy = alto.coerceAtLeast(80.0) / (512 * (n - s) / (2 * PI)).coerceAtLeast(1e-9)
    return centro to log2(min(fx, fy))
}
