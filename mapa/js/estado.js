/* Estado compartido entre las partes del mapa.
   main.js guarda acá el mapa creado y avisa cuando terminó de cargar. */
export const app = {
  map: null,     // el mapa de MapLibre
  ready: false   // true cuando el mapa terminó su primera carga
};
