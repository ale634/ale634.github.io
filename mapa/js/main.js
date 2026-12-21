/* =========================================================
   ARRANQUE DEL MAPA
   Crea el mapa y conecta cada parte. Si querés agregar una función
   nueva, hacela en su propio archivo con una función iniciarX()
   y llamala acá abajo.
   ========================================================= */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $ } from './util.js';
import { crearEstilo } from './estilo.js';
import { conectarIconos } from './iconos.js';
import { currentLook, applyLook, iniciarAmbiente } from './ambiente.js';
import { registrarDescargas, seguirCarga, ocultarCarga } from './carga.js';
import { iniciarLugares, renderFavs } from './lugares.js';
import { iniciarFiltros } from './filtros.js';
import { iniciarBusqueda } from './busqueda.js';
import { iniciarRutas } from './rutas.js';
import { iniciarControles, updateZone } from './controles.js';
import { iniciarRadio } from './radio.js';
import { iniciarTrafico } from './trafico.js';
import { iniciarVistaRadio } from './vista-radio.js';

function arrancar() {
  if (!window.maplibregl) {
    $('#smsg').textContent = 'No se pudo cargar el motor del mapa. Revisá tu conexión a internet y volvé a abrir la página.';
    return;
  }
  registrarDescargas();

  const v = CONFIG.vista;
  try {
    app.map = new maplibregl.Map({
      container: 'map',
      style: crearEstilo(currentLook().p),
      center: v.centro, zoom: v.zoom, pitch: v.inclinacion, bearing: v.giro,
      minZoom: v.zoomMin, maxZoom: v.zoomMax, maxPitch: 70,
      maxBounds: CONFIG.limites,
      attributionControl: false, fadeDuration: 150
    });
  } catch (e) {
    $('#smsg').textContent = 'Este navegador no puede dibujar el mapa porque tiene los gráficos 3D (WebGL) desactivados. Probá con Chrome actualizado.';
    return;
  }
  const map = app.map;
  map.addControl(new maplibregl.AttributionControl({compact:true}), 'top-left');
  conectarIconos(map);
  seguirCarga(map);

  // Cada parte se prepara sola
  iniciarAmbiente();
  iniciarFiltros();
  iniciarLugares();
  iniciarBusqueda();
  iniciarRutas();
  iniciarControles();
  iniciarRadio();
  iniciarTrafico();
  iniciarVistaRadio();

  map.on('load', () => {
    app.ready = true;
    setTimeout(() => { const a = document.querySelector('.maplibregl-ctrl-attrib'); if (a) a.classList.remove('maplibregl-compact-show'); }, 3500);
    applyLook(); renderFavs(); ocultarCarga();
    setTimeout(() => updateZone(true), 600);
  });
}

arrancar();
