/* Buscador: mientras escribís busca entre los lugares cargados en el mapa;
   al tocar "buscar" en el teclado busca en toda el área (Nominatim). */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, norm, km, pname } from './util.js';
import { groupOf, subName } from './categorias.js';
import { iconURL } from './iconos.js';
import { openPlace, fromFeature } from './lugares.js';

let R = [], local = [], remote = [];

function drawResults(note) {
  const res = $('#results');
  R = local.concat(remote);
  const row = (pl, i) => `<button class="row" type="button" data-i="${i}"><img src="${iconURL(pl.group)}" alt=""><span><b>${esc(pl.name)}</b><small>${esc(pl.addr || subName(pl.sub, pl.cls))}</small></span></button>`;
  let h = '';
  if (local.length) h += '<h4>En el mapa</h4>' + local.map((p, i) => row(p, i)).join('');
  if (remote.length) h += `<h4>Resultados en ${esc(CONFIG.busqueda.nombreZona)}</h4>` + remote.map((p, i) => row(p, i + local.length)).join('');
  if (note) h += `<p>${esc(note)}</p>`;
  res.innerHTML = h; res.hidden = !h;
}

function localSearch() {
  const qi = $('#q'), q = norm(qi.value.trim());
  $('#qx').hidden = !qi.value; remote = [];
  if (q.length < 2) { local = []; $('#results').hidden = true; return; }
  const map = app.map, seen = new Set(), c = map.getCenter();
  local = [];
  for (const f of map.querySourceFeatures('omt', {sourceLayer:'poi'})) {
    const p = f.properties;
    if (!p.name || !f.geometry || f.geometry.type !== 'Point' || !norm(pname(p)).includes(q)) continue;
    const pl = fromFeature(f), k = pl.name + pl.lat.toFixed(3); if (seen.has(k)) continue; seen.add(k);
    pl.d = km(c.lng, c.lat, pl.lon, pl.lat); local.push(pl);
  }
  local = local.sort((a, b) => a.d - b.d).slice(0, 6);
  drawResults(`Tocá buscar en el teclado para buscar en todo ${CONFIG.busqueda.nombreZona}.`);
}

async function remoteSearch(e) {
  e.preventDefault();
  const q = $('#q').value.trim(); if (q.length < 2) return;
  drawResults('Buscando…');
  try {
    const b = CONFIG.busqueda;
    const u = `${CONFIG.servicios.buscador}?format=jsonv2&limit=10&countrycodes=${b.pais}&accept-language=es&bounded=1&viewbox=${b.caja}&q=${encodeURIComponent(q)}`;
    const j = await (await fetch(u)).json();
    remote = j.map(o => ({name:o.name || o.display_name.split(',')[0], sub:o.type, cls:o.category, group:groupOf(o.type, o.category), lat:+o.lat, lon:+o.lon, addr:o.display_name.split(',').slice(1, 4).join(',').trim(), osm:o.osm_type && o.osm_id ? [o.osm_type, o.osm_id] : null}));
    drawResults(remote.length || local.length ? '' : `No encontré nada con ese nombre en ${b.nombreZona}.`);
  } catch (x) { drawResults('No pude buscar ahora. Revisá tu conexión.'); }
}

export function iniciarBusqueda() {
  const qi = $('#q'), res = $('#results');
  let ql = 0;
  qi.addEventListener('input', () => { clearTimeout(ql); ql = setTimeout(localSearch, 220); });
  qi.addEventListener('focus', () => { if (res.innerHTML && qi.value) res.hidden = false; });
  $('#qx').onclick = () => { qi.value = ''; local = remote = []; res.hidden = true; $('#qx').hidden = true; qi.focus(); };
  $('#sf').addEventListener('submit', remoteSearch);
  res.addEventListener('click', e => { const r = e.target.closest('.row'); if (!r) return; res.hidden = true; qi.blur(); openPlace(R[+r.dataset.i]); });
  app.map.on('movestart', e => { if (e.originalEvent) res.hidden = true; });
}
