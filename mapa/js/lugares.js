/* Lugares: ficha de cada lugar, horarios y contacto, guardados ("Mis lugares")
   y la lista de lugares en pantalla. También maneja los toques en el mapa. */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, store, toast, fly, km, fmtD, pname } from './util.js';
import { grupo, groupOf, subName } from './categorias.js';
import { iconURL } from './iconos.js';
import { openSheet, closeSheet, sheetOpen } from './hoja.js';
import { categoriaActual } from './filtros.js';
import { startRoute, renderRouteSheet, tocoRuta, toqueLargoReciente } from './rutas.js';

/* ---------- Ayudas ---------- */
export function fromFeature(f) {
  const p = f.properties, [lon, lat] = f.geometry.coordinates;
  return {name:pname(p), sub:p.subclass, cls:p['class'], group:groupOf(p.subclass, p['class']), lat, lon};
}
const placeId = pl => pl.name + '|' + pl.lat.toFixed(5) + '|' + pl.lon.toFixed(5);

/* ---------- Mis lugares (guardados en el celular) ---------- */
let favs = store.get('cpy.favs', []);
const isFav = pl => favs.some(f => f.id === placeId(pl));
export function renderFavs() {
  if (!app.ready) return;
  app.map.getSource('fav').setData({type:'FeatureCollection', features:favs.map(f => ({type:'Feature', properties:{id:f.id}, geometry:{type:'Point', coordinates:[f.lon, f.lat]}}))});
}
function toggleFav(pl) {
  const id = placeId(pl);
  if (isFav(pl)) { favs = favs.filter(f => f.id !== id); toast('Quitado de Mis lugares'); }
  else { favs.unshift({id, name:pl.name, group:pl.group, sub:pl.sub || '', cls:pl.cls || '', lat:pl.lat, lon:pl.lon}); toast('Guardado en Mis lugares'); }
  store.set('cpy.favs', favs); renderFavs();
}
const desdeFav = f => ({name:f.name, group:f.group, sub:f.sub, cls:f.cls, lat:f.lat, lon:f.lon});

/* ---------- Ficha de un lugar ---------- */
let detTok = 0;
export function openPlace(pl) {
  const gr = grupo(pl.group);
  if (app.ready) app.map.getSource('sel').setData({type:'Feature', properties:{}, geometry:{type:'Point', coordinates:[pl.lon, pl.lat]}});
  const dest = pl.lat.toFixed(6) + ',' + pl.lon.toFixed(6);
  openSheet(`
    <h2>${esc(pl.name)}</h2>
    <div class="kind"><img src="${iconURL(gr.id)}" alt=""><span>${esc(subName(pl.sub, pl.cls))} · ${esc(gr.n)}</span></div>
    ${pl.addr ? `<p class="muted">${esc(pl.addr)}</p>` : ''}
    <div class="acts">
      <button class="btn pri" type="button" id="rtbtn">Marcar ruta</button>
      <button class="btn" type="button" id="favbtn">${isFav(pl) ? 'Quitar de guardados' : 'Guardar'}</button>
      ${pl.pin ? '' : `<a class="btn" href="https://www.google.com/search?q=${encodeURIComponent(pl.name + ' Paraguay')}" target="_blank" rel="noopener">Buscar en Google</a>`}
      <a class="btn" href="https://www.google.com/maps/dir/?api=1&destination=${dest}" target="_blank" rel="noopener">Google Maps</a>
      <a class="btn" href="https://waze.com/ul?ll=${pl.lat.toFixed(6)},${pl.lon.toFixed(6)}&navigate=yes" target="_blank" rel="noopener">Ir con Waze</a>
    </div>
    ${pl.pin ? `<p class="muted">Ubicación: ${pl.lat.toFixed(5)}, ${pl.lon.toFixed(5)}</p>` : '<dl class="info" id="det"><div><dt>Detalles</dt><dd class="muted">Buscando horarios y contacto…</dd></div></dl>'}`, 'place');
  $('#rtbtn').onclick = () => startRoute(pl);
  $('#favbtn').onclick = () => { toggleFav(pl); $('#favbtn').textContent = isFav(pl) ? 'Quitar de guardados' : 'Guardar'; };
  fly([pl.lon, pl.lat], 16);
  if (!pl.pin) loadDetails(pl, ++detTok);
}

