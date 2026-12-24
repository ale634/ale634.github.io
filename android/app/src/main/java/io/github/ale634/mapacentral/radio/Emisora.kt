package io.github.ale634.mapacentral.radio

import io.github.ale634.mapacentral.Ajustes
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

data class Emisora(
    val id: String,
    val nombre: String,
    val url: String,
    val logo: String,
    val info: String,
    val frecuencia: String,
    val hls: Boolean,
) {
    fun aJson(): JSONObject = JSONObject().put("id", id).put("nombre", nombre).put("url", url)
        .put("logo", logo).put("info", info).put("frecuencia", frecuencia).put("hls", hls)

    companion object {
        fun deJson(o: JSONObject) = Emisora(
            o.getString("id"), o.getString("nombre"), o.getString("url"),
            o.getString("logo"), o.getString("info"), o.getString("frecuencia"), o.getBoolean("hls"),
        )
    }
}

private val TILDES = Regex("\\p{Mn}+")
/** Texto sin tildes y en minúsculas, para comparar. */
fun normalizar(s: String) = TILDES.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()

private val BANDA_NUMERO = Regex("""\b(AM|FM)\s*(\d{2,4}(?:\.\d)?)\b""", RegexOption.IGNORE_CASE)
private val NUMERO_BANDA = Regex("""\b(\d{2,4}(?:\.\d)?)\s*(AM|FM)\b""", RegexOption.IGNORE_CASE)
private val NUMERO = Regex("""\b\d{2,4}(?:\.\d)?\b(?!\s*%)""")      // «100% Cumbia» no es una frecuencia

/** Frecuencia AM/FM adivinada por el nombre. Misma regla que mapa/js/radio.js. */
fun frecuencia(nombre: String, extra: String = ""): String {
    Ajustes.FRECUENCIAS[nombre]?.let { return it }
    val t = "$nombre $extra".replace(',', '.')
    fun esFm(v: Double) = v in 87.5..108.0
    fun esAm(v: Double) = v in 530.0..1710.0
    val par = BANDA_NUMERO.find(t)?.destructured?.let { (b, n) -> n to b.uppercase() }
        ?: NUMERO_BANDA.find(t)?.destructured?.let { (n, b) -> n to b.uppercase() }
    if (par != null) {
        val v = par.first.toDouble()
        if (par.second == "FM" && esFm(v) || par.second == "AM" && esAm(v)) return "${par.first} ${par.second}"
    }
    for (m in NUMERO.findAll(t)) {
        val v = m.value.toDouble()
        if (esFm(v)) return "${m.value} FM"
        if (esAm(v) && '.' !in m.value) return "${m.value} AM"
    }
    return ""
}

/** Nombre sin la frecuencia, para cuando la frecuencia ya se ve en su propio cartel. */
fun Emisora.nombreSolo(): String {
    if (frecuencia.isEmpty()) return nombre
    val n = frecuencia.substringBefore(' ').replace(".", "[.,]")
    return nombre.replace(Regex("""\s*(?:\b(?:AM|FM)\s*)?\b$n(?:\s*(?:AM|FM)\b)?""", RegexOption.IGNORE_CASE), "").trim().ifEmpty { nombre }
}

/** Respuesta de Radio Browser → emisoras, sin repetidas. A diferencia de la web, acepta http y HLS. */
fun leerRadioBrowser(texto: String): List<Emisora> {
    val a = JSONArray(texto)
    return List(a.length()) { a.getJSONObject(it) }.mapNotNull { o ->
        fun t(k: String) = if (o.isNull(k)) "" else o.optString(k).trim()
        val nombre = t("name")
        val url = t("url_resolved").ifEmpty { t("url") }
        if (nombre.isEmpty() || !Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(url)) return@mapNotNull null
        val etiquetas = t("tags")
        Emisora(
            id = t("stationuuid"), nombre = nombre, url = url,
            logo = t("favicon").takeIf { it.startsWith("http") }.orEmpty(),
            info = listOf(t("state"), etiquetas.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(2).joinToString(", "))
                .filter { it.isNotEmpty() }.joinToString(" · "),
            frecuencia = frecuencia(nombre, etiquetas),
            hls = o.optInt("hls") == 1,
        )
    }.distinctBy { normalizar(it.nombre) }
}

/** Título que manda la radio; null si no dice nada útil. */
fun cancionUtil(titulo: String?, emisora: String): String? = titulo?.trim()?.takeIf {
    it.isNotEmpty() && it.any(Char::isLetterOrDigit) &&
        normalizar(it) !in setOf("unknown", "untitled", normalizar(emisora))
}
