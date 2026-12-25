package io.github.ale634.mapacentral

/** Lo que más se suele cambiar. Son los mismos ajustes que mapa/js/config.js en la web. */
object Ajustes {
    // Vista al abrir
    const val LAT = -25.29
    const val LON = -57.585
    const val ZOOM = 12.6
    const val INCLINACION = 52.0
    const val GIRO = -12.0
    const val ZOOM_MIN = 9.0
    const val ZOOM_MAX = 19.0

    // Área donde se puede mover el mapa
    const val OESTE = -58.1
    const val SUR = -26.1
    const val ESTE = -56.85
    const val NORTE = -24.8

    // Siguiendo tu ubicación: acercamiento, inclinación y velocidad (m/s) desde la que gira con el rumbo
    const val ZOOM_SEGUIR = 16.3
    const val INCLINACION_SEGUIR = 50.0
    const val VELOCIDAD_GIRO = 2.5f

    // Vista de radio: acercamiento e inclinación del minimapa, y cuántas emisoras muestra el dial
    const val ZOOM_MINI = 16.3
    const val INCLINACION_MINI = 30.0
    const val EMISORAS_DIAL = 40

    // Hora y clima que cambian los colores
    const val ZONA_HORARIA = "America/Asuncion"
    const val CLIMA_URL = "https://api.open-meteo.com/v1/forecast?latitude=-25.30&longitude=-57.60" +
        "&current=temperature_2m,weather_code&daily=sunrise,sunset&timezone=America%2FAsuncion&forecast_days=1"
    const val CLIMA_CADA_MIN = 15

    // Radio
    const val PAIS = "PY"
    const val CANTIDAD = 300
    const val HORAS_LISTA = 12          // cada cuántas horas se vuelve a pedir la lista
    const val ESTATICA_MS = 650L        // ruido al cambiar de emisora: duración mínima (0 = sin estática)
    const val ESTATICA_VOLUMEN = .35f
    const val REINTENTOS = 6            // si se corta la señal, cuántas veces intenta volver
    val SERVIDORES = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://all.api.radio-browser.info",
    )
    // Frecuencias que no se pueden adivinar por el nombre: "Nombre exacto" to "99.1 FM"
    val FRECUENCIAS = mapOf<String, String>()

    // Buscador: país y caja "oeste,norte,este,sur"
    const val BUSCADOR = "https://nominatim.openstreetmap.org/search"
    const val BUSCAR_PAIS = "py"
    const val BUSCAR_CAJA = "-57.9,-25.0,-57.0,-25.95"
    const val BUSCAR_ZONA = "Asunción y Central"
    const val DETALLES = "https://overpass-api.de/api/interpreter"      // horarios y teléfonos

    // Rutas y tráfico de Mapbox, a través del intermediario de Cloudflare (ahí está la clave)
    const val INTERMEDIARIO = "https://radio-info.alej-armin.workers.dev"
    const val LLEGADA_M = 30.0              // a cuántos metros del destino se da por llegado
    const val ESPERA_RECALCULO_SEG = 20     // espera mínima entre dos recálculos
    const val PRECISION_MAX_M = 60f         // posiciones menos exactas que esto no cuentan como desvío
    const val REVISAR_MIN = 3               // navegando: cada cuántos minutos busca un camino más rápido
    const val AHORRO_MIN = 2                // y cuántos minutos tiene que ahorrar para cambiar
    const val ZOOM_NAVEGAR = 17.0
    const val INCLINACION_NAVEGAR = 60.0

    const val AGENTE = "MapaCentral/0.4 (Android)"
}
