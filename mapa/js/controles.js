/* Botones laterales (ubicación, 3D, brújula) y el nombre de la zona estilo juego */
import { app } from './estado.js';
import { $, toast, fly, km, pname, PT, enArea, reduce } from './util.js';

/* ---------- Nombre de zona: aparece grande al cambiar de barrio ---------- */
let zoneKey = '', zoneT = 0, zq = 0;
export function updateZone(force) {
  const map = app.map, c = map.getCenter();
  let best = null, bd = 3.2, city = null, cd = 14;   // km máximos para tomar barrio y ciudad
  for (const f of map.querySourceFeatures('omt', {sourceLayer:'place'})) {
    const p = f.properties, g = f.geometry;
    if (!g || g.type !== 'Point' || !p.name) continue;
    const d = km(c.lng, c.lat, g.coordinates[0], g.coordinates[1]);
    if (['suburb', 'neighbourhood', 'quarter'].includes(p['class'])) { if (d < bd) { bd = d; best = p; } }
    else if (['city', 'town', 'village'].includes(p['class'])) { if (d < cd) { cd = d; city = p; } }
  }
  const a = best ? pname(best) : city ? pname(city) : 'Gran Asunción';
  const b = best && city && pname(city) !== a ? pname(city) : 'Paraguay';
  const key = a + '|' + b; if (key === zoneKey && !force) return; zoneKey = key;
  $('#zone-a').textContent = a; $('#zone-b').textContent = b;
  const zone = $('#zone');
  zone.classList.add('show'); clearTimeout(zoneT); zoneT = setTimeout(() => zone.classList.remove('show'), 4200);
}

export function iniciarControles() {
  const map = app.map;

  // 3D: edificios y cámara inclinada
  let is3d = true;
  $('#b-3d').onclick = () => {
    is3d = !is3d; $('#b-3d').classList.toggle('on', is3d);
    map.setLayoutProperty('bld', 'visibility', is3d ? 'visible' : 'none');
    map.easeTo({pitch:is3d ? 55 : 0, duration:reduce ? 0 : 700});
  };

  // Brújula
  const north = $('#b-north svg');
  const girar = () => { north.style.transform = `rotate(${-map.getBearing()}deg)`; };
  map.on('rotate', girar); girar();
  $('#b-north').onclick = () => map.easeTo({bearing:0, duration:reduce ? 0 : 600});

  // Mi ubicación
  $('#b-loc').onclick = () => {
    if (!navigator.geolocation) { toast('Este navegador no permite leer tu ubicación.'); return; }
    toast('Buscando tu ubicación…', 2000);
    navigator.geolocation.getCurrentPosition(pos => {
      const c = [pos.coords.longitude, pos.coords.latitude];
      map.getSource('me').setData(PT(c));
      if (!enArea(c)) { toast('Estás fuera del área del mapa (Asunción y Central).'); return; }
      fly(c, 16);
    }, () => toast('No pude acceder a tu ubicación. Dale permiso de ubicación a Chrome y volvé a tocar.', 4200), {enableHighAccuracy:true, timeout:12000, maximumAge:30000});
  };

  map.on('moveend', () => { clearTimeout(zq); zq = setTimeout(() => updateZone(false), 450); });
}
