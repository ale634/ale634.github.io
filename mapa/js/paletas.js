/* =========================================================
   COLORES DEL MAPA SEGÚN LA HORA Y EL CLIMA
   Hay cuatro momentos del día. Entre uno y otro, los colores se
   mezclan solos. Cada color corresponde a una parte del mapa:
     land fondo · res barrios · ind comercios/industrias · park parques
     wood bosques · water agua · waterEdge borde del agua
     minor calles chicas · main avenidas · major rutas principales · hwy autopistas
     glow brillo de las avenidas (glowOp = cuánto brilla, de 0 a 1)
     rail vías de tren · bnd límites de departamento · bld edificios (bldOp opacidad)
     label nombres · halo borde de los nombres · city nombres de ciudades
     sky / horizon / fog cielo, horizonte y bruma al inclinar el mapa
   ========================================================= */
export const PALETAS = {
  night:  {land:'#170d35', res:'#1e1244', ind:'#22123f', park:'#0f3346', wood:'#0c2c39', water:'#06173d', waterEdge:'#1fd6ff', minor:'#3a2a78', main:'#ff7ad1', major:'#ff3ea5', hwy:'#ffb347', glow:'#ff3ea5', glowOp:.55, rail:'#5b4a9a', bnd:'#22e3ff', bld:'#2c1c63', bldOp:.92, label:'#f6ecff', halo:'#120a2a', city:'#ffffff', sky:'#0b0620', horizon:'#47186e', fog:'#1a0d3a'},
  dawn:   {land:'#ead6e3', res:'#e2c9dc', ind:'#dcc0cf', park:'#a5cfb2', wood:'#8dbf9f', water:'#79b8ea', waterEdge:'#fff0f6', minor:'#ffffff', main:'#ffc3cf', major:'#ff9fb4', hwy:'#ffb07a', glow:'#ffe0ec', glowOp:.12, rail:'#b9a1b6', bnd:'#b35cff', bld:'#d6bed3', bldOp:.9,  label:'#3a2848', halo:'#fff5fa', city:'#2a1838', sky:'#c9a7e8', horizon:'#ffd0b8', fog:'#efd6e6'},
  day:    {land:'#f3e7d3', res:'#eddcc4', ind:'#e9d4cb', park:'#a7d99a', wood:'#86c985', water:'#3fc8e2', waterEdge:'#17a6cb', minor:'#ffffff', main:'#ffd08a', major:'#ffa36c', hwy:'#ff6f61', glow:'#ffffff', glowOp:0,   rail:'#b9a99a', bnd:'#e0458f', bld:'#e7d3ba', bldOp:.9,  label:'#2a2236', halo:'#ffffff', city:'#1d1530', sky:'#7fd3f7', horizon:'#e8f6ff', fog:'#e9f3f7'},
  golden: {land:'#f4bf98', res:'#f0ae8c', ind:'#eaa28e', park:'#b9c07c', wood:'#9fb46f', water:'#1fb5c9', waterEdge:'#ffe2b8', minor:'#fff1e0', main:'#ffe08a', major:'#ff8a7a', hwy:'#ff4f8b', glow:'#ffd3a8', glowOp:.28, rail:'#c0857a', bnd:'#ff4f8b', bld:'#e48d7c', bldOp:.9,  label:'#3d1631', halo:'#ffe6d2', city:'#3a0f2e', sky:'#ff8f6b', horizon:'#ffd38a', fog:'#ffb48a'}
};

/* Cómo cambia cada clima los colores: k = cuánto se mezclan (0 a 1),
   c = color hacia el que se mezclan de día, n = de noche */
export const CLIMAS = {
  cloudy: {k:.3,  c:'#9aa1aa', n:'#2b2f3a'},
  rain:   {k:.45, c:'#66707c', n:'#1c2030'},
  storm:  {k:.6,  c:'#3a4050', n:'#121522'},
  fog:    {k:.5,  c:'#d3d6da', n:'#3a3e4c'}
};

/* ---------- De acá para abajo, cálculos (no hace falta tocar) ---------- */
const h2r = h => [1, 3, 5].map(i => parseInt(h.substr(i, 2), 16));
const r2h = a => '#' + a.map(v => Math.round(Math.max(0, Math.min(255, v))).toString(16).padStart(2, '0')).join('');
export const mix = (a, b, t) => { const A = h2r(a), B = h2r(b); return r2h(A.map((v, i) => v + (B[i]-v)*t)); };
export const lum = h => { const [r, g, b] = h2r(h); return (0.2126*r + 0.7152*g + 0.0722*b) / 255; };
const blend = (A, B, t) => { const o = {}; for (const k in A) o[k] = typeof A[k] === 'number' ? A[k] + (B[k]-A[k])*t : mix(A[k], B[k], t); return o; };
const ease = t => t < .5 ? 2*t*t : 1 - ((-2*t + 2)**2)/2;

// Paleta para un minuto del día, según la salida (sr) y puesta (ss) del sol en minutos
export function paletteAt(m, [sr, ss]) {
  const K = [[sr-75, 'night'], [sr, 'dawn'], [sr+100, 'day'], [ss-110, 'day'], [ss-15, 'golden'], [ss+55, 'night']];
  if (m < K[0][0]) m += 1440;
  for (let i = 0; i < K.length-1; i++) {
    if (m >= K[i][0] && m < K[i+1][0]) return blend(PALETAS[K[i][1]], PALETAS[K[i+1][1]], ease((m - K[i][0]) / (K[i+1][0] - K[i][0])));
  }
  return Object.assign({}, PALETAS.night);
}

// Momento del día (para los efectos de luz sobre el mapa)
export function phaseAt(m, [sr, ss]) {
  if (m < sr-35 || m > ss+35) return 'night';
  if (m < sr+60) return 'dawn';
  if (m > ss-90) return 'golden';
  return 'day';
}

// Aplica el clima a una paleta
export function weatherize(p, w) {
  const m = CLIMAS[w]; if (!m) return p;
  const night = lum(p.land) < .3, g = night ? m.n : m.c, o = Object.assign({}, p), base = night ? m.k*.55 : m.k;
  for (const k in p) {
    if (typeof p[k] !== 'string' || k === 'label' || k === 'halo' || k === 'city') continue;
    o[k] = mix(p[k], g, ['hwy', 'major', 'main', 'glow', 'waterEdge', 'bnd'].includes(k) ? base*.45 : base);
  }
  if (w === 'rain' || w === 'storm') o.glowOp = Math.min(.75, (p.glowOp || 0) + .22);   // calles mojadas brillan más
  return o;
}
