/* Ambiente: la hora del día y el clima cambian los colores y efectos del mapa.
   Incluye el reloj de arriba, el clima real, la lluvia/relámpagos y el panel "Ambiente". */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, store, hhmm, nowMin, reduce } from './util.js';
import { paletteAt, phaseAt, weatherize } from './paletas.js';
import { PINTURA } from './estilo.js';
import { openSheet, sheetKind } from './hoja.js';

/* ---------- Estado: modo elegido y clima real ---------- */
const mode = Object.assign({t:'auto', w:'auto', m:780}, store.get('cpy.mode', {}));   // t hora, w clima, m minuto manual
let WX = {};                                                                           // clima real de Open-Meteo
const saveMode = () => store.set('cpy.mode', mode);

// Salida y puesta del sol en minutos (del clima real, o una aproximación para Asunción)
export function sunTimes() {
  if (WX.sr) return [WX.sr, WX.ss];
  const now = new Date(), d = Math.floor((now - new Date(now.getFullYear(), 0, 0)) / 864e5);
  const c = Math.cos(2*Math.PI*(d-172)/365);
  return [(6.1 + 0.88*c)*60, (18.55 - 1.0*c)*60];
}
const PRESET = {amanecer: () => sunTimes()[0] + 10, dia: () => 780, atardecer: () => sunTimes()[1] - 15, noche: () => 1380};
const targetMin = () => mode.t === 'auto' ? nowMin() : mode.t === 'custom' ? mode.m : PRESET[mode.t]();

// Código de clima de Open-Meteo → estado del mapa
function wxState(code) {
  if (code == null || code <= 2) return 'clear';
  if (code === 3) return 'cloudy';
  if (code === 45 || code === 48) return 'fog';
  if (code >= 95) return 'storm';
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return 'rain';
  return 'cloudy';
}
const targetWx = () => mode.w === 'auto' ? wxState(WX.code) : mode.w;
const WXN = {clear:'Despejado', cloudy:'Nublado', rain:'Lluvia', storm:'Tormenta', fog:'Niebla'};

export function currentLook() {
  const m = targetMin(), w = targetWx(), sun = sunTimes();
  return {p:weatherize(paletteAt(m, sun), w), w, ph:phaseAt(m, sun)};
}

/* ---------- Reloj y clima de arriba ---------- */
const SVG = {
  sun: c => `<svg viewBox="0 0 24 24" fill="none" stroke="${c}" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4.6" fill="${c}"/><path d="M12 2v2.6M12 19.4V22M2 12h2.6M19.4 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8"/></svg>`,
  moon: '<svg viewBox="0 0 24 24"><path d="M20 14.6A8.2 8.2 0 1 1 9.4 4a6.6 6.6 0 0 0 10.6 10.6z" fill="#d6dcff"/></svg>',
  cloudy: '<svg viewBox="0 0 24 24"><path d="M7 18.5h10.2a4 4 0 0 0 .5-8A6 6 0 0 0 6.3 9.4 4.6 4.6 0 0 0 7 18.5z" fill="#dfe6f2"/></svg>',
  rain: '<svg viewBox="0 0 24 24" stroke="#7cc8ff" stroke-width="2" stroke-linecap="round"><path d="M7 15h10.2a4 4 0 0 0 .5-8A6 6 0 0 0 6.3 5.9 4.6 4.6 0 0 0 7 15z" fill="#c7d0de" stroke="none"/><path d="M8 18l-1 3M12.5 18l-1 3M17 18l-1 3"/></svg>',
  storm: '<svg viewBox="0 0 24 24"><path d="M7 14h10.2a4 4 0 0 0 .5-8A6 6 0 0 0 6.3 4.9 4.6 4.6 0 0 0 7 14z" fill="#8f98ab"/><path d="M13 12l-4 6h3l-1.5 5 5-7h-3l1.5-4z" fill="#ffd36b"/></svg>',
  fog: '<svg viewBox="0 0 24 24" stroke="#e6e9ee" stroke-width="2.2" stroke-linecap="round"><path d="M3 8h18M5 12h14M3 16h18M7 20h10"/></svg>'
};
function updateHud(ph, w) {
  $('#hud-t').textContent = hhmm(targetMin());
  $('#hud-ic').innerHTML = w === 'clear' ? (ph === 'night' ? SVG.moon : SVG.sun(ph === 'day' ? '#ffd36b' : '#ff9a5c')) : SVG[w];
  const manual = mode.t !== 'auto' || mode.w !== 'auto';
  $('#hud-w').textContent = (WX.ok && !manual ? Math.round(WX.temp) + '° · ' : manual ? 'Manual · ' : '') + WXN[w];
}

