/* Tráfico en vivo con TomTom: calles pintadas según cuánto se tarda (verde, amarillo,
   naranja, rojo) y rutas que esquivan los atascos (rutas.js usa rutaTomTom).
   La clave de TomTom la pega cada uno en el panel "Tráfico" y queda solo en su celular. */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, store, toast } from './util.js';
import { openSheet, sheetKind } from './hoja.js';

const T = CONFIG.trafico;
const CLAVE = 'cpy.tomtom', CLAVE_ON = 'cpy.trafico';
export const claveTomTom = () => store.get(CLAVE, '');
const activo = () => !!claveTomTom() && store.get(CLAVE_ON, true);

/* ---------- Capa de tráfico ---------- */
const C = T.colores;
const COLOR = ['case', ['boolean', ['get', 'road_closure'], false], C.parado,
  ['step', ['coalesce', ['get', 'relative_speed'], 1], C.parado, .35, C.lento, .6, C.normal, .85, C.libre]];
const FILTRO = T.mostrarLibres ? ['all'] : ['any', ['<', ['coalesce', ['get', 'relative_speed'], 1], .85], ['boolean', ['get', 'road_closure'], false]];
const ANCHO = ['interpolate', ['exponential', 1.6], ['zoom'], 10, 1.2, 14, 3, 17, 7, 19, 12];

function ponerCapa() {
  const map = app.map;
  quitarCapa();
  map.addSource('trafico', {type: 'vector', tiles: [T.tiles + encodeURIComponent(claveTomTom())], minzoom: 5, maxzoom: 18,
    attribution: '<a href="https://www.tomtom.com" target="_blank" rel="noopener">© TomTom</a>'});
  const antes = map.getLayer('route-glow') ? 'route-glow' : undefined;
  map.addLayer({id: 'trafico-brillo', type: 'line', source: 'trafico', 'source-layer': 'Traffic flow', filter: FILTRO,
    layout: {'line-join': 'round', 'line-cap': 'round'},
    paint: {'line-color': COLOR, 'line-width': ['*', ANCHO, 2.6], 'line-blur': ['*', ANCHO, 1.2], 'line-opacity': .35}}, antes);
  map.addLayer({id: 'trafico', type: 'line', source: 'trafico', 'source-layer': 'Traffic flow', filter: FILTRO,
    layout: {'line-join': 'round', 'line-cap': 'round'},
    paint: {'line-color': COLOR, 'line-width': ANCHO, 'line-opacity': .9}}, antes);
}
function quitarCapa() {
  const map = app.map;
  ['trafico', 'trafico-brillo'].forEach(id => { if (map.getLayer(id)) map.removeLayer(id); });
  if (map.getSource('trafico')) map.removeSource('trafico');
}
function aplicar(alCargar) {
  if (!app.ready && !alCargar) return;
  activo() ? ponerCapa() : quitarCapa();
  $('#b-traf').classList.toggle('on', activo());
}

/* ---------- Ruta con tráfico (la pide rutas.js) ---------- */
// Devuelve {camino:[[lon,lat],…], dur, demora, largo} o null si no hay clave o falla
export async function rutaTomTom(a, b) {
  const key = claveTomTom(); if (!key) return null;
  try {
    const r = await fetch(T.rutas + encodeURIComponent(key), {
      method: 'POST', signal: AbortSignal.timeout(12000),
      headers: {'Content-Type': 'application/json', 'Attributes': 'routes(summary, legs)', 'Accept-Language': 'es-ES'},
      body: JSON.stringify({routePlanningLocations: {origin: {type: 'Point', coordinates: a}, destination: {type: 'Point', coordinates: b}}, traffic: 'live', travelMode: 'car', routeType: 'fast'})
    });
    if (r.status === 401 || r.status === 403) { toast('TomTom rechazó la clave. Revisala en el panel Tráfico.', 4200); return null; }
    if (!r.ok) return null;
    const ru = ((await r.json()).routes || [])[0]; if (!ru) return null;
    const camino = (ru.legs || []).flatMap(l => (l.path && l.path.coordinates) || []);
    const s = ru.summary || {};
    return camino.length > 1 ? {camino, dur: s.travelDurationInSeconds, demora: s.trafficDelayDurationInSeconds || 0, largo: s.lengthInMeters} : null;
  } catch (e) { return null; }
}

/* ---------- Panel "Tráfico" ---------- */
function abrirPanel() {
  const k = claveTomTom(), on = activo();
  openSheet(`<h2>Tráfico</h2>
    <p class="lead">${k ? 'Tráfico en vivo de TomTom. Las rutas en auto esquivan los atascos y la hora de llegada los tiene en cuenta.' : 'Pegá tu clave de TomTom para ver el tráfico en vivo y que las rutas esquiven los atascos.'}</p>
    ${k ? `<div class="seg" id="tf-on"><button type="button" data-v="1" class="${on ? 'on' : ''}">Mostrar tráfico</button><button type="button" data-v="0" class="${on ? '' : 'on'}">Ocultar</button></div>
    <div class="tf-ley"><span><i style="background:${C.libre}"></i>Libre</span><span><i style="background:${C.normal}"></i>Más lento</span><span><i style="background:${C.lento}"></i>Lento</span><span><i style="background:${C.parado}"></i>Parado o cerrado</span></div>` : ''}
    <h3>Clave de TomTom</h3>
    <p class="muted">La sacás gratis en developer.tomtom.com → Dashboard → Keys. Queda guardada solo en este celular: no la mandes por chat ni la subas a ningún lado.</p>
    <div class="rinfo-f"><input id="tf-k" type="password" placeholder="Pegá la clave acá" value="${esc(k)}" autocomplete="off" spellcheck="false"><button type="button" class="btn pri" id="tf-ok">Guardar</button></div>
    ${k ? '<div class="acts"><button type="button" class="btn" id="tf-del">Borrar clave</button></div>' : ''}`, 'traffic');
  $('#tf-ok').onclick = () => {
    const v = $('#tf-k').value.trim();
    if (!/^[A-Za-z0-9_-]{16,64}$/.test(v)) { toast('Esa clave no parece de TomTom. Copiala de nuevo.'); return; }
    store.set(CLAVE, v); store.set(CLAVE_ON, true); aplicar(); abrirPanel();
    toast('Listo. Tráfico en vivo activado.', 2600);
  };
  const del = $('#tf-del'); if (del) del.onclick = () => { store.set(CLAVE, ''); aplicar(); abrirPanel(); toast('Clave borrada', 1800); };
  const seg = $('#tf-on'); if (seg) seg.onclick = e => {
    const b = e.target.closest('button'); if (!b) return;
    store.set(CLAVE_ON, b.dataset.v === '1'); aplicar(); if (sheetKind() === 'traffic') abrirPanel();
  };
}

export function iniciarTrafico() {
  $('#b-traf').onclick = abrirPanel;
  app.map.on('load', () => aplicar(true));
  // Si TomTom rechaza la clave en los mosaicos, avisar una vez
  let avisado = false;
  app.map.on('error', e => {
    const st = e && e.error && e.error.status;
    if (!avisado && e.sourceId === 'trafico' && (st === 401 || st === 403)) { avisado = true; toast('TomTom rechazó la clave. Revisala en el panel Tráfico.', 4200); }
  });
}
