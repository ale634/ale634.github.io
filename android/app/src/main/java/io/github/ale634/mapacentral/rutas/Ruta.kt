package io.github.ale634.mapacentral.rutas

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class Punto(val lon: Double, val lat: Double)

enum class Modo(val id: String, val texto: String, val desvio: Double, val osrm: List<String>) {
    // desvio: metros fuera de la ruta antes de recalcular
    AUTO("auto", "Auto", 45.0, listOf("https://routing.openstreetmap.de/routed-car/route/v1/driving/", "https://router.project-osrm.org/route/v1/driving/")),
    BICI("bici", "Bici", 30.0, listOf("https://routing.openstreetmap.de/routed-bike/route/v1/driving/")),
    PIE("pie", "A pie", 30.0, listOf("https://routing.openstreetmap.de/routed-foot/route/v1/driving/")),
}

enum class Dibujo { FLECHA, ROTONDA, LLEGADA }

/** Una indicación. [desde] es en qué metro de la ruta hay que hacerla y [largo] cuánto se sigue después. */
class Paso(val texto: String, val dibujo: Dibujo, val angulo: Float, val lugar: Punto, val largo: Double, val desde: Double)

/** Pedazo de la ruta con tráfico: "moderate", "heavy" o "severe", entre dos puntos del camino. */
class Tramo(val trafico: String, val de: Int, val hasta: Int)

/** Dónde estás respecto de la ruta: metros recorridos, metros de desvío y tramo del camino. */
class Avance(val metros: Double, val desvio: Double, val tramo: Int)

class Ruta(
    val puntos: List<Punto>, val distancia: Double, val segundos: Double,
    /** Segundos de más comparado con un día normal; null si no hay dato de tráfico. */
    val demora: Double?, val por: String, pasos: List<Paso>, val tramos: List<Tramo>,
) {
    val acumulado = DoubleArray(puntos.size).also { a ->
        for (i in 1 until puntos.size) a[i] = a[i - 1] + metros(puntos[i - 1], puntos[i])
    }
    val total = max(1.0, acumulado.last())

    val pasos: List<Paso> = run {
        // La suma de los pasos no da justo el largo del dibujo: se reparte la diferencia
        val k = total / max(1.0, pasos.sumOf { it.largo })
        var acc = 0.0
        pasos.map { p -> Paso(p.texto, p.dibujo, p.angulo, p.lugar, p.largo, acc * k).also { acc += p.largo } }
    }

    /**
     * Punto de la ruta más cercano. Con [desde] (metros ya recorridos) busca primero cerca de ahí,
     * para no saltar a otra parte cuando el camino pasa dos veces por la misma calle.
     */
    fun ubicar(p: Punto, desde: Double? = null, tolerancia: Double = 45.0): Avance {
        if (desde != null) {
            val cerca = masCercano(p, desde - 60, desde + 500)
            if (cerca != null && cerca.desvio <= tolerancia) return cerca
        }
        return masCercano(p, 0.0, total)!!
    }

    private fun masCercano(p: Punto, de: Double, hasta: Double): Avance? {
        var mejor: Avance? = null
        for (i in 1 until puntos.size) {
            if (acumulado[i] < de || acumulado[i - 1] > hasta) continue
            val a = puntos[i - 1]
            val (bx, by) = vector(a, puntos[i])
            val (px, py) = vector(a, p)
            val l2 = bx * bx + by * by
            val t = if (l2 > 0) ((px * bx + py * by) / l2).coerceIn(0.0, 1.0) else 0.0
            val d = hypot(px - t * bx, py - t * by)
            if (mejor == null || d < mejor.desvio) mejor = Avance(acumulado[i - 1] + t * (acumulado[i] - acumulado[i - 1]), d, i - 1)
        }
        return mejor
    }

    /** Hacia dónde va el camino en ese tramo, en grados desde el norte. */
    fun rumbo(tramo: Int): Double {
        val a = puntos[tramo]
        var i = tramo + 1
        while (i < puntos.lastIndex && acumulado[i] - acumulado[tramo] < 15) i++     // los tramos muy cortos engañan
        val (x, y) = vector(a, puntos[i])
        return (atan2(x, y) * 180 / PI + 360) % 360
    }

    /** Índice de la próxima indicación, según lo recorrido. */
    fun proximo(metros: Double): Int {
        val i = pasos.indexOfLast { it.desde <= metros + 8 }.coerceAtLeast(0)
        return (i + 1).coerceAtMost(pasos.lastIndex)
    }
}

/** De un punto a otro en metros: (este, norte). */
private fun vector(a: Punto, b: Punto) =
    (b.lon - a.lon) * 111320 * cos(Math.toRadians(a.lat)) to (b.lat - a.lat) * 110574
fun metros(a: Punto, b: Punto) = vector(a, b).let { (x, y) -> hypot(x, y) }

