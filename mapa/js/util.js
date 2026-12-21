/* Herramientas chicas que usan todas las partes del mapa */
import { CONFIG } from './config.js';
import { app } from './estado.js';

export const $ = s => document.querySelector(s);
export const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;

// Texto seguro para meter dentro de HTML
export const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;', '<':'&lt;', '>':'&gt;', '"':'&quot;', "'":'&#39;'}[c]));
// Texto sin tildes y en minúsculas, para comparar búsquedas
export const norm = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

// Guardado en el celular (las claves "cpy.*" no se cambian para no perder lo guardado)
export const store = {
  get(k, d) { try { const v = localStorage.getItem(k); return v ? JSON.parse(v) : d; } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }
};

// Dirección del intermediario de Cloudflare: la pegada en este celular o la de config.js
export const intermediario = () => (store.get('cpy.radio.info', '') || CONFIG.intermediario || '').replace(/\/+$/, '');

// Geometrías
export const EMPTY = {type:'FeatureCollection', features:[]};
export const PT = c => ({type:'Feature', properties:{}, geometry:{type:'Point', coordinates:c}});
export const km = (lo1, la1, lo2, la2) => { const x = (lo2-lo1) * Math.cos((la1+la2)/2 * Math.PI/180) * 111.32, y = (la2-la1) * 110.57; return Math.sqrt(x*x + y*y); };
export const vec = (a, b) => [(a[0]-b[0]) * 111320 * Math.cos(b[1]*Math.PI/180), (a[1]-b[1]) * 110574];   // diferencia en metros
export const enArea = c => { const [[o, s], [e, n]] = CONFIG.limites; return c[0] > o && c[0] < e && c[1] > s && c[1] < n; };

// Formatos
export const fmtD = d => d < 1 ? Math.round(d*1000/10)*10 + ' m' : d.toFixed(1).replace('.', ',') + ' km';
export const fmtDur = s => { const m = Math.max(1, Math.round(s/60)); return m < 60 ? m + ' min' : Math.floor(m/60) + ' h ' + (m % 60) + ' min'; };
export const fmtB = b => b < 1048576 ? Math.round(b/1024) + ' KB' : (b/1048576).toFixed(1).replace('.', ',') + ' MB';
export const hhmm = m => { m = ((Math.round(m) % 1440) + 1440) % 1440; return String(Math.floor(m/60)).padStart(2, '0') + ':' + String(m % 60).padStart(2, '0'); };
export const pname = p => p['name:es'] || p.name;

// Minutos desde la medianoche en la hora oficial configurada
export function nowMin() {
  const s = new Intl.DateTimeFormat('en-GB', {timeZone:CONFIG.zonaHoraria, hour:'2-digit', minute:'2-digit', hourCycle:'h23'}).format(new Date());
  const [h, mm] = s.split(':').map(Number);
  return (h % 24)*60 + mm;
}

// Aviso corto arriba de la pantalla
let toastT = 0;
export function toast(m, ms) {
  const t = $('#toast');
  t.textContent = m; t.classList.add('show');
  clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove('show'), ms || 3200);
}

// Mover la cámara a un punto (deja lugar para la hoja inferior si está abierta)
export function fly(c, z) {
  const map = app.map;
  const o = {center:c, zoom:Math.max(map.getZoom(), z || 16)};
  if ($('#sheet').classList.contains('open')) o.offset = [0, -Math.round(innerHeight*.2)];
  reduce ? map.jumpTo(o) : map.flyTo(Object.assign(o, {speed:1.5, essential:true}));
}
