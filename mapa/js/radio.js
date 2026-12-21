/* Radio por internet estilo juego: emisoras de Paraguay desde Radio Browser
   (directorio abierto y gratuito), favoritas, estática al cambiar de emisora,
   barra mínima con controles y controles en la pantalla de bloqueo del celular. */
import { CONFIG } from './config.js';
import { $, esc, norm, store, toast } from './util.js';
import { openSheet, sheetOpen, sheetKind } from './hoja.js';

const R = CONFIG.radio;
const CLAVE_FAVS = 'cpy.radio.favs', CLAVE_ULTIMA = 'cpy.radio.last', CLAVE_CACHE = 'cpy.radio.cache';
const CACHE_HORAS = 12, CLAVE_INFO = 'cpy.radio.info';

/* ---------- Frecuencia (AM/FM): se adivina por el nombre o se toma de config.js ---------- */
export function frecuencia(nombre, extra) {
  if (R.frecuencias[nombre]) return R.frecuencias[nombre];
  const t = (nombre + ' ' + (extra || '')).replace(/,/g, '.');
  let m = t.match(/\b(AM|FM)\s*(\d{2,4}(?:\.\d)?)\b/i) || t.match(/\b(\d{2,4}(?:\.\d)?)\s*(AM|FM)\b/i);
  if (m) {
    const [n, b] = /\d/.test(m[1]) ? [m[1], m[2]] : [m[2], m[1]], v = parseFloat(n), B = b.toUpperCase();
    if ((B === 'FM' && v >= 87.5 && v <= 108) || (B === 'AM' && v >= 530 && v <= 1710)) return n + ' ' + B;
  }
  m = t.match(/\b(\d{2,4}(?:\.\d)?)\b/g) || [];
  for (const x of m) {
    const v = parseFloat(x);
    if (v >= 87.5 && v <= 108) return x + ' FM';
    if (v >= 530 && v <= 1710 && !x.includes('.')) return x + ' AM';
  }
  return '';
}

export const st = {
  lista: [],                          // emisoras que se pueden escuchar
  cargando: null,                     // pedido en curso
  favs: store.get(CLAVE_FAVS, []),    // ids de las favoritas, en orden
  actual: store.get(CLAVE_ULTIMA, null),   // última emisora elegida (objeto chico)
  estado: 'stop',                     // stop | cargando | sonando
  pestana: 'todas',
  filtro: '',
  caidas: new Set(),                  // emisoras que fallaron en esta visita
  cancion: ''                         // lo que está sonando, si la radio lo informa
};
const audio = new Audio();
audio.preload = 'none';
audio.volume = R.volumen;

/* ---------- Pedir las emisoras a Radio Browser ---------- */
function limpiar(e) {
  return {
    id: e.stationuuid, nombre: (e.name || '').trim(), url: e.url_resolved || e.url,
    logo: /^https:/.test(e.favicon || '') ? e.favicon : '',
    info: [e.state, (e.tags || '').split(',').slice(0, 2).join(', ')].filter(Boolean).join(' · '),
    frec: frecuencia((e.name || '').trim(), e.tags),
    kbps: e.bitrate || 0
  };
}
async function pedir(ruta) {
  let ultimoError;
  for (const s of R.servidores) {
    try {
      const r = await fetch(s + ruta, {signal: AbortSignal.timeout(9000)});
      if (r.ok) return { datos: await r.json(), servidor: s };
      ultimoError = new Error('HTTP ' + r.status);
    } catch (e) { ultimoError = e; }
  }
  throw ultimoError;
}
export async function cargarLista() {
  const c = store.get(CLAVE_CACHE, null);
  if (c && c.v === 2 && c.pais === R.pais && Date.now() - c.t < CACHE_HORAS * 3600e3 && c.lista.length) { st.lista = c.lista; return; }
  if (st.cargando) return st.cargando;
  st.cargando = (async () => {
    const q = `/json/stations/search?countrycode=${encodeURIComponent(R.pais)}&hidebroken=true&order=clickcount&reverse=true&limit=${R.cantidad}`;
    const { datos } = await pedir(q);
    const vistas = new Set();
    // Solo emisoras con dirección segura (https) y sin HLS: las demás Chrome no las reproduce en una página https
    st.lista = datos.filter(e => !e.hls && /^https:/.test(e.url_resolved || e.url || '')).map(limpiar)
      .filter(e => e.nombre && !vistas.has(norm(e.nombre)) && vistas.add(norm(e.nombre)));
    store.set(CLAVE_CACHE, {v: 2, pais: R.pais, t: Date.now(), lista: st.lista});
  })();
  try { await st.cargando; } finally { st.cargando = null; }
}
// Avisa a Radio Browser que se escuchó la emisora (así ordena por popularidad)
function contarClic(id) { pedir('/json/url/' + encodeURIComponent(id)).catch(() => {}); }

