/* Pasa el diseño del mapa web a la app: estilo, paletas, categorías e íconos.
   Se corre después de cambiar mapa/js/estilo.js, paletas.js, categorias.js o iconos.js:
     node android/herramientas/exportar.cjs
   Necesita Playwright con Chromium. */
const { chromium } = require('playwright');
const http = require('http'), fs = require('fs'), path = require('path');

const RAIZ = path.resolve(__dirname, '../..');
const SALIDA = path.join(RAIZ, 'android/app/src/main/assets');
const TIPOS = { '.js': 'text/javascript', '.html': 'text/html' };

const servidor = http.createServer((req, res) => {
  const archivo = path.join(RAIZ, decodeURIComponent(req.url.split('?')[0]));
  if (req.url === '/vacia.html') { res.setHeader('Content-Type', 'text/html'); return res.end('<!doctype html><body>'); }
  if (!archivo.startsWith(RAIZ + path.sep) || !fs.existsSync(archivo)) { res.statusCode = 404; return res.end(); }
  res.setHeader('Content-Type', TIPOS[path.extname(archivo)] || 'application/octet-stream');
  res.end(fs.readFileSync(archivo));
});

servidor.listen(0, '127.0.0.1', async () => {
  const base = `http://127.0.0.1:${servidor.address().port}`;
  const nav = await chromium.launch();
  try {
    const pag = await nav.newPage();
    await pag.goto(base + '/vacia.html');
    const d = await pag.evaluate(async () => {
      const { crearEstilo, PINTURA } = await import('/mapa/js/estilo.js');
      const { PALETAS, CLIMAS } = await import('/mapa/js/paletas.js');
      const { CATEGORIAS, TIPOS, GEXP, groupOf } = await import('/mapa/js/categorias.js');
      const { iconURL } = await import('/mapa/js/iconos.js');
      const estilo = JSON.parse(JSON.stringify(crearEstilo(PALETAS.night)).replaceAll('ofm://', 'https://'));
      const iconos = {};
      for (const id of [...CATEGORIAS.map(c => c.id), 'otros', 'fav', 'dest']) iconos[id] = iconURL(id).split(',')[1];
      const clases = Object.fromEntries(CATEGORIAS.flatMap(c => c.c.split(' ')).map(w => [w, groupOf(w)]));
      const categorias = { categorias: CATEGORIAS.map(c => ({ id: c.id, nombre: c.n })), clases, tipos: TIPOS, regla: GEXP };
      return { categorias, estilo, colores: { paletas: PALETAS, climas: CLIMAS, pintura: PINTURA }, iconos };
    });
    fs.mkdirSync(path.join(SALIDA, 'iconos'), { recursive: true });
    fs.writeFileSync(path.join(SALIDA, 'estilo.json'), JSON.stringify(d.estilo, null, 1) + '\n');
    fs.writeFileSync(path.join(SALIDA, 'colores.json'), JSON.stringify(d.colores, null, 1) + '\n');
    fs.writeFileSync(path.join(SALIDA, 'categorias.json'), JSON.stringify(d.categorias, null, 1) + '\n');
    for (const [id, b64] of Object.entries(d.iconos)) fs.writeFileSync(path.join(SALIDA, 'iconos', id + '.png'), Buffer.from(b64, 'base64'));
    console.log(`${d.estilo.layers.length} capas, ${Object.keys(d.iconos).length} íconos`);
  } finally { await nav.close(); servidor.close(); }
});