/* ---------- Lluvia y relámpagos ---------- */
const cv = $('#fx'), cx = cv.getContext('2d'), flash = $('#flash');
let drops = [], raf = 0, fxw = 'clear', boltT = 0;
const lluvia = () => fxw === 'rain' || fxw === 'storm';
function sizeFx() { const d = Math.min(devicePixelRatio || 1, 1.5); cv.width = innerWidth*d; cv.height = innerHeight*d; cx.setTransform(d, 0, 0, d, 0, 0); }
function seed(n) { drops = Array.from({length:n}, () => ({x:Math.random()*(innerWidth+80), y:Math.random()*innerHeight, l:9 + Math.random()*15, v:10 + Math.random()*9})); }
function frame() {
  cx.clearRect(0, 0, innerWidth, innerHeight);
  cx.strokeStyle = fxw === 'storm' ? 'rgba(190,205,255,.45)' : 'rgba(205,225,255,.36)';
  cx.lineWidth = 1.1; cx.beginPath();
  for (const d of drops) {
    cx.moveTo(d.x, d.y); cx.lineTo(d.x - d.l*.28, d.y + d.l);
    if (!reduce) { d.y += d.v; d.x -= d.v*.28; if (d.y > innerHeight) { d.y = -20; d.x = Math.random()*(innerWidth+80); } }
  }
  cx.stroke();
  if (!reduce && !document.hidden) raf = requestAnimationFrame(frame);
}
function bolt() {
  boltT = setTimeout(() => {
    flash.style.opacity = .7; setTimeout(() => flash.style.opacity = 0, 110);
    setTimeout(() => { flash.style.opacity = .45; setTimeout(() => flash.style.opacity = 0, 90); }, 260);
    bolt();
  }, 5000 + Math.random()*9000);
}
function setFx(w) {
  if (w === fxw) return;
  fxw = w; cancelAnimationFrame(raf); clearTimeout(boltT); cx.clearRect(0, 0, cv.width, cv.height);
  if (lluvia()) { sizeFx(); seed(w === 'storm' ? 380 : 200); frame(); }
  if (w === 'storm' && !reduce) bolt();
}
document.addEventListener('visibilitychange', () => { if (!document.hidden && lluvia() && !reduce) { cancelAnimationFrame(raf); raf = requestAnimationFrame(frame); } });
addEventListener('resize', () => { if (lluvia()) sizeFx(); });

/* ---------- Aplicar el ambiente al mapa ---------- */
export function applyLook() {
  const L = currentLook(), map = app.map;
  document.body.dataset.ph = L.ph; document.body.dataset.wx = L.w;
  setFx(L.w); updateHud(L.ph, L.w);
  if (!app.ready) return;
  PINTURA.forEach(([id, prop, key]) => { try { map.setPaintProperty(id, prop, L.p[key]); } catch (e) {} });
  try { map.setSky({'sky-color':L.p.sky, 'horizon-color':L.p.horizon, 'fog-color':L.p.fog, 'sky-horizon-blend':.6, 'horizon-fog-blend':.7, 'fog-ground-blend':L.w === 'fog' ? .2 : .55}); } catch (e) {}
  const meta = document.querySelector('meta[name=theme-color]');
  if (meta) meta.content = L.ph === 'night' ? '#140b2e' : L.p.sky;
}