/* ---------- Estática de radio (ruido generado en el momento) ---------- */
let ctx = null, ruido = null;
function estaticaOn() {
  if (!R.estaticaMs) return;
  try {
    ctx = ctx || new (window.AudioContext || window.webkitAudioContext)();
    if (ctx.state === 'suspended') ctx.resume();
    estaticaOff();
    const n = ctx.sampleRate * 2, buf = ctx.createBuffer(1, n, ctx.sampleRate), d = buf.getChannelData(0);
    for (let i = 0; i < n; i++) d[i] = (Math.random() * 2 - 1) * (Math.random() < .002 ? 1 : .55);
    const src = ctx.createBufferSource(); src.buffer = buf; src.loop = true;
    const bp = ctx.createBiquadFilter(); bp.type = 'bandpass'; bp.frequency.value = 2400; bp.Q.value = .6;
    const g = ctx.createGain(); g.gain.value = .16 * R.volumen;
    src.connect(bp).connect(g).connect(ctx.destination); src.start();
    ruido = {src, g, desde: performance.now()};
  } catch (e) { ruido = null; }
}
function estaticaOff() {
  if (!ruido) return;
  const r = ruido; ruido = null;
  const falta = Math.max(0, R.estaticaMs - (performance.now() - r.desde));
  setTimeout(() => {
    try { r.g.gain.setTargetAtTime(0, ctx.currentTime, .06); setTimeout(() => r.src.stop(), 300); } catch (e) {}
  }, falta);
}

/* ---------- Reproducir ---------- */
export function elegir(em) {
  st.actual = {id: em.id, nombre: em.nombre, url: em.url, logo: em.logo, info: em.info, frec: em.frec || frecuencia(em.nombre)};
  st.cancion = '';
  store.set(CLAVE_ULTIMA, st.actual);
  sonar();
  contarClic(em.id);
}
function sonar() {
  const em = st.actual; if (!em) return;
  st.estado = 'cargando'; pintar();
  estaticaOn();
  audio.src = em.url;
  audio.play().catch(err => { if (err && err.name === 'NotAllowedError') { st.estado = 'stop'; estaticaOff(); pintar(); } });
  metadatos();
}
/* ---------- Qué está sonando (por el intermediario de Cloudflare) ---------- */
export const intermediario = () => store.get(CLAVE_INFO, '') || R.queSuena.intermediario;
let tInfo = 0;
async function consultarCancion() {
  clearTimeout(tInfo);
  const base = intermediario(), em = st.actual;
  if (!base || !em || st.estado === 'stop') return;
  try {
    const r = await fetch(base + (base.includes('?') ? '&' : '?') + 'url=' + encodeURIComponent(em.url), {signal: AbortSignal.timeout(10000)});
    const d = await r.json();
    let t = (d.titulo || '').trim();
    if (t && (t === '-' || /^(unknown|untitled)$/i.test(t) || t === em.nombre)) t = '';
    if (st.actual === em && t !== st.cancion) { st.cancion = t; pintar(); metadatos(); }
  } catch (e) {}
  if (st.actual === em && st.estado !== 'stop') tInfo = setTimeout(consultarCancion, R.queSuena.cadaSeg * 1000);
}

