/* =========================================================
   INTERMEDIARIO "QUÉ ESTÁ SONANDO" (Cloudflare Worker)
   Le pregunta a una radio por internet el nombre de la canción
   y se lo pasa al mapa. Chrome no deja leer ese dato desde una
   página web, por eso hace falta este paso intermedio.

   Uso:  https://TU-WORKER.workers.dev/?url=DIRECCION_DE_LA_RADIO
   Responde: {"titulo": "Artista - Canción", "nombre": "...", "genero": "..."}

   También guarda la clave de TomTom para el tráfico, así no hay que
   pegarla en cada celular:
     GET  /tomtom/estado          → {"tomtom": true|false}
     GET  /tomtom/flujo/Z/X/Y     → mosaico de tráfico en vivo
     POST /tomtom/ruta            → ruta con tráfico (mismo cuerpo que TomTom)

   Y la de Mapbox (tráfico que sí cubre Paraguay), con un tope diario
   para no pasarse del plan gratis:
     GET  /mapbox/estado          → {"mapbox": true|false}
     GET  /mapbox/trafico/Z/X/Y   → mosaico de tráfico en vivo
     GET  /mapbox/ruta?c=lon,lat;lon,lat[;...]&modo=auto|bici|pie → ruta con tráfico

   Cómo publicarlo: Cloudflare → Workers & Pages → Create →
   Start with Hello World → Deploy → Edit code → pegá este archivo
   entero → Deploy.
   Claves (opcionales): en el Worker → Settings → Variables and Secrets →
   Add → tipo Secret: TOMTOM_KEY y/o MAPBOX_TOKEN → Deploy.
   ========================================================= */

// Páginas que pueden usar este intermediario (así nadie más lo aprovecha)
const PERMITIDOS = ['https://ale634.github.io', 'http://localhost:8765'];
const CACHE_SEG = 15;             // guarda la respuesta unos segundos para no molestar a la radio
const MAX_BYTES = 256 * 1024;     // nunca lee más que esto de la transmisión

export default {
  async fetch(req, env, ctx) {
    const origen = req.headers.get('Origin') || '';
    const cors = {
      'Access-Control-Allow-Origin': PERMITIDOS.includes(origen) ? origen : PERMITIDOS[0],
      'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type, Attributes',
      'Vary': 'Origin'
    };
    if (req.method === 'OPTIONS') return new Response(null, { headers: cors });
    if (origen && !PERMITIDOS.includes(origen)) return json({ error: 'origen no permitido' }, 403, cors);

    const ruta = new URL(req.url).pathname;
    if (ruta.startsWith('/tomtom/')) return tomtom(req, env, ctx, ruta, cors);
    if (ruta.startsWith('/mapbox/')) return mapbox(req, env, ctx, ruta, cors);

    const url = new URL(req.url).searchParams.get('url') || '';
    if (!/^https?:\/\/[^\s]+$/i.test(url) || url.length > 500) return json({ error: 'falta ?url= válida' }, 400, cors);

    // Respuesta reciente guardada
    const clave = new Request('https://cache.local/?u=' + encodeURIComponent(url));
    const guardada = await caches.default.match(clave);
    if (guardada) return new Response(guardada.body, { headers: { ...cors, 'Content-Type': 'application/json; charset=utf-8' } });

    let info = { titulo: null, nombre: null, genero: null };
    try { info = await leerIcy(url); } catch (e) { info.error = 'sin respuesta de la radio'; }
    if (!info.titulo) { try { const t = await leerIcecast(url); if (t) info.titulo = t; } catch (e) {} }

    const res = json(info, 200, cors, CACHE_SEG);
    ctx.waitUntil(caches.default.put(clave, res.clone()));
    return res;
  }
};

function json(obj, status, cors, cacheSeg) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { ...cors, 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': cacheSeg ? `public, max-age=${cacheSeg}` : 'no-store' }
  });
}

// Texto que puede venir en UTF-8 o en Latin-1
function decodificar(bytes) {
  try { return new TextDecoder('utf-8', { fatal: true }).decode(bytes); }
  catch (e) { return new TextDecoder('latin1').decode(bytes); }
}