/* ---------- Clima real (Open-Meteo) ---------- */
async function loadWx() {
  const c = CONFIG.clima;
  try {
    const u = `${CONFIG.servicios.clima}?latitude=${c.lat}&longitude=${c.lon}&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m&daily=sunrise,sunset&timezone=${encodeURIComponent(CONFIG.zonaHoraria)}&forecast_days=1`;
    const r = await fetch(u);
    if (!r.ok) throw new Error(r.status);
    const j = await r.json(), cur = j.current;
    WX = {ok:true, temp:cur.temperature_2m, feels:cur.apparent_temperature, code:cur.weather_code, wind:cur.wind_speed_10m, hum:cur.relative_humidity_2m};
    const sr = j.daily && j.daily.sunrise && j.daily.sunrise[0], ss = j.daily && j.daily.sunset && j.daily.sunset[0];
    const hm = s => { const [h, m] = s.slice(11, 16).split(':').map(Number); return h*60 + m; };
    if (sr && ss) { WX.sr = hm(sr); WX.ss = hm(ss); }
  } catch (e) { WX = Object.assign({}, WX, {ok:false}); }
  applyLook();
  if (sheetKind() === 'amb') openAmb();
}

/* ---------- Panel "Ambiente" ---------- */
const TOPTS = [['auto', 'Hora real'], ['amanecer', 'Amanecer'], ['dia', 'Día'], ['atardecer', 'Atardecer'], ['noche', 'Noche']];
const WOPTS = [['auto', 'Clima real'], ['clear', 'Despejado'], ['cloudy', 'Nublado'], ['rain', 'Lluvia'], ['storm', 'Tormenta'], ['fog', 'Niebla']];
export function openAmb() {
  const [sr, ss] = sunTimes();
  const real = WX.ok ? `Asunción ahora: ${Math.round(WX.temp)}° (sensación ${Math.round(WX.feels)}°) · ${WXN[wxState(WX.code)]} · humedad ${WX.hum}% · viento ${Math.round(WX.wind)} km/h` : 'No pude leer el clima real ahora; se usa despejado.';
  openSheet(`<h2>Ambiente</h2><p class="lead">${esc(real)}</p><p class="muted">Sale el sol ${hhmm(sr)} · se pone ${hhmm(ss)}</p>
    <h3>Hora del día</h3><div class="seg" id="seg-t">${TOPTS.map(([v, l]) => `<button type="button" data-v="${v}" class="${mode.t === v ? 'on' : ''}">${l}</button>`).join('')}</div>
    <div class="clock"><label for="tm" class="muted">Mover el reloj</label><b id="tml">${hhmm(targetMin())}</b></div>
    <input id="tm" type="range" min="0" max="1435" step="5" value="${Math.round(targetMin()/5)*5}" aria-label="Hora del día">
    <h3>Clima</h3><div class="seg" id="seg-w">${WOPTS.map(([v, l]) => `<button type="button" data-v="${v}" class="${mode.w === v ? 'on' : ''}">${l}</button>`).join('')}</div>
    <p class="muted" style="margin-top:18px">En automático el mapa sigue la hora de Paraguay y el clima real de Asunción (Open-Meteo), y se actualiza solo.</p>`, 'amb');
  const segT = $('#seg-t'), segW = $('#seg-w'), tm = $('#tm'), tml = $('#tml');
  const mark = () => {
    segT.querySelectorAll('button').forEach(b => b.classList.toggle('on', b.dataset.v === mode.t));
    segW.querySelectorAll('button').forEach(b => b.classList.toggle('on', b.dataset.v === mode.w));
  };
  segT.onclick = e => { const b = e.target.closest('button'); if (!b) return; mode.t = b.dataset.v; saveMode(); mark(); tm.value = Math.round(targetMin()/5)*5; tml.textContent = hhmm(targetMin()); applyLook(); };
  segW.onclick = e => { const b = e.target.closest('button'); if (!b) return; mode.w = b.dataset.v; saveMode(); mark(); applyLook(); };
  let th = 0;
  tm.oninput = () => { mode.t = 'custom'; mode.m = +tm.value; tml.textContent = hhmm(mode.m); mark(); clearTimeout(th); th = setTimeout(() => { saveMode(); applyLook(); }, 90); };
}

export function iniciarAmbiente() {
  $('#hud').onclick = openAmb;
  applyLook();
  loadWx();
  setInterval(loadWx, CONFIG.clima.cadaMinutos*60*1000);
  setInterval(() => { if (mode.t === 'auto' || mode.w === 'auto') applyLook(); else updateHud(document.body.dataset.ph, targetWx()); }, 30000);
}