function parar() {
  clearTimeout(tInfo); st.cancion = '';
  audio.pause(); audio.removeAttribute('src'); audio.load();
  estaticaOff();
  st.estado = 'stop'; pintar();
}
export function alternar() { st.estado === 'stop' ? sonar() : parar(); }
// Siguiente o anterior: recorre las favoritas, o toda la lista si no hay favoritas
export function saltar(paso) {
  const fav = st.lista.filter(e => st.favs.includes(e.id));
  const ronda = (fav.length > 1 ? fav : st.lista).filter(e => !st.caidas.has(e.id));
  if (!ronda.length) return;
  const i = ronda.findIndex(e => st.actual && e.id === st.actual.id);
  elegir(ronda[(i + paso + ronda.length) % ronda.length]);
}

audio.addEventListener('playing', () => { st.estado = 'sonando'; estaticaOff(); pintar(); consultarCancion(); });
audio.addEventListener('waiting', () => { if (st.estado === 'sonando') { st.estado = 'cargando'; pintar(); } });
audio.addEventListener('error', () => {
  if (!audio.getAttribute('src') || !st.actual) return;
  st.caidas.add(st.actual.id);
  estaticaOff(); st.estado = 'stop'; pintar();
  toast(`${st.actual.nombre} no está transmitiendo ahora. Probá con otra emisora.`, 3800);
});

/* ---------- Controles de la pantalla de bloqueo ---------- */
function metadatos() {
  if (!('mediaSession' in navigator) || !st.actual) return;
  const em = st.actual;
  navigator.mediaSession.metadata = new MediaMetadata({
    title: st.cancion || em.nombre, artist: st.cancion ? em.nombre + (em.frec ? ' ' + em.frec : '') : (em.info || 'Radio en vivo'), album: 'Mapa Central · Radio',
    artwork: em.logo ? [{src: em.logo, sizes: '256x256'}] : []
  });
}
if ('mediaSession' in navigator) {
  const ms = navigator.mediaSession;
  const h = (a, f) => { try { ms.setActionHandler(a, f); } catch (e) {} };
  h('play', sonar); h('pause', parar); h('stop', parar);
  h('nexttrack', () => saltar(1)); h('previoustrack', () => saltar(-1));
}

/* ---------- Dibujo: botón, barra mínima y hoja de emisoras ---------- */
const ICONO = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="8" width="18" height="12" rx="2.5"/><path d="M7 8l10-4.5"/><circle cx="15.5" cy="14" r="2.6"/><path d="M6.5 12.5h4M6.5 15.5h4"/></svg>';
const PLAY = '<svg viewBox="0 0 24 24"><path d="M8 5.5v13l10.5-6.5z" fill="currentColor"/></svg>';
const STOP = '<svg viewBox="0 0 24 24"><rect x="7" y="7" width="10" height="10" rx="1.5" fill="currentColor"/></svg>';
const SIG = '<svg viewBox="0 0 24 24"><path d="M6 5.5v13l8.5-6.5zM16.5 5.5h2.5v13h-2.5z" fill="currentColor"/></svg>';
const ANT = '<svg viewBox="0 0 24 24"><path d="M18 5.5v13l-8.5-6.5zM5 5.5h2.5v13H5z" fill="currentColor"/></svg>';
export const logo = (em, cls) => `<span class="${cls}">${em.logo ? `<img src="${esc(em.logo)}" alt="" loading="lazy" referrerpolicy="no-referrer" onerror="this.remove()">` : ''}<i>${esc((em.nombre || '?').trim().charAt(0).toUpperCase())}</i></span>`;
export const textoEstado = () => ({cargando: 'Sintonizando…', sonando: 'En vivo', stop: 'En pausa'})[st.estado];