// Lee el título que viaja dentro de la transmisión (metadatos ICY de Shoutcast/Icecast)
async function leerIcy(url) {
  const r = await fetch(url, { headers: { 'Icy-MetaData': '1', 'User-Agent': 'Mozilla/5.0 (RadioInfo)' }, signal: AbortSignal.timeout(8000) });
  const info = { titulo: null, nombre: r.headers.get('icy-name'), genero: r.headers.get('icy-genre') };
  const cada = parseInt(r.headers.get('icy-metaint') || '0', 10);
  if (!r.body || !(cada > 0) || cada > MAX_BYTES) { try { r.body && r.body.cancel(); } catch (e) {} return info; }

  const lector = r.body.getReader();
  let buf = new Uint8Array(0);
  const leerHasta = async n => {
    while (buf.length < n) {
      const { value, done } = await lector.read();
      if (done) throw new Error('se cortó');
      const nuevo = new Uint8Array(buf.length + value.length); nuevo.set(buf); nuevo.set(value, buf.length); buf = nuevo;
      if (buf.length > MAX_BYTES + 4096) throw new Error('demasiado');
    }
  };
  try {
    await leerHasta(cada + 1);
    const largo = buf[cada] * 16;
    if (largo) {
      await leerHasta(cada + 1 + largo);
      const meta = decodificar(buf.slice(cada + 1, cada + 1 + largo)).replace(/\0+$/, '');
      const m = meta.match(/StreamTitle='(.*?)';/s);
      if (m && m[1].trim()) info.titulo = m[1].trim();
    }
  } finally { try { await lector.cancel(); } catch (e) {} }
  return info;
}

// Plan B: algunos servidores Icecast publican lo que suena en /status-json.xsl
async function leerIcecast(url) {
  const u = new URL(url);
  const r = await fetch(u.origin + '/status-json.xsl', { signal: AbortSignal.timeout(5000) });
  if (!r.ok) return null;
  const d = await r.json();
  let fuentes = d.icestats && d.icestats.source;
  if (!fuentes) return null;
  if (!Array.isArray(fuentes)) fuentes = [fuentes];
  const f = fuentes.find(s => s.listenurl && new URL(s.listenurl).pathname === u.pathname) || (fuentes.length === 1 ? fuentes[0] : null);
  return f && (f.title || f.yp_currently_playing) ? String(f.title || f.yp_currently_playing).trim() : null;
}

/* ---------- TomTom: usa la clave guardada como secreto TOMTOM_KEY ---------- */
const TT = 'https://api.tomtom.com';
async function tomtom(req, env, ctx, ruta, cors) {
  const key = env.TOMTOM_KEY;
  if (ruta === '/tomtom/estado') return json({ tomtom: !!key }, 200, cors);
  if (!key) return json({ error: 'falta el secreto TOMTOM_KEY' }, 503, cors);

  // Mosaico de tráfico: /tomtom/flujo/Z/X/Y
  const m = ruta.match(/^\/tomtom\/flujo\/(\d{1,2})\/(\d{1,7})\/(\d{1,7})$/);
  if (m && req.method === 'GET') {
    const clave = new Request('https://cache.local/flujo/' + m[1] + '/' + m[2] + '/' + m[3]);
    const guardado = await caches.default.match(clave);
    if (guardado) return conCors(guardado, cors);
    const r = await fetch(`${TT}/maps/orbis/traffic/flow/vector/tile/${m[1]}/${m[2]}/${m[3]}?apiVersion=2&key=${encodeURIComponent(key)}`);
    const res = new Response(r.body, { status: r.status, headers: { 'Content-Type': r.headers.get('Content-Type') || 'application/vnd.mapbox-vector-tile', 'Cache-Control': 'public, max-age=60' } });
    if (r.ok) ctx.waitUntil(caches.default.put(clave, res.clone()));
    return conCors(res, cors);
  }

  // Ruta con tráfico
  if (ruta === '/tomtom/ruta' && req.method === 'POST') {
    const cuerpo = await req.text();
    if (cuerpo.length > 20000) return json({ error: 'pedido muy grande' }, 413, cors);
    const r = await fetch(`${TT}/maps/orbis/routing/routes/calculate?apiVersion=3&key=${encodeURIComponent(key)}`, {
      method: 'POST', body: cuerpo,
      headers: { 'Content-Type': 'application/json', 'Attributes': 'routes(summary, legs)', 'Accept-Language': 'es-ES' }
    });
    return new Response(r.body, { status: r.status, headers: { ...cors, 'Content-Type': 'application/json; charset=utf-8' } });
  }
  return json({ error: 'no existe' }, 404, cors);
}
function conCors(res, cors) {
  const h = new Headers(res.headers);
  for (const [k, v] of Object.entries(cors)) h.set(k, v);
  return new Response(res.body, { status: res.status, headers: h });
}

