/* Ruta GPS: calcula el camino (OSRM, datos de OpenStreetMap), lo dibuja,
   muestra indicaciones en español y guía mientras te movés.
   También: mantener apretado el mapa marca un punto (como el waypoint del juego). */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, store, toast, fly, PT, EMPTY, vec, enArea, fmtD, fmtDur, hhmm, nowMin, reduce } from './util.js';
import { openSheet, closeSheet } from './hoja.js';
import { openPlace } from './lugares.js';

const RT = {mode:store.get('cpy.rmode', 'car'), dest:null, from:null, fromMe:false, coords:null, cum:null, total:0, dist:0, dur:0, steps:[], stepAt:[], follow:false, paused:false, watch:null, lastRe:0, off:0, wake:null, last:null};
const MODOS = [['car', 'Auto'], ['bike', 'Bici'], ['foot', 'A pie']];

/* ---------- Indicaciones en español ---------- */
const GIROS = {left:'a la izquierda', right:'a la derecha', 'slight left':'levemente a la izquierda', 'slight right':'levemente a la derecha', 'sharp left':'bien cerrado a la izquierda', 'sharp right':'bien cerrado a la derecha', straight:'derecho', uturn:'en U'};
function stepText(st) {
  const m = st.maneuver || {}, mod = m.modifier || '', on = st.name ? ' por ' + st.name : '';
  switch (m.type) {
    case 'depart': return 'Salí' + (on || ' hacia tu destino');
    case 'arrive': return 'Llegaste a tu destino';
    case 'roundabout': case 'rotary': return `En la rotonda, tomá la ${m.exit || 1}ª salida${on}`;
    case 'exit roundabout': case 'exit rotary': return 'Salí de la rotonda' + on;
    case 'fork': return `En la bifurcación, mantenete ${/left/.test(mod) ? 'a la izquierda' : 'a la derecha'}${on}`;
    case 'merge': return 'Incorporate' + on;
    case 'on ramp': return 'Tomá la rampa' + on;
    case 'off ramp': return 'Tomá la salida' + on;
    case 'end of road': return `Al final de la calle, doblá ${GIROS[mod] || ''}${on}`;
    case 'continue': case 'new name': return (!mod || mod === 'straight' ? 'Seguí derecho' : 'Seguí ' + GIROS[mod]) + on;
    default:
      if (mod === 'uturn') return 'Hacé un giro en U' + on;
      if (!mod || mod === 'straight') return 'Seguí derecho' + on;
      return `Doblá ${GIROS[mod]}${on}`;
  }
}
const ANG = {straight:0, 'slight right':40, right:90, 'sharp right':135, uturn:180, 'sharp left':-135, left:-90, 'slight left':-40};
function arrowSVG(st, c) {
  const m = (st && st.maneuver) || {}; c = c || '#ff8fca';
  if (m.type === 'arrive') return `<svg viewBox="0 0 24 24"><path d="M6 21V3" stroke="${c}" stroke-width="2.4" stroke-linecap="round"/><path d="M6.5 4H19l-3 4 3 4H6.5z" fill="${c}"/></svg>`;
  if (m.type === 'roundabout' || m.type === 'rotary') return `<svg viewBox="0 0 24 24" fill="none" stroke="${c}" stroke-width="2.4" stroke-linecap="round"><circle cx="12" cy="10" r="5"/><path d="M12 15v7M16 5.5l3-3M19 2.5h-3.5M19 2.5V6"/></svg>`;
  return `<svg viewBox="0 0 24 24" style="transform:rotate(${ANG[m.modifier] || 0}deg)"><path d="M12 2.5l7.5 8.5H15v10.5H9V11H4.5z" fill="${c}"/></svg>`;
}