function pintar() {
  const b = document.body, on = st.estado !== 'stop';
  b.classList.toggle('radio-on', !!st.actual && on);
  $('#b-radio').classList.toggle('on', on);
  const bar = $('#radiobar');
  if (st.actual && on) {
    bar.hidden = false;
    bar.querySelector('.rb-l').innerHTML = logo(st.actual, 'rlogo') + `<span class="rb-t"><b>${esc(st.actual.nombre)}</b><small class="${st.estado}">${st.estado === 'sonando' && st.cancion ? '♪ ' + esc(st.cancion) : textoEstado()}</small></span>`;
    bar.querySelector('.rb-pp').innerHTML = st.estado === 'stop' ? PLAY : STOP;
  } else bar.hidden = true;
  if ('mediaSession' in navigator) navigator.mediaSession.playbackState = on ? 'playing' : 'paused';
  if (sheetOpen() && sheetKind() === 'radio') pintarHoja();
  document.dispatchEvent(new CustomEvent('radio:cambio'));   // avisa a la vista de radio
}

function filaEmisora(em) {
  const fav = st.favs.includes(em.id), act = st.actual && st.actual.id === em.id;
  return `<div class="row rrow${act ? ' act' : ''}${st.caidas.has(em.id) ? ' caida' : ''}" data-id="${esc(em.id)}">
    <button type="button" class="rplay" data-play="${esc(em.id)}">${logo(em, 'rlogo')}<span><b>${esc(em.nombre)}</b><small>${em.frec ? '<span class="frec">' + esc(em.frec) + '</span> ' : ''}${esc(em.info || 'Paraguay')}${act ? ' · <em>' + textoEstado() + '</em>' : ''}</small></span></button>
    <button type="button" class="rfav${fav ? ' on' : ''}" data-fav="${esc(em.id)}" aria-label="${fav ? 'Quitar de favoritas' : 'Agregar a favoritas'}" aria-pressed="${fav}"><svg viewBox="0 0 24 24"><path d="M12 3.2l2.7 5.6 6.1.8-4.5 4.2 1.1 6-5.4-3-5.4 3 1.1-6-4.5-4.2 6.1-.8z"/></svg></button>
  </div>`;
}
function listaVisible() {
  let l = st.pestana === 'favs' ? st.favs.map(id => st.lista.find(e => e.id === id)).filter(Boolean) : st.lista;
  const f = norm(st.filtro.trim());
  if (f) l = l.filter(e => norm(e.nombre + ' ' + e.info).includes(f));
  return l;
}
function pintarHoja() {
  const cont = $('#rlist'); if (!cont) return;
  $('#rnow').innerHTML = st.actual
    ? `${logo(st.actual, 'rlogo grande')}<span class="rn-t"><small class="${st.estado}">${textoEstado()}${st.actual.frec ? ' · ' + esc(st.actual.frec) : ''}</small><b>${esc(st.actual.nombre)}</b>${st.cancion ? '<small class="cancion">♪ ' + esc(st.cancion) + '</small>' : ''}</span>
       <button type="button" class="rbtn" data-act="ant" aria-label="Emisora anterior">${ANT}</button>
       <button type="button" class="rbtn pri" data-act="pp" aria-label="${st.estado === 'stop' ? 'Escuchar' : 'Parar'}">${st.estado === 'stop' ? PLAY : STOP}</button>
       <button type="button" class="rbtn" data-act="sig" aria-label="Emisora siguiente">${SIG}</button>`
    : '<p class="muted">Elegí una emisora de la lista para empezar.</p>';
  document.querySelectorAll('#rtabs button').forEach(b => b.classList.toggle('on', b.dataset.tab === st.pestana));
  if (st.cargando && !st.lista.length) { cont.innerHTML = '<p class="muted">Buscando emisoras…</p>'; return; }
  const l = listaVisible();
  cont.innerHTML = l.length ? l.map(filaEmisora).join('')
    : `<p class="muted">${st.pestana === 'favs' && !st.filtro ? 'Todavía no tenés favoritas. Tocá la estrella de una emisora para sumarla acá.' : st.lista.length ? 'No encontré emisoras con ese nombre.' : 'No pude traer las emisoras. Revisá tu conexión y volvé a abrir la radio.'}</p>`;
}

