package io.github.ale634.mapacentral.radio

import android.content.Context
import androidx.core.content.edit
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.bajarTexto
import org.json.JSONArray
import org.json.JSONObject

/** Lo que queda guardado en el equipo: lista de emisoras, favoritas y la última escuchada. */
class Guardado(ctx: Context) {
    private val p = ctx.getSharedPreferences("radio", Context.MODE_PRIVATE)

    var favoritas: List<String>
        get() = p.getString("favoritas", "")!!.split(',').filter { it.isNotEmpty() }
        set(v) = p.edit { putString("favoritas", v.joinToString(",")) }

    /** Ronda que estaba sonando y en qué emisora iba, para retomarla. */
    fun guardarRonda(l: List<Emisora>) = p.edit { putString("ronda", JSONArray(l.map { it.aJson() }).toString()) }
    fun ronda() = emisoras("ronda")
    var ultima: String
        get() = p.getString("ultima", "")!!
        set(v) = p.edit { putString("ultima", v) }

    fun lista() = emisoras("lista")
    fun listaVencida() = System.currentTimeMillis() - p.getLong("listaFecha", 0) > Ajustes.HORAS_LISTA * 3_600_000L

    /** Pide la lista a Radio Browser, probando los servidores en orden. Bloquea. */
    fun bajarLista(): List<Emisora> {
        var error: Exception? = null
        for (s in Ajustes.SERVIDORES) {
            try {
                val l = leerRadioBrowser(
                    bajarTexto("$s/json/stations/search?countrycode=${Ajustes.PAIS}&hidebroken=true&order=clickcount&reverse=true&limit=${Ajustes.CANTIDAD}")
                )
                if (l.isEmpty()) continue
                p.edit {
                    putString("lista", JSONArray(l.map { it.aJson() }).toString())
                    putLong("listaFecha", System.currentTimeMillis())
                }
                return l
            } catch (e: Exception) { error = e }
        }
        throw error ?: IllegalStateException("lista vacía")
    }

    private fun emisoras(clave: String): List<Emisora> = try {
        val a = JSONArray(p.getString(clave, "[]"))
        List(a.length()) { Emisora.deJson(a.get(it) as JSONObject) }
    } catch (e: Exception) { emptyList() }
}