/* ---------- Calcular la ruta ---------- */
function getPos(ms) {
  return new Promise((res, rj) => {
    if (!navigator.geolocation) return rj(new Error('sin GPS'));
    navigator.geolocation.getCurrentPosition(res, rj, {enableHighAccuracy:true, timeout:ms || 10000, maximumAge:15000});
  });
}
export async function startRoute(pl) {
  const map = app.map;
  RT.dest = {name:pl.name, lat:pl.lat, lon:pl.lon};
  map.getSource('dest').setData(PT([pl.lon, pl.lat]));
  map.getSource('sel').setData(EMPTY);
  openSheet(`<h2>${esc(pl.name)}</h2><p class="lead">Buscando tu ubicación y calculando la ruta…</p>`, 'route');
  let from = null, me = false;
  try { const p = await getPos(9000); const c = [p.coords.longitude, p.coords.latitude]; map.getSource('me').setData(PT(c)); if (enArea(c)) { from = c; me = true; } } catch (e) {}
  if (!from) { const c = map.getCenter(); from = [c.lng, c.lat]; }
  RT.from = from; RT.fromMe = me;
  await calcRoute();
}
async function getRoute(a, b) {
  const q = `${a[0].toFixed(6)},${a[1].toFixed(6)};${b[0].toFixed(6)},${b[1].toFixed(6)}?overview=full&geometries=geojson&steps=true`;
  for (const base of CONFIG.servicios.rutas[RT.mode] || []) {
    try {
      const ctl = new AbortController(), t = setTimeout(() => ctl.abort(), 15000);
      const r = await fetch(base + q, {signal:ctl.signal}); clearTimeout(t);
      const j = await r.json();
      if (j && j.code === 'Ok' && j.routes && j.routes.length) return j.routes[0];
    } catch (e) {}
  }
  return null;
}
async function calcRoute() {
  const map = app.map;
  const rt = await getRoute(RT.from, [RT.dest.lon, RT.dest.lat]);
  if (!RT.dest) return;
  if (!rt) {
    if (RT.follow) { $('#nv-t').textContent = 'No pude recalcular la ruta. Sigo intentando…'; return; }
    openSheet(`<h2>${esc(RT.dest.name)}</h2><p class="lead">No pude calcular la ruta ahora. El servicio gratuito de rutas puede estar ocupado.</p><div class="acts"><button class="btn pri" type="button" id="rre">Reintentar</button><button class="btn" type="button" id="rclr">Quitar destino</button></div>`, 'route');
    $('#rre').onclick = () => { openSheet(`<h2>${esc(RT.dest.name)}</h2><p class="lead">Calculando la ruta…</p>`, 'route'); calcRoute(); };
    $('#rclr').onclick = clearRoute;
    return;
  }
  const cs = rt.geometry.coordinates, cum = [0];
  for (let i = 1; i < cs.length; i++) { const d = vec(cs[i], cs[i-1]); cum.push(cum[i-1] + Math.hypot(d[0], d[1])); }
  Object.assign(RT, {coords:cs, cum, total:cum[cum.length-1] || 1, dist:rt.distance, dur:rt.duration, steps:rt.legs.flatMap(l => l.steps)});
  const sum = RT.steps.reduce((x, st) => x + st.distance, 0) || 1, k = RT.total / sum; let acc = 0;
  RT.stepAt = RT.steps.map(st => { const v = acc*k; acc += st.distance; return v; });
  map.getSource('route').setData({type:'Feature', properties:{}, geometry:rt.geometry});
  if (RT.follow) return;
  const b = cs.reduce((bb, c) => bb.extend(c), new maplibregl.LngLatBounds(cs[0], cs[0]));
  map.fitBounds(b, {padding:{top:110, bottom:Math.round(innerHeight*.48), left:40, right:40}, maxZoom:16.5, duration:reduce ? 0 : 900});
  renderRouteSheet();
}

