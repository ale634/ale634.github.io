/* Carga del mapa: descarga de datos, barra de progreso y diagnóstico si algo falla */
import { CONFIG } from './config.js';
import { app } from './estado.js';
import { $, esc, fmtB } from './util.js';

let bytes = 0, lastErr = '', nJson = 0, nTile = 0;

/* Todas las descargas del mapa pasan por acá (protocolo "ofm://"):
   así se cuentan los datos recibidos y se registran los errores. */
export function registrarDescargas() {
  maplibregl.addProtocol('ofm', async (params, ctl) => {
    const url = 'https://' + params.url.slice(6);
    if (params.type === 'json') nJson++; else nTile++;
    let r;
    try { r = await fetch(url, {signal:ctl.signal}); }
    catch (e) { if (e.name !== 'AbortError') lastErr = 'No se pudo descargar: ' + (e.message || e); throw e; }
    if (params.type === 'json') {
      if (!r.ok) { lastErr = 'Servidor del mapa: HTTP ' + r.status; throw new Error(lastErr); }
      const j = await r.json();
      if (Array.isArray(j.tiles)) j.tiles = j.tiles.map(u => u.replace(/^https:\/\//, 'ofm://'));
      return {data:j};
    }
    if (!r.ok) return {data:new ArrayBuffer(0)};
    const b = await r.arrayBuffer(); bytes += b.byteLength;
    if (!app.ready) $('#smsg').textContent = 'Descargando el mapa… ' + fmtB(bytes);
    return {data:b};
  });
}

async function diagnose() {
  const out = [];
  const T = p => Promise.race([p, new Promise((_, rj) => setTimeout(() => rj(new Error('sin respuesta')), 8000))]);
  const run = async (name, fn) => { try { out.push([name, await T(fn())]); } catch (e) { out.push([name, 'Falla: ' + ((e && e.message) || e)]); } };
  await run('Internet desde la página', async () => { const r = await fetch('https://' + CONFIG.servicios.mapa, {cache:'no-store'}); return r.ok ? 'OK' : 'HTTP ' + r.status; });
  out.push(['Pedidos del mapa', nJson + ' índice · ' + nTile + ' piezas']);
  out.push(['Datos del mapa recibidos', fmtB(bytes)]);
  if (lastErr) out.push(['Último error', lastErr.slice(0, 160)]);
  return out;
}

export const ocultarCarga = () => $('#splash').classList.add('gone');

// Barra de progreso y, si tarda demasiado, diagnóstico en pantalla
export function seguirCarga(map) {
  let req = 0, got = 0;
  const sbar = $('#sbar');
  map.on('dataloading', e => { if (e.tile) { req++; sbar.style.width = Math.max(4, 100*got/req) + '%'; } });
  map.on('data', e => { if (e.tile && e.dataType === 'source') { got++; sbar.style.width = Math.max(4, 100*got/Math.max(req, 1)) + '%'; } });
  map.on('error', e => { const m = e && e.error && e.error.message; if (m && !/abort/i.test(m)) lastErr = m; });
  const failT = setTimeout(async () => {
    if (app.ready) return;
    $('#smsg').textContent = 'Está tardando más de lo normal. Revisando qué pasa…';
    const d = await diagnose();
    if (app.ready) return;
    $('#smsg').innerHTML = 'El mapa no terminó de cargar. Si sigue así, sacale captura a esta pantalla y mandásela a Claude.'
      + '<div class="diag">' + d.map(([a, b]) => `<div><span>${esc(a)}</span><b>${esc(b)}</b></div>`).join('') + '</div>'
      + '<button class="btn pri" type="button" id="retry">Reintentar</button> <button class="btn" type="button" id="skip">Entrar igual</button>';
    $('#retry').onclick = () => location.reload();
    $('#skip').onclick = ocultarCarga;
  }, CONFIG.esperaDiagnosticoSeg*1000);
  map.once('load', () => clearTimeout(failT));
}
