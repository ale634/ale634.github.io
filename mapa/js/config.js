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

  // Segundos de espera antes de mostrar el diagnóstico si el mapa no carga
  esperaDiagnosticoSeg: 15
};