// Horarios, teléfono y web desde OpenStreetMap (Overpass)
async function loadDetails(pl, tok) {
  let q;
  if (pl.osm) q = `[out:json][timeout:12];${pl.osm[0]}(${pl.osm[1]});out tags center 1;`;
  else { const n = pl.name.replace(/\\/g, '\\\\').replace(/"/g, '\\"'); q = `[out:json][timeout:12];nwr(around:70,${pl.lat},${pl.lon})["name"="${n}"];out tags center 1;`; }
  let tags = null;
  try {
    const ctl = new AbortController(), t = setTimeout(() => ctl.abort(), 14000);
    const r = await fetch(CONFIG.servicios.detalles, {method:'POST', body:'data=' + encodeURIComponent(q), headers:{'Content-Type':'application/x-www-form-urlencoded'}, signal:ctl.signal});
    clearTimeout(t);
    const j = await r.json(); tags = j.elements && j.elements[0] && j.elements[0].tags;
  } catch (e) {}
  if (tok !== detTok || !$('#det')) return;
  const rows = [];
  if (tags) {
    const tel = tags.phone || tags['contact:phone'] || tags['contact:mobile'];
    const web = tags.website || tags['contact:website'] || tags['contact:facebook'] || tags['contact:instagram'];
    const addr = [tags['addr:street'], tags['addr:housenumber']].filter(Boolean).join(' ') + (tags['addr:city'] ? ', ' + tags['addr:city'] : '');
    if (tags.opening_hours) rows.push(['Horario', esc(tags.opening_hours)]);
    if (tel) rows.push(['Teléfono', `<a href="tel:${esc(tel.split(';')[0].replace(/\s/g, ''))}">${esc(tel)}</a>`]);
    if (web) { const u = /^https?:/.test(web) ? web : 'https://' + web; rows.push(['Web', `<a href="${esc(u)}" target="_blank" rel="noopener">${esc(web.replace(/^https?:\/\/(www\.)?/, ''))}</a>`]); }
    if (tags.cuisine) rows.push(['Cocina', esc(tags.cuisine.replace(/;/g, ', ').replace(/_/g, ' '))]);
    if (addr.trim()) rows.push(['Dirección', esc(addr)]);
    if (tags.brand) rows.push(['Marca', esc(tags.brand)]);
    if (tags.delivery === 'yes') rows.push(['Delivery', 'Sí']);
    if (tags.wheelchair) rows.push(['Accesible', tags.wheelchair === 'yes' ? 'Sí' : tags.wheelchair === 'limited' ? 'En parte' : 'No']);
  }
  rows.push(['Ubicación', `${pl.lat.toFixed(5)}, ${pl.lon.toFixed(5)}`]);
  $('#det').innerHTML = rows.map(([a, b]) => `<div><dt>${a}</dt><dd>${b}</dd></div>`).join('')
    + (tags ? '' : '<div><dt></dt><dd class="muted">OpenStreetMap no tiene horarios ni contacto de este lugar.</dd></div>');
}

/* ---------- Lista de lugares en pantalla ---------- */
let listData = [];
function visiblePlaces() {
  const map = app.map, b = map.getBounds(), c = map.getCenter(), cat = categoriaActual(), seen = new Set(), out = [];
  for (const f of map.querySourceFeatures('omt', {sourceLayer:'poi'})) {
    if (!f.properties.name || !f.geometry || f.geometry.type !== 'Point') continue;
    const pl = fromFeature(f);
    if (cat !== 'all' && pl.group !== cat) continue;
    if (!b.contains([pl.lon, pl.lat])) continue;
    const k = pl.name + pl.lat.toFixed(4) + pl.lon.toFixed(4); if (seen.has(k)) continue; seen.add(k);
    pl.d = km(c.lng, c.lat, pl.lon, pl.lat); out.push(pl);
  }
  return out.sort((a, b2) => a.d - b2.d).slice(0, 80);
}
function openList() {
  const map = app.map, cat = categoriaActual();
  const title = cat === 'all' ? 'Lugares en pantalla' : grupo(cat).n;
  if (map.getZoom() < 13.5) {
    openSheet(`<h2>${esc(title)}</h2><p class="lead">Acercá un poco el mapa para ver la lista de lugares.</p><div class="acts"><button class="btn pri" type="button" id="zin">Acercar</button></div>`, 'list');
    $('#zin').onclick = () => { map.easeTo({zoom:15}); map.once('idle', openList); };
    return;
  }
  listData = visiblePlaces();
  openSheet(`<h2>${esc(title)}</h2><p class="muted">${listData.length ? 'Ordenados por cercanía al centro del mapa' : 'No hay lugares de esta categoría en esta zona. Mové el mapa o elegí otra categoría.'}</p>
    <div id="lst">${listData.map((pl, i) => `<button class="row" type="button" data-i="${i}"><img src="${iconURL(pl.group)}" alt=""><span><b>${esc(pl.name)}</b><small>${esc(subName(pl.sub, pl.cls))}</small></span><em class="d">${fmtD(pl.d)}</em></button>`).join('')}</div>`, 'list');
  $('#lst').onclick = e => { const r = e.target.closest('.row'); if (r) openPlace(listData[+r.dataset.i]); };
}

function openFavs() {
  openSheet(`<h2>Mis lugares</h2>${favs.length ? '' : '<p class="lead">Todavía no guardaste lugares. Tocá un ícono en el mapa y elegí «Guardar».</p>'}
    <div id="fl">${favs.map((f, i) => `<button class="row" type="button" data-i="${i}"><img src="${iconURL(f.group)}" alt=""><span><b>${esc(f.name)}</b><small>${esc(subName(f.sub, f.cls))}</small></span></button>`).join('')}</div>`, 'favs');
  $('#fl').onclick = e => { const r = e.target.closest('.row'); if (r) openPlace(desdeFav(favs[+r.dataset.i])); };
}

/* ---------- Toques en el mapa ---------- */
function alTocarMapa(e) {
  const map = app.map;
  if (toqueLargoReciente()) return;
  $('#results').hidden = true;
  const {x, y} = e.point, box = [[x-22, y-22], [x+22, y+22]];
  if (tocoRuta(box) && !map.queryRenderedFeatures(box, {layers:['poi', 'fav']}).length) { renderRouteSheet(); return; }
  const fs = map.queryRenderedFeatures(box, {layers:['fav', 'poi']});
  if (!fs.length) { if (sheetOpen()) closeSheet(); return; }
  const f = fs[0];
  if (f.layer.id === 'fav') { const fv = favs.find(v => v.id === f.properties.id); if (fv) openPlace(desdeFav(fv)); }
  else openPlace(fromFeature(f));
}

export function iniciarLugares() {
  const map = app.map;
  map.on('click', alTocarMapa);
  map.on('mouseenter', 'poi', () => map.getCanvas().style.cursor = 'pointer');
  map.on('mouseleave', 'poi', () => map.getCanvas().style.cursor = '');
  $('#b-list').onclick = openList;
  $('#b-fav').onclick = openFavs;
  addEventListener('claude:export', e => { try { e.detail.setRows('#lst', listData.map(p => ({Nombre:p.name, Tipo:subName(p.sub, p.cls), Distancia:fmtD(p.d)}))); } catch (x) {} });
}
