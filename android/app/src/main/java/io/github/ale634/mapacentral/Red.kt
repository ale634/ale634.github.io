package io.github.ale634.mapacentral

import java.net.HttpURLConnection
import java.net.URL

class ErrorHttp(val codigo: Int) : Exception("HTTP $codigo")

/** Descarga un texto; con [formulario] lo envía por POST. Bloquea: llamar siempre desde Dispatchers.IO. */
fun bajarTexto(url: String, formulario: String? = null, esperaMs: Int = 9000): String {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 9000
        c.readTimeout = esperaMs
        c.setRequestProperty("User-Agent", Ajustes.AGENTE)
        if (formulario != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(formulario.toByteArray()) }
        }
        if (c.responseCode !in 200..299) throw ErrorHttp(c.responseCode)
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}
