/* Vista de radio: pantalla completa centrada en la música, con la emisora actual,
   ondas de sonido animadas, un dial de emisoras y un minimapa abajo a la izquierda.
   El minimapa es el mismo mapa de siempre achicado (así comparte ruta, lugares y colores).
   Las ondas son una animación: los navegadores no dejan leer el sonido de radios de otros sitios. */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, PT, reduce, toast } from './util.js';
import { sheetOpen, closeSheet } from './hoja.js';
import { st, cargarLista, elegir, alternar, saltar, textoEstado, logo, abrirRadio } from './radio.js';

const MM = CONFIG.radio.minimapa;
const PLAY = '<svg viewBox="0 0 24 24"><path d="M8 5.5v13l10.5-6.5z" fill="currentColor"/></svg>';
const STOP = '<svg viewBox="0 0 24 24"><rect x="7" y="7" width="10" height="10" rx="1.5" fill="currentColor"/></svg>';
const SIG = '<svg viewBox="0 0 24 24"><path d="M6 5.5v13l8.5-6.5zM16.5 5.5h2.5v13h-2.5z" fill="currentColor"/></svg>';
const ANT = '<svg viewBox="0 0 24 24"><path d="M18 5.5v13l-8.5-6.5zM5 5.5h2.5v13H5z" fill="currentColor"/></svg>';

async function pedirPantalla() {
  try { V.wake = await navigator.wakeLock.request('screen'); V.wake.addEventListener('release', () => { V.wake = null; }); } catch (e) {}
}
const V = {on: false, camara: null, watch: null, wake: null, rumbo: 0, vel: null, raf: 0};

/* ---------- Ondas de sonido (animación, no ecualizador) ---------- */
const cv = () => $('#vr-ondas');
let energia = 0, meta = 0, golpe = 0, tGolpe = 0;
function dibujarOndas(t) {
  const c = cv(); if (!c) return;
  const dpr = Math.min(devicePixelRatio || 1, 2), w = c.clientWidth, h = c.clientHeight;
  if (c.width !== Math.round(w * dpr) || c.height !== Math.round(h * dpr)) { c.width = Math.round(w * dpr); c.height = Math.round(h * dpr); }
  const g = c.getContext('2d');
  g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, w, h);

  // Cuánto "se mueve" la música: tranquila en pausa, nerviosa al sintonizar, con golpes al sonar
  const s = t / 1000;
  if (st.estado === 'sonando') {
    meta = .55 + .25 * Math.sin(s * .7) + .15 * Math.sin(s * 2.3 + 1);
    if (s - tGolpe > .42 + .2 * Math.sin(s * 1.7)) { golpe = 1; tGolpe = s; }
  } else meta = st.estado === 'cargando' ? .35 : .06;
  energia += (meta - energia) * .06; golpe *= .9;
  const ruido = st.estado === 'cargando';

  const capas = [['#22e3ff', 1, .9], ['#ff8a5b', .8, 1.3], ['#ff3ea5', 1.15, .7], ['#ffb347', .55, 1.8]];
  g.globalCompositeOperation = 'lighter'; g.lineCap = 'round';
  capas.forEach(([color, amp, vel], i) => {
    g.beginPath();
    for (let x = 0; x <= w; x += 3) {
      const u = x / w, borde = Math.sin(Math.PI * u) ** 1.6;      // las puntas quedan quietas
      let y = Math.sin(u * 9 * amp + s * 2.2 * vel + i) * .55 + Math.sin(u * 23 / amp - s * 3.1 * vel) * .3 + Math.sin(u * 4 + s * vel) * .4;
      if (ruido) y += (Math.random() - .5) * 1.4;
      y = h / 2 + y * borde * (h * .36) * (energia * amp + golpe * .25);
      x ? g.lineTo(x, y) : g.moveTo(x, y);
    }
    g.strokeStyle = color; g.globalAlpha = .85; g.lineWidth = 2.6 - i * .35;
    g.shadowColor = color; g.shadowBlur = 14;
    g.stroke();
  });
  g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.shadowBlur = 0;
  // Anillo que late alrededor del logo
  const anillo = $('#vr-logo'); if (anillo) anillo.style.setProperty('--pulso', (energia * .5 + golpe * .5).toFixed(3));
}
function animar(t) { if (!V.on) return; dibujarOndas(t); V.raf = requestAnimationFrame(animar); }

