package io.github.ale634.mapacentral.pantalla

import io.github.ale634.mapacentral.radio.Nivel
import java.text.Normalizer
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Lo que se dicen la app y la pantalla auxiliar (esp32/src/tablero.h). Cada mensaje es una letra
 * que dice qué es y los datos separados por 0x1F. La placa contesta con una sola letra por toque.
 */
object Protocolo {
    // Tienen que ser iguales a los de esp32/src/ajustes.h
    val SERVICIO: UUID = UUID.fromString("6d617061-6365-4e74-8261-6c0065733200")
    val ESTADO: UUID = UUID.fromString("6d617061-6365-4e74-8261-6c0065733201")
    val ORDEN: UUID = UUID.fromString("6d617061-6365-4e74-8261-6c0065733202")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** Tamaño de paquete que se pide. Los mensajes llevan 3 bytes menos. */
    const val MTU = 247

    private const val SEP = '\u001F'

    fun radio(estado: Int, frecuencia: String, emisora: String) = armar('R', "$estado", texto(frecuencia, 16), texto(emisora, 90))
    fun cancion(t: String) = armar('C', texto(t, 180))
    fun hora(t: String) = armar('H', t)
    fun velocidad(kmh: Int, zona: String) = armar('V', if (kmh < 0) "" else "$kmh", texto(zona, 60))
    fun sinViaje() = armar('G', "0", "", "", "", "", "", "", "")

    /** [estado]: 1 guiando, 2 recalculando, 3 buscando ubicación. */
    fun viaje(estado: Int, dibujo: Char, angulo: Int, distancia: String, indicacion: String, falta: String, faltaDistancia: String, llegada: String) =
        armar('G', "$estado", "$dibujo", "$angulo", texto(distancia, 16), texto(indicacion, 150), texto(falta, 16), texto(faltaDistancia, 16), texto(llegada, 8))

    fun ondas(n: Nivel) = byteArrayOf('O'.code.toByte(), byte(n.graves), byte(n.medios), byte(n.agudos))
    private fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255).roundToInt().toByte()

    private fun armar(tipo: Char, vararg campos: String) = (tipo + campos.joinToString(SEP.toString())).toByteArray()

    private val IGUALES = mapOf('“' to "\"", '”' to "\"", '‘' to "'", '’' to "'", '–' to "-", '—' to "-", '\u00A0' to " ", '\t' to " ", '\n' to " ")
    private const val GUARANI = "ĨĩŨũẼẽỸỹ…"
    private val MARCAS = Regex("\\p{Mn}+")

    /** Deja solo letras que la pantalla sabe dibujar (esp32/herramientas/fuentes.py) y corta a [bytes] sin partir ninguna. */
    fun texto(t: String, bytes: Int): String {
        val s = StringBuilder()
        var n = 0
        for (c in Normalizer.normalize(t, Normalizer.Form.NFC)) {
            val r = when {
                c in ' '..'~' || c in '¡'..'ÿ' && c != '\u00AD' || c in GUARANI -> c.toString()
                c in IGUALES -> IGUALES.getValue(c)
                else -> MARCAS.replace(Normalizer.normalize(c.toString(), Normalizer.Form.NFD), "").filter { it in ' '..'~' }
            }
            n += r.toByteArray().size
            if (n > bytes) break
            s.append(r)
        }
        return s.toString().replace(Regex(" {2,}"), " ").trim()
    }
}