/** Lee la respuesta de Mapbox o de OSRM (usan el mismo formato). La primera es la mejor. */
fun leerRutas(json: String): List<Ruta> {
    val o = JSONObject(json)
    if (o.optString("code") != "Ok") return emptyList()
    return o.getJSONArray("routes").objetos().map { r ->
        val puntos = r.getJSONObject("geometry").getJSONArray("coordinates").let { c -> List(c.length()) { c.getJSONArray(it).punto() } }
        val etapas = r.getJSONArray("legs").objetos()
        val pasos = etapas.flatMap { it.getJSONArray("steps").objetos() }.map { s ->
            val m = s.getJSONObject("maneuver")
            val tipo = m.optString("type")
            Paso(
                indicacion(tipo, m.optString("modifier"), s.textoDe("name"), m.optInt("exit", 1)),
                when (tipo) { "arrive" -> Dibujo.LLEGADA; "roundabout", "rotary" -> Dibujo.ROTONDA; else -> Dibujo.FLECHA },
                ANGULOS[m.optString("modifier")] ?: 0f, m.getJSONArray("location").punto(), s.getDouble("distance"), 0.0,
            )
        }
        val normal = r.optDouble("duration_typical")
        val seg = r.getDouble("duration")
        val trafico = etapas.singleOrNull()?.optJSONObject("annotation")?.optJSONArray("congestion")
        Ruta(
            puntos, r.getDouble("distance"), seg, if (normal.isNaN()) null else max(0.0, seg - normal),
            etapas.firstOrNull()?.textoDe("summary").orEmpty(), pasos,
            if (trafico != null && trafico.length() == puntos.size - 1) tramosLentos(List(trafico.length()) { trafico.optString(it) }) else emptyList(),
        )
    }.filter { it.puntos.size > 1 && it.pasos.isNotEmpty() }
}

fun tramosLentos(t: List<String>): List<Tramo> {
    val l = mutableListOf<Tramo>()
    t.forEachIndexed { i, c ->
        if (c !in LENTOS) return@forEachIndexed
        val u = l.lastOrNull()
        if (u != null && u.trafico == c && u.hasta == i) l[l.lastIndex] = Tramo(c, u.de, i + 1) else l += Tramo(c, i, i + 1)
    }
    return l
}
private val LENTOS = setOf("moderate", "heavy", "severe")

private fun JSONArray.objetos() = List(length()) { getJSONObject(it) }
private fun JSONArray.punto() = Punto(getDouble(0), getDouble(1))
private fun JSONObject.textoDe(k: String) = if (isNull(k)) "" else optString(k)

/* ---------- Indicaciones en español: mismas frases que mapa/js/rutas.js ---------- */
private val GIROS = mapOf(
    "left" to "a la izquierda", "right" to "a la derecha", "slight left" to "levemente a la izquierda", "slight right" to "levemente a la derecha",
    "sharp left" to "bien cerrado a la izquierda", "sharp right" to "bien cerrado a la derecha", "straight" to "derecho", "uturn" to "en U",
)
private val ANGULOS = mapOf(
    "straight" to 0f, "slight right" to 40f, "right" to 90f, "sharp right" to 135f, "uturn" to 180f, "sharp left" to -135f, "left" to -90f, "slight left" to -40f,
)

fun indicacion(tipo: String, giro: String, calle: String, salida: Int): String {
    val por = if (calle.isNotEmpty()) " por $calle" else ""
    val g = GIROS[giro].orEmpty()
    val derecho = giro.isEmpty() || giro == "straight"
    return when (tipo) {
        "depart" -> "Salí" + por.ifEmpty { " hacia tu destino" }
        "arrive" -> "Llegás a tu destino"
        "roundabout", "rotary" -> "En la rotonda, tomá la ${salida}ª salida$por"
        "exit roundabout", "exit rotary" -> "Salí de la rotonda$por"
        "fork" -> "En la bifurcación, mantenete " + (if ("left" in giro) "a la izquierda" else "a la derecha") + por
        "merge" -> "Incorporate$por"
        "on ramp" -> "Tomá la rampa$por"
        "off ramp" -> "Tomá la salida$por"
        else -> when {
            giro == "uturn" -> "Hacé un giro en U$por"
            derecho -> "Seguí derecho$por"
            tipo == "end of road" -> "Al final de la calle, doblá $g$por"
            tipo == "continue" || tipo == "new name" -> "Seguí $g$por"
            else -> "Doblá $g$por"
        }
    }
}

/* ---------- Formatos ---------- */
fun textoDistancia(m: Double) = if (m < 995) "${(m / 10).roundToInt() * 10} m" else "%.1f km".format(m / 1000).replace('.', ',')
fun textoDuracion(seg: Double): String {
    val m = max(1, (seg / 60).roundToInt())
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}
