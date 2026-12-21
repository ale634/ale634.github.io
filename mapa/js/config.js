/* =========================================================
   AJUSTES DEL MAPA
   Lo que más se suele cambiar está acá: vista inicial, área,
   zona horaria y los servicios gratuitos que usa el mapa.
   ========================================================= */
export const CONFIG = {
  // Vista al abrir: centro [longitud, latitud], acercamiento, inclinación 3D y giro
  vista: { centro: [-57.585, -25.29], zoom: 12.6, inclinacion: 52, giro: -12, zoomMin: 9, zoomMax: 19 },

  // Área donde se puede mover el mapa: [[oeste, sur], [este, norte]]
  limites: [[-58.1, -26.1], [-56.85, -24.8]],

  // Hora oficial que usa el ambiente (día, atardecer, noche)
  zonaHoraria: 'America/Asuncion',

  // Punto donde se consulta el clima real y cada cuántos minutos se actualiza
  clima: { lat: -25.30, lon: -57.60, cadaMinutos: 15 },

  // Buscador: país y caja de búsqueda "oeste,norte,este,sur"
  busqueda: { pais: 'py', caja: '-57.9,-25.0,-57.0,-25.95', nombreZona: 'Asunción y Central' },

  // Rutas: metros de desvío antes de recalcular, espera mínima entre recálculos y distancia de llegada
  ruta: { desvio: { car: 45, bike: 30, foot: 30 }, esperaRecalculoSeg: 20, llegadaMetros: 30 },

  // Servicios gratuitos (todos usan datos de OpenStreetMap salvo el clima)
  servicios: {
    mapa: 'tiles.openfreemap.org/planet',                           // dibujo del mapa (OpenFreeMap)
    letras: 'tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf',  // letras de los nombres
    clima: 'https://api.open-meteo.com/v1/forecast',                 // clima real (Open-Meteo)
    detalles: 'https://overpass-api.de/api/interpreter',             // horarios, teléfonos (Overpass)
    buscador: 'https://nominatim.openstreetmap.org/search',          // buscador (Nominatim)
    rutas: {                                                         // rutas (OSRM de FOSSGIS); se prueban en orden
      car: ['https://routing.openstreetmap.de/routed-car/route/v1/driving/', 'https://router.project-osrm.org/route/v1/driving/'],
      bike: ['https://routing.openstreetmap.de/routed-bike/route/v1/driving/'],
      foot: ['https://routing.openstreetmap.de/routed-foot/route/v1/driving/']
    }
  },

  // Tu intermediario de Cloudflare (cloudflare/radio-info.js): nombre de la canción y clave de TomTom.
  // Vacío = cada celular lo pega en la radio → Todas → Nombre de la canción.
  intermediario: '',

  // Tráfico en vivo con TomTom (la clave la pega cada uno en el mapa y queda solo en su celular)
  trafico: {
    tiles: 'https://api.tomtom.com/maps/orbis/traffic/flow/vector/tile/{z}/{x}/{y}?apiVersion=2&key=',
    rutas: 'https://api.tomtom.com/maps/orbis/routing/routes/calculate?apiVersion=3&key=',
    // Colores según la velocidad comparada con la normal de esa calle (1 = sin demora)
    colores: { parado: '#ff1f4b', lento: '#ff8a1f', normal: '#ffd23f', libre: '#2bdc8c' },
    mostrarLibres: true,          // pintar de verde las calles sin demora
    puntosDePaso: 8               // máximo de puntos que se usan para que la ruta siga el camino de TomTom
  },

  // Radio por internet (Radio Browser: directorio abierto y gratuito, sin clave)
  radio: {
    pais: 'PY',                // emisoras de este país (código de 2 letras)
    cantidad: 200,             // cuántas emisoras pedir, las más escuchadas primero
    servidores: [              // servidores de Radio Browser; se prueban en orden
      'https://de1.api.radio-browser.info',
      'https://de2.api.radio-browser.info',
      'https://fi1.api.radio-browser.info',
      'https://all.api.radio-browser.info'
    ],
    estaticaMs: 650,           // duración del ruido de estática al cambiar de emisora (0 = sin estática)
    volumen: 0.9,
    // Cada cuántos segundos se pregunta qué canción suena (usa CONFIG.intermediario)
    queSuena: { cadaSeg: 20 },
    // Frecuencias que no se pueden adivinar por el nombre de la emisora: 'Nombre exacto': '99.1 FM'
    frecuencias: {},
    // Vista de radio: acercamiento e inclinación del minimapa, y si gira según hacia dónde vas
    minimapa: { zoom: 16.3, inclinacion: 30, girarConRumbo: true }
  },

  // Segundos de espera antes de mostrar el diagnóstico si el mapa no carga
  esperaDiagnosticoSeg: 15
};
