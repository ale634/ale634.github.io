package io.github.ale634.mapacentral.mapa

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/** Una paleta: nombre del color → "#rrggbb" (String) u opacidad (Double). */
typealias Paleta = Map<String, Any>

/** Salida y puesta del sol, en minutos desde la medianoche. */
data class Sol(val sale: Double, val pone: Double)

/** Colores del mapa según la hora y el clima. Mismas cuentas que mapa/js/paletas.js. */
class Colores(json: String) {
    class Pintura(val capa: String, val propiedad: String, val color: String)
    private class Clima(val k: Double, val dia: String, val noche: String)

    private val raiz = JSONObject(json)
    private val paletas: Map<String, Paleta> = raiz.getJSONObject("paletas").let { p ->
        p.keys().asSequence().associateWith { n ->
            val o = p.getJSONObject(n)
            o.keys().asSequence().associateWith { k ->
                o.get(k).let { v -> if (v is Number) v.toDouble() else v as String }
            }
        }
    }
    private val climas = raiz.getJSONObject("climas").let { c ->
        c.keys().asSequence().associateWith { n ->
            c.getJSONObject(n).let { Clima(it.getDouble("k"), it.getString("c"), it.getString("n")) }
        }
    }
    /** Qué color de la paleta pinta cada capa. */
    val pintura: List<Pintura> = raiz.getJSONArray("pintura").let { a ->
        List(a.length()) { i -> a.getJSONArray(i).let { Pintura(it.getString(0), it.getString(1), it.getString(2)) } }
    }

    fun paleta(minuto: Double, sol: Sol, clima: String) = conClima(segunHora(minuto, sol), clima)

    private fun segunHora(minuto: Double, sol: Sol): Paleta {
        val hitos = listOf(
            sol.sale - 75 to "night", sol.sale to "dawn", sol.sale + 100 to "day",
            sol.pone - 110 to "day", sol.pone - 15 to "golden", sol.pone + 55 to "night",
        )
        val m = if (minuto < hitos[0].first) minuto + 1440 else minuto
        for ((a, b) in hitos.zipWithNext()) {
            if (m >= a.first && m < b.first) {
                return mezclar(paletas.getValue(a.second), paletas.getValue(b.second), suave((m - a.first) / (b.first - a.first)))
            }
        }
        return paletas.getValue("night")
    }

    private fun conClima(p: Paleta, clima: String): Paleta {
        val c = climas[clima] ?: return p
        val noche = luz(p["land"] as String) < .3
        val hacia = if (noche) c.noche else c.dia
        val base = if (noche) c.k * .55 else c.k
        val o = p.mapValues { (k, v) ->
            if (v !is String || k in FIJOS) v else mezcla(v, hacia, if (k in VIVOS) base * .45 else base)
        }.toMutableMap()
        if (clima == "rain" || clima == "storm") o["glowOp"] = minOf(.75, (p["glowOp"] as Double) + .22)
        return o
    }

    companion object {
        private val FIJOS = setOf("label", "halo", "city")
        private val VIVOS = setOf("hwy", "major", "main", "glow", "waterEdge", "bnd")

        private fun suave(t: Double) = if (t < .5) 2 * t * t else 1 - (-2 * t + 2).pow(2) / 2
        private fun rgb(h: String) = listOf(1, 3, 5).map { h.substring(it, it + 2).toInt(16) }
        fun mezcla(a: String, b: String, t: Double): String {
            val x = rgb(a); val y = rgb(b)
            return "#" + x.indices.joinToString("") { i ->
                (x[i] + (y[i] - x[i]) * t).roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0')
            }
        }
        private fun mezclar(a: Paleta, b: Paleta, t: Double): Paleta = a.mapValues { (k, v) ->
            val w = b.getValue(k)
            if (v is Double) v + (w as Double - v) * t else mezcla(v as String, w as String, t)
        }
        private fun luz(h: String) = rgb(h).let { (r, g, b) -> (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255 }

        /** Aproximación para Asunción, hasta que llegue el dato real. */
        fun solAproximado(diaDelAnio: Int): Sol {
            val c = cos(2 * PI * (diaDelAnio - 172) / 365)
            return Sol((6.1 + 0.88 * c) * 60, (18.55 - 1.0 * c) * 60)
        }

        /** Código de Open-Meteo → clima del mapa. */
        fun climaDeCodigo(codigo: Int) = when (codigo) {
            in 0..2 -> "clear"
            3 -> "cloudy"
            45, 48 -> "fog"
            in 95..99 -> "storm"
            in 51..67, in 80..82 -> "rain"
            else -> "cloudy"
        }
    }
}