export async function abrirRadio() {
  if (!st.favs.length && st.pestana === 'favs') st.pestana = 'todas';
  openSheet(`<h2>Radio</h2>
    <div id="rnow" class="rnow"></div>
    <div class="seg" id="rtabs"><button type="button" data-tab="favs">Favoritas</button><button type="button" data-tab="todas">Todas</button></div>
    <input id="rq" class="rq" type="search" placeholder="Buscar emisora o ciudad" autocomplete="off" enterkeyhint="search" aria-label="Buscar emisora" value="${esc(st.filtro)}">
    <div id="rlist"></div>
    <details class="rinfo"><summary>Nombre de la canción</summary>
      <p class="muted">Pegá la dirección de tu intermediario de Cloudflare (termina en <b>.workers.dev</b>). Queda guardada solo en este celular.</p>
      <div class="rinfo-f"><input id="rinfo" type="url" placeholder="https://….workers.dev" value="${esc(intermediario())}" autocomplete="off"><button type="button" class="btn pri" id="rinfo-ok">Guardar</button></div>
    </details>
    <p class="muted rpie">Emisoras de <a href="https://www.radio-browser.info" target="_blank" rel="noopener">Radio Browser</a>. Solo aparecen las que se pueden escuchar desde una página segura.</p>`, 'radio');
  pintarHoja();
  $('#rq').oninput = e => { st.filtro = e.target.value; pintarHoja(); };
  $('#rinfo-ok').onclick = () => {
    const v = $('#rinfo').value.trim().replace(/\/+$/, '');
    if (v && !/^https:\/\/[^\s]+$/.test(v)) { toast('La dirección tiene que empezar con https://'); return; }
    store.set(CLAVE_INFO, v);
    toast(v ? 'Listo. Ahora vas a ver qué canción suena, si la radio lo informa.' : 'Listo, sin nombre de canción.', 3200);
    consultarCancion();
  };
  try { await cargarLista(); } catch (e) { toast('No pude traer las emisoras. Revisá tu conexión.', 3800); }
  if (sheetKind() === 'radio') pintarHoja();
  document.dispatchEvent(new CustomEvent('radio:cambio'));
}

export function iniciarRadio() {
  $('#radiobar .rb-pp').onclick = alternar;
  $('#radiobar .rb-sig').onclick = () => saltar(1);
  $('#sc').addEventListener('click', e => {
    if (sheetKind() !== 'radio') return;
    const t = e.target.closest('[data-play],[data-fav],[data-act],[data-tab]'); if (!t) return;
    if (t.dataset.play) {
      const em = st.lista.find(x => x.id === t.dataset.play);
      if (!em) return;
      if (st.actual && st.actual.id === em.id && st.estado !== 'stop') parar(); else elegir(em);
    } else if (t.dataset.fav) {
      const id = t.dataset.fav, i = st.favs.indexOf(id);
      i >= 0 ? st.favs.splice(i, 1) : st.favs.push(id);
      store.set(CLAVE_FAVS, st.favs); pintarHoja(); document.dispatchEvent(new CustomEvent('radio:cambio'));
    } else if (t.dataset.tab) { st.pestana = t.dataset.tab; pintarHoja(); }
    else if (t.dataset.act === 'pp') alternar();
    else if (t.dataset.act === 'sig') saltar(1);
    else if (t.dataset.act === 'ant') saltar(-1);
  });
  pintar();
}
