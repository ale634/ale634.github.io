/* Tráfico en vivo con Mapbox (cubre Paraguay) o TomTom: calles pintadas según cuánto se tarda (verde, amarillo,
   naranja, rojo) y rutas que esquivan los atascos (rutas.js usa rutaTomTom).
   La clave de TomTom vive como secreto en el intermediario de Cloudflare (cloudflare/radio-info.js),
   así funciona en todos los dispositivos y nunca aparece en el sitio. */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, store, toast, intermediario } from './util.js';
import { openSheet, sheetKind } from './hoja.js';

const T = CONFIG.trafico;
const CLAVE_ON = 'cpy.trafico';
// Qué servicio de tráfico tiene clave en el intermediario de Cloudflare: 'mapbox', 'tomtom' o ''
let prov = '';
export const proveedorTrafico = () => prov;
const hayClave = () => !!prov;
const activo = () => hayClave() && store.get(CLAVE_ON, true);
async function revisarIntermediario() {
  const base = intermediario(); prov = '';
  if (!base) return;
  for (const p of ['mapbox', 'tomtom']) {
    try { const r = await fetch(base + '/' + p + '/estado', {signal: AbortSignal.timeout(8000)}); if ((await r.json())[p]) { prov = p; return; } } catch (e) {}
  }
}

/* ---------- Capa de tráfico ---------- */
const C = T.colores;
// Mapbox marca cada calle como low, moderate, heavy o severe
const COLOR_MB = ['case', ['==', ['get', 'closed'], 'yes'], C.parado,
  ['match', ['get', 'congestion'], 'severe', C.parado, 'heavy', C.lento, 'moderate', C.normal, C.libre]];
const FILTRO_MB = T.mostrarLibres ? ['all'] : ['any', ['in', ['get', 'congestion'], ['literal', ['moderate', 'heavy', 'severe']]], ['==', ['get', 'closed'], 'yes']];
// TomTom da la velocidad comparada con la normal (1 = sin demora)
const COLOR = ['case', ['boolean', ['get', 'road_closure'], false], C.parado,
  ['step', ['coalesce', ['get', 'relative_speed'], 1], C.parado, .35, C.lento, .6, C.normal, .85, C.libre]];
const FILTRO = T.mostrarLibres ? ['all'] : ['any', ['<', ['coalesce', ['get', 'relative_speed'], 1], .85], ['boolean', ['get', 'road_closure'], false]];
const ANCHO = ['interpolate', ['exponential', 1.6], ['zoom'], 10, 1.2, 14, 3, 17, 7, 19, 12];

function ponerCapa() {
  const map = app.map;
  quitarCapa();
  const mb = prov === 'mapbox';
  const url = intermediario() + (mb ? '/mapbox/trafico/{z}/{x}/{y}' : '/tomtom/flujo/{z}/{x}/{y}');
  map.addSource('trafico', {type: 'vector', tiles: [url], minzoom: mb ? 6 : 5, maxzoom: mb ? 16 : 18,
    attribution: mb ? '<a href="https://www.mapbox.com/about/maps/" target="_blank" rel="noopener">© Mapbox</a>' : '<a href="https://www.tomtom.com" target="_blank" rel="noopener">© TomTom</a>'});
  const capa = mb ? 'traffic' : 'Traffic flow', color = mb ? COLOR_MB : COLOR, filtro = mb ? FILTRO_MB : FILTRO;
  const antes = map.getLayer('route-glow') ? 'route-glow' : undefined;
  map.addLayer({id: 'trafico-brillo', type: 'line', source: 'trafico', 'source-layer': capa, filter: filtro,
    layout: {'line-join': 'round', 'line-cap': 'round'},
    paint: {'line-color': color, 'line-width': ['*', ANCHO, 2.6], 'line-blur': ['*', ANCHO, 1.2], 'line-opacity': .35}}, antes);
  map.addLayer({id: 'trafico', type: 'line', source: 'trafico', 'source-layer': capa, filter: filtro,
    layout: {'line-join': 'round', 'line-cap': 'round'},
    paint: {'line-color': color, 'line-width': ANCHO, 'line-opacity': .9}}, antes);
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
  if (prov !== 'tomtom') return null;
  try {
    const r = await fetch(intermediario() + '/tomtom/ruta', {
      method: 'POST', signal: AbortSignal.timeout(12000),
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({routePlanningLocations: {origin: {type: 'Point', coordinates: a}, destination: {type: 'Point', coordinates: b}}, traffic: 'live', travelMode: 'car', routeType: 'fast'})
    });
    if (r.status === 401 || r.status === 403) { toast('El servicio de tráfico rechazó la clave guardada en Cloudflare.', 4200); return null; }
    if (!r.ok) return null;
    const ru = ((await r.json()).routes || [])[0]; if (!ru) return null;
    const camino = (ru.legs || []).flatMap(l => (l.path && l.path.coordinates) || []);
    const s = ru.summary || {};
    return camino.length > 1 ? {camino, dur: s.travelDurationInSeconds, demora: s.trafficDelayDurationInSeconds || 0, largo: s.lengthInMeters} : null;
  } catch (e) { return null; }
}