/* ---------- Panel de la ruta ---------- */
export function renderRouteSheet() {
  if (!RT.coords || !RT.dest) return;
  const g = `https://www.google.com/maps/dir/?api=1&destination=${RT.dest.lat.toFixed(6)},${RT.dest.lon.toFixed(6)}&travelmode=${RT.mode === 'car' ? 'driving' : RT.mode === 'bike' ? 'bicycling' : 'walking'}`;
  openSheet(`<h2>${esc(RT.dest.name)}</h2>
    <div class="seg" id="seg-m">${MODOS.map(([v, l]) => `<button type="button" data-v="${v}" class="${RT.mode === v ? 'on' : ''}">${l}</button>`).join('')}</div>
    <div class="sum"><b>${fmtDur(RT.dur)}</b><span>${fmtD(RT.dist/1000)} · llegás ${hhmm(nowMin() + RT.dur/60)}</span></div>
    <p class="muted">${RT.fromMe ? 'Desde tu ubicación' : 'Desde el centro del mapa, porque no pude leer tu ubicación'}</p>
    <div class="acts"><button class="btn pri" type="button" id="go">${RT.follow ? 'Volver a la navegación' : 'Iniciar navegación'}</button><button class="btn" type="button" id="rclr">Quitar ruta</button><a class="btn" href="${g}" target="_blank" rel="noopener">Google Maps</a><a class="btn" href="https://waze.com/ul?ll=${RT.dest.lat.toFixed(6)},${RT.dest.lon.toFixed(6)}&navigate=yes" target="_blank" rel="noopener">Ir con Waze</a></div>
    <h3>Indicaciones</h3>
    <div id="stps">${RT.steps.map((st, i) => `<button class="row stp" type="button" data-i="${i}">${arrowSVG(st)}<span><b>${esc(stepText(st))}</b>${st.distance > 0 ? `<small>${fmtD(st.distance/1000)}</small>` : ''}</span></button>`).join('')}</div>`, 'route');
  $('#seg-m').onclick = e => {
    const b = e.target.closest('button'); if (!b || b.dataset.v === RT.mode) return;
    RT.mode = b.dataset.v; store.set('cpy.rmode', RT.mode);
    $('#seg-m').querySelectorAll('button').forEach(x => x.classList.toggle('on', x === b));
    $('.sum').innerHTML = '<span>Calculando…</span>';
    calcRoute();
  };
  $('#go').onclick = () => { if (RT.follow) { RT.paused = false; $('#nv-c').hidden = true; closeSheet(); } else startNav(); };
  $('#rclr').onclick = clearRoute;
  $('#stps').onclick = e => {
    const r = e.target.closest('.row'); if (!r) return;
    if (RT.follow) { RT.paused = true; $('#nv-c').hidden = false; }
    fly(RT.steps[+r.dataset.i].maneuver.location, 17);
  };
}
function clearRoute() {
  const map = app.map;
  stopNav(true);
  Object.assign(RT, {dest:null, coords:null, steps:[], stepAt:[]});
  map.getSource('route').setData(EMPTY); map.getSource('dest').setData(EMPTY);
  closeSheet(); toast('Ruta quitada', 1600);
}

/* ---------- Navegación (seguir la ruta) ---------- */
async function startNav() {
  if (!navigator.geolocation) { toast('Este navegador no permite leer tu ubicación.'); return; }
  RT.follow = true; RT.paused = false; RT.off = 0; RT.last = null;
  document.body.classList.add('nav'); $('#nv-c').hidden = true; closeSheet();
  $('#nv-a').innerHTML = arrowSVG(RT.steps[0]); $('#nv-d').textContent = '';
  $('#nv-t').textContent = 'Buscando tu ubicación…'; $('#nv-r').textContent = '';
  try { RT.wake = await navigator.wakeLock.request('screen'); } catch (e) {}   // pantalla siempre encendida
  RT.watch = navigator.geolocation.watchPosition(onFix, err => {
    if (err && err.code === 1) { toast('Chrome no tiene permiso de ubicación. Activalo para navegar.', 4500); stopNav(); renderRouteSheet(); }
  }, {enableHighAccuracy:true, maximumAge:2000});
}
function stopNav(quiet) {
  if (!RT.follow) return;
  RT.follow = false;
  if (RT.watch != null) navigator.geolocation.clearWatch(RT.watch);
  RT.watch = null;
  try { if (RT.wake) RT.wake.release(); } catch (e) {}
  RT.wake = null;
  document.body.classList.remove('nav');
  if (!quiet) app.map.easeTo({pitch:52, zoom:Math.min(app.map.getZoom(), 15.5), duration:reduce ? 0 : 700});
}
// Punto de la ruta más cercano a tu posición: cuánto avanzaste y cuánto te desviaste (metros)
function snap(p) {
  let best = {off:1e9, along:0};
  const cs = RT.coords, cum = RT.cum;
  for (let i = 1; i < cs.length; i++) {
    const ab = vec(cs[i], cs[i-1]), ap = vec(p, cs[i-1]), L2 = ab[0]*ab[0] + ab[1]*ab[1];
    const t = L2 ? Math.max(0, Math.min(1, (ap[0]*ab[0] + ap[1]*ab[1]) / L2)) : 0;
    const off = Math.hypot(ap[0] - t*ab[0], ap[1] - t*ab[1]);
    if (off < best.off) best = {off, along:cum[i-1] + t*(cum[i] - cum[i-1])};
  }
  return best;
}
function onFix(pos) {
  if (!RT.follow || !RT.coords) return;
  const map = app.map, cfg = CONFIG.ruta;
  const c = [pos.coords.longitude, pos.coords.latitude];
  map.getSource('me').setData(PT(c));
  let brg = pos.coords.heading;
  if (brg == null || isNaN(brg)) {
    brg = null;
    if (RT.last) { const d = vec(c, RT.last); if (Math.hypot(d[0], d[1]) > 6) brg = (Math.atan2(d[0], d[1]) * 180 / Math.PI + 360) % 360; }
  }
  if (!RT.last || brg != null) RT.last = c;
  const dd = vec(c, [RT.dest.lon, RT.dest.lat]);
  if (Math.hypot(dd[0], dd[1]) < cfg.llegadaMetros) { toast('¡Llegaste a ' + RT.dest.name + '!', 4500); stopNav(); return; }
  const s = snap(c);
  if (s.off > (cfg.desvio[RT.mode] || 40)) {
    RT.off++;
    if (RT.off >= 2 && Date.now() - RT.lastRe > cfg.esperaRecalculoSeg*1000) { RT.lastRe = Date.now(); RT.from = c; RT.fromMe = true; RT.off = 0; $('#nv-t').textContent = 'Recalculando la ruta…'; calcRoute(); }
  } else RT.off = 0;
  let i = 0;
  while (i + 1 < RT.stepAt.length && RT.stepAt[i+1] <= s.along + 8) i++;
  const nx = RT.steps[i+1] || RT.steps[i];
  const dNext = Math.max(0, (RT.stepAt[i+1] != null ? RT.stepAt[i+1] : RT.total) - s.along);
  const remain = Math.max(0, RT.total - s.along), remT = RT.dur * remain / RT.total;
  $('#nv-a').innerHTML = arrowSVG(nx);
  $('#nv-d').textContent = fmtD(dNext/1000);
  $('#nv-t').textContent = stepText(nx);
  $('#nv-r').textContent = `Quedan ${fmtDur(remT)} · ${fmtD(remain/1000)} · llegás ${hhmm(nowMin() + remT/60)}`;
  if (!RT.paused) map.easeTo({center:c, bearing:brg != null ? brg : map.getBearing(), pitch:60, zoom:17, offset:[0, Math.round(innerHeight*.18)], duration:reduce ? 0 : 900});
}