/* ---------- Dibujo de la vista ---------- */
function ordenDial() {
  const fav = st.favs.map(id => st.lista.find(e => e.id === id)).filter(Boolean);
  return fav.concat(st.lista.filter(e => !st.favs.includes(e.id))).slice(0, 40);
}
// Nombre sin la frecuencia (la frecuencia ya se ve en su propio cartel)
function sinFrec(em) {
  if (!em.frec) return em.nombre;
  const n = em.frec.split(' ')[0].replace('.', '[.,]');
  return em.nombre.replace(new RegExp('\\s*(?:\\b(?:AM|FM)\\s*)?' + n + '(?:\\s*(?:AM|FM)\\b)?', 'i'), '').trim() || em.nombre;
}
function pintar() {
  if (!V.on) return;
  const em = st.actual;
  $('#vr-now').innerHTML = em
    ? `<div id="vr-logo" class="vr-logo">${logo(em, 'rlogo')}</div>
       <div class="vr-txt"><small class="${st.estado}">${textoEstado()}</small><b>${esc(sinFrec(em))}</b><span>${esc(em.info || 'Paraguay')}</span></div>
       ${em.frec ? `<div class="vr-frec"><b>${esc(em.frec.split(' ')[0])}</b><small>${esc(em.frec.split(' ')[1] || '')}</small></div>` : ''}`
    : `<div id="vr-logo" class="vr-logo"><span class="rlogo"><i>♪</i></span></div><div class="vr-txt"><small>Radio</small><b>Elegí una emisora</b><span>Tocá una del dial de abajo</span></div>`;
  const c = $('#vr-cancion');
  c.hidden = !(em && st.cancion && st.estado !== 'stop');
  if (!c.hidden && c.dataset.t !== st.cancion) { c.dataset.t = st.cancion; c.innerHTML = `<small>Está sonando</small><b>${esc(st.cancion)}</b>`; }
  $('#vr-pp').innerHTML = st.estado === 'stop' ? PLAY : STOP;
  $('#vr-pp').setAttribute('aria-label', st.estado === 'stop' ? 'Escuchar' : 'Parar');
  const dial = $('#vr-dial');
  if (!st.lista.length) { dial.innerHTML = `<p class="muted">${st.cargando ? 'Buscando emisoras…' : 'No pude traer las emisoras. Revisá tu conexión.'}</p>`; return; }
  dial.innerHTML = ordenDial().map(e => `<button type="button" class="vr-em${em && em.id === e.id ? ' on' : ''}${st.caidas.has(e.id) ? ' caida' : ''}" data-id="${esc(e.id)}">${logo(e, 'rlogo')}<b>${esc(e.nombre)}</b>${e.frec ? `<small>${esc(e.frec)}</small>` : ''}${st.favs.includes(e.id) ? '<i class="fav">★</i>' : ''}</button>`).join('');
  const act = dial.querySelector('.on'); if (act) act.scrollIntoView({inline: 'center', block: 'nearest', behavior: reduce ? 'auto' : 'smooth'});
  requestAnimationFrame(flechas);
}

/* ---------- Minimapa: sigue tu ubicación y gira según hacia dónde vas ---------- */
function moverMinimapa(c, rumbo) {
  if (document.body.classList.contains('nav')) return;   // navegando, la ruta maneja la cámara
  app.map.easeTo({center: c, zoom: MM.zoom, pitch: MM.inclinacion, bearing: MM.girarConRumbo ? rumbo : 0, duration: reduce ? 0 : 900});
}
function enGPS(p) {
  const c = [p.coords.longitude, p.coords.latitude];
  app.map.getSource('me').setData(PT(c));
  const v = p.coords.speed;
  V.vel = v != null && !isNaN(v) ? v * 3.6 : null;
  if (p.coords.heading != null && !isNaN(p.coords.heading) && V.vel > 4) V.rumbo = p.coords.heading;
  moverMinimapa(c, V.rumbo);
  pintarInfo();
}
function pintarInfo() {
  $('#vr-vel').innerHTML = V.vel != null ? `<b>${Math.round(V.vel)}</b><small>km/h</small>` : '';
  $('#vr-zona').textContent = $('#zone-a').textContent || 'Gran Asunción';
}
function brujula() { $('#vr-n').style.transform = `rotate(${-app.map.getBearing()}deg)`; }

/* ---------- Entrar y salir de la vista ---------- */
function redimensionar() { requestAnimationFrame(() => { app.map.resize(); brujula(); }); }