// Mapbox: devuelve la ruta en el mismo formato que OSRM (con pasos y tiempo con tráfico), o null
export async function rutaMapbox(pts, modo) {
  if (prov !== 'mapbox') return null;
  try {
    const c = pts.map(p => p[0].toFixed(6) + ',' + p[1].toFixed(6)).join(';');
    const r = await fetch(intermediario() + '/mapbox/ruta?c=' + c + '&modo=' + ({car: 'auto', bike: 'bici', foot: 'pie'}[modo] || 'auto'), {signal: AbortSignal.timeout(15000)});
    if (r.status === 429) { toast('Se llegó al tope diario de tráfico. Uso rutas sin tráfico hasta mañana.', 4200); return null; }
    if (!r.ok) return null;
    const j = await r.json();
    return j && j.code === 'Ok' && j.routes && j.routes.length ? j.routes[0] : null;
  } catch (e) { return null; }
}

/* ---------- Panel "Tráfico" ---------- */
function abrirPanel() {
  const on = activo();
  openSheet(`<h2>Tráfico</h2>
    ${hayClave() ? `<p class="lead">Tráfico en vivo de TomTom. Las rutas en auto esquivan los atascos y la hora de llegada los tiene en cuenta.</p>
    <div class="seg" id="tf-on"><button type="button" data-v="1" class="${on ? 'on' : ''}">Mostrar tráfico</button><button type="button" data-v="0" class="${on ? '' : 'on'}">Ocultar</button></div>
    <div class="tf-ley"><span><i style="background:${C.libre}"></i>Libre</span><span><i style="background:${C.normal}"></i>Más lento</span><span><i style="background:${C.lento}"></i>Lento</span><span><i style="background:${C.parado}"></i>Parado o cerrado</span></div>
    ${prov === 'tomtom' ? '<p class="muted">TomTom todavía no tiene datos de tráfico en vivo de Paraguay. Si los suma, aparecen acá solos.</p>' : ''}`
    : intermediario() ? '<p class="lead">El tráfico en vivo no está disponible ahora: no pude conectar con tu intermediario de Cloudflare. Probá de nuevo en un rato.</p>'
      : '<p class="lead">Para ver el tráfico, pegá la dirección de tu intermediario de Cloudflare en Radio → Todas → Nombre de la canción.</p>'}`, 'traffic');
  const seg = $('#tf-on'); if (seg) seg.onclick = e => {
    const b = e.target.closest('button'); if (!b) return;
    store.set(CLAVE_ON, b.dataset.v === '1'); aplicar(); if (sheetKind() === 'traffic') abrirPanel();
  };
}

export function iniciarTrafico() {
  try { localStorage.removeItem('cpy.tomtom'); } catch (e) {}   // clave vieja pegada en el celular: ya no se usa
  // Si al abrir el panel todavía no hay servicio, probar de nuevo (por ejemplo, si el intermediario recién se publicó)
  $('#b-traf').onclick = async () => {
    if (!prov && intermediario()) { await revisarIntermediario(); aplicar(); }
    abrirPanel();
  };
  // Primero ver si el intermediario tiene la clave; después poner la capa
  const listo = revisarIntermediario();
  app.map.on('load', async () => { await listo; aplicar(true); });
  document.addEventListener('intermediario:cambio', async () => { await revisarIntermediario(); aplicar(); });
  // Si TomTom rechaza la clave en los mosaicos, avisar una vez
  let avisado = false;
  app.map.on('error', e => {
    const st = e && e.error && e.error.status;
    if (!avisado && e.sourceId === 'trafico' && (st === 401 || st === 403)) { avisado = true; toast('El servicio de tráfico rechazó la clave guardada en Cloudflare.', 4200); }
  });
}
