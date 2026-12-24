package io.github.ale634.mapacentral.lugares

import io.github.ale634.mapacentral.Ajustes
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

data class Lugar(
    val nombre: String, val grupo: String, val sub: String, val clase: String, val lat: Double, val lon: Double,
    val direccion: String = "", val osm: String = "",
) {
    /** Punto marcado a mano: no tiene horarios ni nombre propio. */
    val marcado get() = sub == "pin"
    val id get() = String.format(Locale.ROOT, "%s|%.5f|%.5f", nombre, lat, lon)

    fun aJson(): JSONObject = JSONObject().put("name", nombre).put("group", grupo).put("sub", sub).put("cls", clase)
        .put("lat", lat).put("lon", lon).put("addr", direccion).put("osm", osm)

    companion object {
        // Mismos nombres que cpy.favs en la web
        fun deJson(o: JSONObject) = Lugar(
            o.getString("name"), o.optString("group", "otros"), o.optString("sub"), o.optString("cls"),
            o.getDouble("lat"), o.getDouble("lon"), o.optString("addr"), o.optString("osm"),
        )
    }
}

class Categoria(val id: String, val nombre: String)

/** Categorías y tipos de lugar, exportados de mapa/js/categorias.js. */
class Categorias(json: String) {
    private val raiz = JSONObject(json)
    val todas = raiz.getJSONArray("categorias").let { a -> List(a.length()) { i -> a.getJSONObject(i).let { Categoria(it.getString("id"), it.getString("nombre")) } } }
    private val clases = raiz.getJSONObject("clases")
    private val tipos = raiz.getJSONObject("tipos")
    private val regla = raiz.getJSONArray("regla")

    fun grupo(sub: String, clase: String) = clases.optString(sub).ifEmpty { clases.optString(clase) }.ifEmpty { "otros" }
    fun nombre(id: String) = todas.find { it.id == id }?.nombre ?: "Otros lugares"
    fun tipo(sub: String, clase: String): String {
        val t = tipos.optString(sub).ifEmpty { tipos.optString(clase) }
        return t.ifEmpty { sub.replace('_', ' ').replaceFirstChar { it.uppercase() } }.ifEmpty { "Lugar" }
    }

    /** Filtro de la capa de lugares: todos los que tienen nombre, o solo una categoría. */
    fun filtro(id: String?): String {
        val conNombre = JSONArray().put("has").put("name")
        return (if (id == null) conNombre else JSONArray().put("all").put(conNombre).put(JSONArray().put("==").put(regla).put(id))).toString()
    }
}

/* ---------- Buscador (Nominatim) ---------- */
fun direccionBusqueda(q: String) = "${Ajustes.BUSCADOR}?format=jsonv2&limit=10&countrycodes=${Ajustes.BUSCAR_PAIS}" +
    "&accept-language=es&bounded=1&viewbox=${Ajustes.BUSCAR_CAJA}&q=${URLEncoder.encode(q, "UTF-8")}"

fun leerBusqueda(json: String, c: Categorias): List<Lugar> = JSONArray(json).let { a ->
    List(a.length()) { a.getJSONObject(it) }.map { o ->
        val nombre = if (o.isNull("name")) "" else o.getString("name")
        val completo = o.optString("display_name").split(',').map { it.trim() }
        val sub = o.optString("type")
        val clase = o.optString("category")
        Lugar(
            nombre.ifEmpty { completo[0] }, c.grupo(sub, clase), sub, clase, o.getDouble("lat"), o.getDouble("lon"),
            completo.drop(1).take(3).joinToString(", "),
            if (o.has("osm_type") && o.has("osm_id")) "${o.getString("osm_type")}(${o.getLong("osm_id")})" else "",
        )
    }
}

/* ---------- Horarios y contacto (Overpass) ---------- */
class Dato(val nombre: String, val valor: String, val enlace: String? = null)

fun consultaDetalles(l: Lugar): String {
    val q = if (l.osm.isNotEmpty()) "${l.osm};" else {
        val n = l.nombre.replace("\\", "\\\\").replace("\"", "\\\"")
        "nwr(around:70,${l.lat},${l.lon})[\"name\"=\"$n\"];"
    }
    return "data=" + URLEncoder.encode("[out:json][timeout:12];${q}out tags center 1;", "UTF-8")
}

fun leerDetalles(json: String): List<Dato> {
    val t = JSONObject(json).optJSONArray("elements")?.optJSONObject(0)?.optJSONObject("tags") ?: return emptyList()
    fun uno(vararg claves: String) = claves.firstNotNullOfOrNull { t.optString(it).ifEmpty { null } }
    return buildList {
        uno("opening_hours")?.let { add(Dato("Horario", horario(it))) }
        uno("phone", "contact:phone", "contact:mobile")?.let { add(Dato("Teléfono", it, "tel:" + it.substringBefore(';').filter { c -> c.isDigit() || c == '+' })) }
        uno("website", "contact:website", "contact:facebook", "contact:instagram")?.let {
            val web = Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(it)
            add(Dato("Web", it.replace(Regex("^https?://(www\\.)?"), "").trimEnd('/'), if (web) it else "https://$it"))
        }
        uno("cuisine")?.let { add(Dato("Cocina", it.replace(";", ", ").replace('_', ' '))) }
        val calle = listOfNotNull(uno("addr:street"), uno("addr:housenumber")).joinToString(" ")
        listOfNotNull(calle.ifEmpty { null }, uno("addr:city")).joinToString(", ").ifEmpty { null }?.let { add(Dato("Dirección", it)) }
        uno("brand")?.let { add(Dato("Marca", it)) }
        if (uno("delivery") == "yes") add(Dato("Delivery", "Sí"))
        when (uno("wheelchair")) { "yes" -> "Sí"; "limited" -> "En parte"; "no" -> "No"; else -> null }?.let { add(Dato("Accesible", it)) }
    }
}

private val DIAS = mapOf("Mo" to "lun", "Tu" to "mar", "We" to "mié", "Th" to "jue", "Fr" to "vie", "Sa" to "sáb", "Su" to "dom", "PH" to "feriados", "off" to "cerrado", "closed" to "cerrado")
/** Pasa el horario de OpenStreetMap a algo legible: «Mo-Fr 08:00-18:00» → «lun a vie 08:00 a 18:00». */
fun horario(h: String): String {
    if (h.trim() == "24/7") return "Abierto las 24 horas"
    return h.replace(Regex("\\b(Mo|Tu|We|Th|Fr|Sa|Su|PH|off|closed)\\b")) { DIAS.getValue(it.value) }
        .replace(Regex("(?<=[a-zé\\d])\\s*-\\s*(?=[a-z\\d])"), " a ").replace(Regex("\\s*;\\s*"), "\n")
}