export async function abrirVista(sinHistorial) {
  if (V.on || !app.map) return;
  if (sheetOpen()) closeSheet();
  const map = app.map;
  V.on = true;
  V.camara = {center: map.getCenter(), zoom: map.getZoom(), pitch: map.getPitch(), bearing: map.getBearing()};
  document.body.classList.add('vradio');
  $('#vradio').hidden = false;
  if (!sinHistorial) { try { history.pushState({vista: 'radio'}, ''); } catch (e) {} }
  redimensionar();
  map.easeTo({zoom: MM.zoom, pitch: MM.inclinacion, duration: 0});
  pintar(); pintarInfo();
  V.raf = requestAnimationFrame(animar);
  map.on('rotate', brujula); map.on('moveend', pintarInfo);
  if (navigator.geolocation) V.watch = navigator.geolocation.watchPosition(enGPS, () => {}, {enableHighAccuracy: true, maximumAge: 2000});
  pedirPantalla();   // pantalla encendida, como en el auto
  try { await cargarLista(); } catch (e) { toast('No pude traer las emisoras. Revisá tu conexión.', 3800); }
  pintar();
}
function cerrarVista(desdeAtras) {
  if (!V.on) return;
  const map = app.map;
  V.on = false;
  cancelAnimationFrame(V.raf);
  if (V.watch != null) navigator.geolocation.clearWatch(V.watch);
  V.watch = null;
  try { if (V.wake) V.wake.release(); } catch (e) {}
  V.wake = null;
  map.off('rotate', brujula); map.off('moveend', pintarInfo);
  document.body.classList.remove('vradio');
  $('#vradio').hidden = true;
  redimensionar();
  if (V.camara && !document.body.classList.contains('nav')) map.jumpTo(V.camara);
  if (!desdeAtras && history.state && history.state.vista) { try { history.back(); } catch (e) {} }
}

/* ---------- Dial en la compu: flechas, arrastrar con el mouse y la ruedita ---------- */
function flechas() {
  const d = $('#vr-dial'), fin = d.scrollWidth - d.clientWidth - 2;
  $('#vr-izq').hidden = d.scrollLeft <= 2;
  $('#vr-der').hidden = d.scrollLeft >= fin;
}
function iniciarDial() {
  const d = $('#vr-dial');
  const mover = dir => d.scrollBy({left: dir * d.clientWidth * .8, behavior: reduce ? 'auto' : 'smooth'});
  $('#vr-izq').onclick = () => mover(-1);
  $('#vr-der').onclick = () => mover(1);
  d.addEventListener('scroll', flechas, {passive: true});
  addEventListener('resize', flechas);
  // La ruedita del mouse mueve el dial de costado
  d.addEventListener('wheel', e => {
    if (Math.abs(e.deltaY) > Math.abs(e.deltaX)) { d.scrollLeft += e.deltaY; e.preventDefault(); }
  }, {passive: false});
  // Arrastrar manteniendo apretado el botón del mouse (en el celular ya se desliza con el dedo)
  let x0 = 0, s0 = 0, apretado = false, arrastro = false;
  d.addEventListener('pointerdown', e => {
    if (e.pointerType !== 'mouse' || e.button !== 0) return;
    apretado = true; arrastro = false; x0 = e.clientX; s0 = d.scrollLeft;
  });
  addEventListener('pointermove', e => {
    if (!apretado) return;
    const dx = e.clientX - x0;
    if (!arrastro && Math.abs(dx) > 6) { arrastro = true; d.classList.add('arrastrando'); }
    if (arrastro) { d.scrollLeft = s0 - dx; e.preventDefault(); }
  });
  addEventListener('pointerup', () => {
    if (!apretado) return;
    apretado = false; d.classList.remove('arrastrando');
    if (arrastro) setTimeout(() => { arrastro = false; }, 0);
  });
  // Si se arrastró, el soltar no cuenta como toque en una emisora
  d.addEventListener('click', e => { if (arrastro) { e.stopPropagation(); e.preventDefault(); } }, true);
  d.addEventListener('dragstart', e => e.preventDefault());
}

export function iniciarVistaRadio() {
  iniciarDial();
  $('#b-radio').onclick = () => abrirVista();
  $('#rb-open').onclick = () => abrirVista();
  $('#vr-mapa').onclick = () => cerrarVista();
  $('#vr-mm').onclick = () => cerrarVista();
  $('#vr-ant').innerHTML = ANT; $('#vr-sig').innerHTML = SIG;
  $('#vr-pp').onclick = alternar;
  $('#vr-sig').onclick = () => saltar(1);
  $('#vr-ant').onclick = () => saltar(-1);
  $('#vr-todas').onclick = abrirRadio;
  $('#vr-dial').addEventListener('click', e => {
    const b = e.target.closest('[data-id]'); if (!b) return;
    const em = st.lista.find(x => x.id === b.dataset.id); if (!em) return;
    if (st.actual && st.actual.id === em.id) alternar(); else elegir(em);
  });
  document.addEventListener('radio:cambio', pintar);
  // El botón "atrás" de Android: primero cierra la hoja (si hay), después vuelve al mapa
  addEventListener('popstate', () => { if (V.on && !(history.state && history.state.vista)) cerrarVista(true); });
  // Al volver a la pestaña, retomar la pantalla encendida
  document.addEventListener('visibilitychange', async () => {
    if (V.on && document.visibilityState === 'visible' && !V.wake) pedirPantalla();
  });
  // Abrir directo en la vista de radio con ?vista=radio (sirve para un acceso directo en el celular)
  if (new URLSearchParams(location.search).get('vista') === 'radio') {
    const ir = () => abrirVista();
    app.ready ? ir() : app.map.once('load', ir);
  }
}
