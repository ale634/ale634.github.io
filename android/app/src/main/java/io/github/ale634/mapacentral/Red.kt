package io.github.ale634.mapacentral

import java.net.HttpURLConnection
import java.net.URL

/** Descarga un texto. Bloquea: llamar siempre desde Dispatchers.IO. */
fun bajarTexto(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 9000
        c.readTimeout = 9000
        c.setRequestProperty("User-Agent", Ajustes.AGENTE)
        if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}
