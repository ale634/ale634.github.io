package io.github.ale634.mapacentral.mapa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.bajarTexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

/** Hora de Paraguay y clima real: definen el reloj de arriba y los colores del mapa. */
class Ambiente(private val colores: Colores) {
    var paleta by mutableStateOf<Paleta>(emptyMap()); private set
    var hora by mutableStateOf(""); private set
    var clima by mutableStateOf(""); private set

    private var estado = "clear"
    private var sol: Sol? = null
    private var ultimoPedido = 0L

    init { actualizar() }

    /** Se queda corriendo mientras la pantalla está a la vista. */
    suspend fun seguir() {
        while (true) {
            actualizar()
            if (System.currentTimeMillis() - ultimoPedido > Ajustes.CLIMA_CADA_MIN * 60_000L) {
                pedirClima()
                actualizar()
            }
            delay(20_000)
        }
    }

    private fun actualizar() {
        val t = ZonedDateTime.now(ZoneId.of(Ajustes.ZONA_HORARIA))
        hora = "%02d:%02d".format(t.hour, t.minute)
        paleta = colores.paleta(t.hour * 60.0 + t.minute, sol ?: Colores.solAproximado(t.dayOfYear), estado)
    }

    private suspend fun pedirClima() {
        try {
            val j = JSONObject(withContext(Dispatchers.IO) { bajarTexto(Ajustes.CLIMA_URL) })
            val ahora = j.getJSONObject("current")
            val dia = j.getJSONObject("daily")
            fun minutos(clave: String) = LocalTime.parse(dia.getJSONArray(clave).getString(0).substring(11, 16)).let { it.hour * 60.0 + it.minute }
            sol = Sol(minutos("sunrise"), minutos("sunset"))
            estado = Colores.climaDeCodigo(ahora.getInt("weather_code"))
            clima = "${ahora.getDouble("temperature_2m").roundToInt()}° · ${NOMBRES[estado]}"
            ultimoPedido = System.currentTimeMillis()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin internet: sigue con el último clima y prueba de nuevo en la próxima vuelta
        }
    }

    private companion object {
        val NOMBRES = mapOf("clear" to "Despejado", "cloudy" to "Nublado", "rain" to "Lluvia", "storm" to "Tormenta", "fog" to "Niebla")
    }
}