/* ---------- Mapbox: usa el secreto MAPBOX_TOKEN, con tope diario ---------- */
const MB = 'https://api.mapbox.com';
// Topes por día (el plan gratis da 200.000 mosaicos y 100.000 rutas por mes)
const TOPE = { mosaicos: 6000, rutas: 3000 };
const PERFIL = { auto: 'driving-traffic', bici: 'cycling', pie: 'walking' };

// Contador aproximado por día, guardado en la caché de Cloudflare
async function contar(tipo) {
  const dia = new Date().toISOString().slice(0, 10);
  const clave = new Request(`https://cache.local/tope/${tipo}/${dia}`);
  const r = await caches.default.match(clave);
  const n = (r ? parseInt(await r.text(), 10) : 0) + 1;
  await caches.default.put(clave, new Response(String(n), { headers: { 'Cache-Control': 'public, max-age=90000' } }));
  return n <= TOPE[tipo];
}

async function mapbox(req, env, ctx, ruta, cors) {
  const tok = env.MAPBOX_TOKEN;
  if (ruta === '/mapbox/estado') return json({ mapbox: !!tok }, 200, cors);
  if (!tok) return json({ error: 'falta el secreto MAPBOX_TOKEN' }, 503, cors);
  if (req.method !== 'GET') return json({ error: 'solo GET' }, 405, cors);

  // Mosaico de tráfico: /mapbox/trafico/Z/X/Y
  const m = ruta.match(/^\/mapbox\/trafico\/(\d{1,2})\/(\d{1,7})\/(\d{1,7})$/);
  if (m) {
    const clave = new Request('https://cache.local/mbtrafico/' + m[1] + '/' + m[2] + '/' + m[3]);
    const guardado = await caches.default.match(clave);
    if (guardado) return conCors(guardado, cors);
    if (!(await contar('mosaicos'))) return json({ error: 'tope diario de mosaicos' }, 429, cors);
    const r = await fetch(`${MB}/v4/mapbox.mapbox-traffic-v1/${m[1]}/${m[2]}/${m[3]}.vector.pbf?access_token=${encodeURIComponent(tok)}`);
    const res = new Response(r.body, { status: r.status, headers: { 'Content-Type': r.headers.get('Content-Type') || 'application/x-protobuf', 'Cache-Control': 'public, max-age=120' } });
    if (r.ok) ctx.waitUntil(caches.default.put(clave, res.clone()));
    return conCors(res, cors);
  }

  // Ruta: /mapbox/ruta?c=lon,lat;lon,lat&modo=auto
  if (ruta === '/mapbox/ruta') {
    const q = new URL(req.url).searchParams;
    const c = q.get('c') || '', perfil = PERFIL[q.get('modo') || 'auto'];
    if (!perfil || !/^-?\d{1,3}\.\d+,-?\d{1,2}\.\d+(;-?\d{1,3}\.\d+,-?\d{1,2}\.\d+){1,24}$/.test(c)) return json({ error: 'coordenadas no válidas' }, 400, cors);
    if (!(await contar('rutas'))) return json({ error: 'tope diario de rutas' }, 429, cors);
    const u = `${MB}/directions/v5/mapbox/${perfil}/${c}?geometries=geojson&overview=full&steps=true&language=es&annotations=congestion&alternatives=true&access_token=${encodeURIComponent(tok)}`;
    const r = await fetch(u);
    return new Response(r.body, { status: r.status, headers: { ...cors, 'Content-Type': 'application/json; charset=utf-8' } });
  }
  return json({ error: 'no existe' }, 404, cors);
}