/* ---------- Usado por lugares.js al tocar el mapa ---------- */
export const tocoRuta = box => !!RT.coords && app.map.queryRenderedFeatures(box, {layers:['dest', 'route-line']}).length > 0;

/* ---------- Mantener apretado: marcar un punto ---------- */
let lpT = 0, lpP = null, lpAt = 0;
export const toqueLargoReciente = () => Date.now() - lpAt < 900;
function setPin(ll) {
  if (toqueLargoReciente()) return;
  lpAt = Date.now();
  try { navigator.vibrate && navigator.vibrate(25); } catch (e) {}
  openPlace({name:'Punto marcado', group:'dest', sub:'pin', cls:'', lat:ll.lat, lon:ll.lng, pin:true});
}

export function iniciarRutas() {
  const map = app.map;
  $('#nv-x').onclick = () => { stopNav(); renderRouteSheet(); };
  $('#nv-c').onclick = () => { RT.paused = false; $('#nv-c').hidden = true; if (RT.last) map.easeTo({center:RT.last, pitch:60, zoom:17, offset:[0, Math.round(innerHeight*.18)]}); };
  $('#nv-tx').onclick = renderRouteSheet; $('#nv-a').onclick = renderRouteSheet;
  map.on('dragstart', e => { if (RT.follow && e.originalEvent) { RT.paused = true; $('#nv-c').hidden = false; } });
  document.addEventListener('visibilitychange', async () => {
    if (!document.hidden && RT.follow && !RT.wake) { try { RT.wake = await navigator.wakeLock.request('screen'); } catch (e) {} }
    else if (document.hidden) RT.wake = null;
  });
  map.on('touchstart', e => {
    clearTimeout(lpT);
    if (!e.originalEvent || e.originalEvent.touches.length !== 1) return;
    lpP = e.point; const ll = e.lngLat;
    lpT = setTimeout(() => setPin(ll), 650);
  });
  map.on('touchmove', e => { if (lpP && (Math.abs(e.point.x - lpP.x) > 10 || Math.abs(e.point.y - lpP.y) > 10)) clearTimeout(lpT); });
  map.on('touchend', () => clearTimeout(lpT));
  map.on('touchcancel', () => clearTimeout(lpT));
  map.on('contextmenu', e => setPin(e.lngLat));
}
