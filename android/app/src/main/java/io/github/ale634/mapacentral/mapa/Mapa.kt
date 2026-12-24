package io.github.ale634.mapacentral.mapa

import android.content.Context
import android.graphics.BitmapFactory
import android.location.Location
import android.util.DisplayMetrics
import android.view.Gravity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ale634.mapacentral.Ajustes
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PaintPropertyValue
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point

/** El mapa: carga el estilo de la web, lo pinta según la hora y sigue tu ubicación. */
class Mapa(private val ctx: Context, private val colores: Colores) {
    var listo by mutableStateOf(false); private set
    var falla by mutableStateOf(false); private set
    var siguiendo by mutableStateOf(false); private set
    var en3d by mutableStateOf(true); private set
    var giro by mutableFloatStateOf(Ajustes.GIRO.toFloat()); private set

    private var mapa: MapLibreMap? = null
    private var estilo: Style? = null
    private var paleta: Paleta = emptyMap()
    private var ultima: Location? = null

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
            pintar(paleta)
            ultima?.let(::marcar)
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

    fun ubicar(l: Location) {
        ultima = l
        marcar(l)
        if (siguiendo) enfocar(l, 950)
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

    private fun enfocar(l: Location, ms: Int) {
        val m = mapa ?: return
        if (!enArea(l)) { siguiendo = false; return }
        val c = CameraPosition.Builder(m.cameraPosition).target(LatLng(l.latitude, l.longitude))
        if (m.cameraPosition.zoom < 15) c.zoom(Ajustes.ZOOM_SEGUIR)
        if (en3d) c.tilt(Ajustes.INCLINACION_SEGUIR)
        if (l.hasBearing() && l.speed > Ajustes.VELOCIDAD_GIRO) c.bearing(l.bearing.toDouble())
        m.easeCamera(CameraUpdateFactory.newCameraPosition(c.build()), ms, false)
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
