/* =========================================================
   CAPAS DEL MAPA: qué se dibuja y en qué orden (de abajo hacia arriba).
   Los colores vienen de paletas.js (ver la lista PINTURA al final).
   Datos: esquema OpenMapTiles de OpenFreeMap.
   ========================================================= */
import { CONFIG } from './config.js';
import { GEXP } from './categorias.js';
import { EMPTY } from './util.js';

const NAME = ['coalesce', ['get', 'name:es'], ['get', 'name']];
const W = a => ['interpolate', ['exponential', 1.6], ['zoom'], ...a];      // ancho según el acercamiento
const inCls = list => ['match', ['get', 'class'], list, true, false];

// Colores fijos de la ruta GPS
const RUTA = {linea:'#ff3ea5', centro:'#ffd9ee', alternativa:'#9b8fc4'};
// Tramos de la ruta con tráfico (mismos colores que la capa de tráfico)
const TRAF = CONFIG.trafico.colores;

const CAPAS = [
  // Suelo y agua
  {id:'bg', type:'background', paint:{}},
  {id:'lc-wood', type:'fill', source:'omt', 'source-layer':'landcover', filter:inCls(['wood', 'forest']), paint:{'fill-opacity':.7}},
  {id:'lc-grass', type:'fill', source:'omt', 'source-layer':'landcover', filter:inCls(['grass', 'farmland', 'scrub', 'wetland']), paint:{'fill-opacity':.32}},
  {id:'lu-res', type:'fill', source:'omt', 'source-layer':'landuse', filter:inCls(['residential', 'suburb', 'neighbourhood', 'quarter']), paint:{'fill-opacity':.85}},
  {id:'lu-ind', type:'fill', source:'omt', 'source-layer':'landuse', filter:inCls(['commercial', 'industrial', 'retail', 'railway']), paint:{'fill-opacity':.85}},
  {id:'lu-green', type:'fill', source:'omt', 'source-layer':'landuse', filter:inCls(['cemetery', 'pitch', 'stadium', 'playground', 'park', 'garden']), paint:{'fill-opacity':.6}},
  {id:'park', type:'fill', source:'omt', 'source-layer':'park', paint:{'fill-opacity':.8}},
  {id:'water', type:'fill', source:'omt', 'source-layer':'water', paint:{}},
  {id:'water-edge', type:'line', source:'omt', 'source-layer':'water', paint:{'line-width':W([10, .6, 16, 2.2]), 'line-opacity':.6, 'line-blur':.8}},
  {id:'waterway', type:'line', source:'omt', 'source-layer':'waterway', paint:{'line-width':W([10, .8, 16, 3])}},
  {id:'aeroway', type:'fill', source:'omt', 'source-layer':'aeroway', filter:['==', ['geometry-type'], 'Polygon'], paint:{'fill-opacity':.5}},

  // Calles y rutas
  {id:'rail', type:'line', source:'omt', 'source-layer':'transportation', filter:inCls(['rail', 'transit']), paint:{'line-width':W([12, .8, 17, 2]), 'line-dasharray':[3, 2]}},
  {id:'r-minor', type:'line', source:'omt', 'source-layer':'transportation', minzoom:12, filter:inCls(['minor', 'service']), layout:{'line-cap':'round', 'line-join':'round'}, paint:{'line-width':W([12, .4, 14, 1.2, 17, 6, 19, 14]), 'line-opacity':['interpolate', ['linear'], ['zoom'], 12, .5, 14, 1]}},
  {id:'r-glow', type:'line', source:'omt', 'source-layer':'transportation', filter:inCls(['secondary', 'primary', 'trunk', 'motorway']), layout:{'line-join':'round'}, paint:{'line-width':W([8, 3, 14, 10, 18, 32]), 'line-blur':W([8, 2, 14, 7, 18, 20])}},
  {id:'r-sec', type:'line', source:'omt', 'source-layer':'transportation', filter:inCls(['secondary', 'tertiary']), layout:{'line-cap':'round', 'line-join':'round'}, paint:{'line-width':W([9, .6, 13, 1.6, 17, 9, 19, 18])}},
  {id:'r-prim', type:'line', source:'omt', 'source-layer':'transportation', filter:inCls(['primary', 'trunk']), layout:{'line-cap':'round', 'line-join':'round'}, paint:{'line-width':W([7, .8, 12, 2.2, 17, 12, 19, 24])}},
  {id:'r-hwy', type:'line', source:'omt', 'source-layer':'transportation', filter:inCls(['motorway']), layout:{'line-cap':'round', 'line-join':'round'}, paint:{'line-width':W([6, 1, 12, 2.8, 17, 14, 19, 28])}},
  {id:'bnd-dept', type:'line', source:'omt', 'source-layer':'boundary', filter:['all', ['==', ['get', 'admin_level'], 4], ['!=', ['get', 'maritime'], 1]], paint:{'line-width':W([7, 1, 14, 2.6]), 'line-dasharray':[2, 2], 'line-opacity':.8}},
  {id:'bnd-country', type:'line', source:'omt', 'source-layer':'boundary', filter:['==', ['get', 'admin_level'], 2], paint:{'line-width':W([5, 1.5, 14, 3.5]), 'line-opacity':.9}},

  // Edificios 3D
  {id:'bld', type:'fill-extrusion', source:'omt', 'source-layer':'building', minzoom:14, paint:{'fill-extrusion-height':['coalesce', ['get', 'render_height'], 6], 'fill-extrusion-base':['coalesce', ['get', 'render_min_height'], 0]}},

  // Ruta GPS (encima de los edificios, debajo de los nombres)
  {id:'route-alt', type:'line', source:'route-alt', layout:{'line-join':'round', 'line-cap':'round'}, paint:{'line-color':RUTA.alternativa, 'line-width':W([10, 3, 16, 8, 19, 16]), 'line-opacity':.75}},
  {id:'route-glow', type:'line', source:'route', layout:{'line-join':'round', 'line-cap':'round'}, paint:{'line-color':RUTA.linea, 'line-width':W([10, 8, 16, 24, 19, 44]), 'line-blur':W([10, 4, 16, 10, 19, 18]), 'line-opacity':.45}},
  {id:'route-line', type:'line', source:'route', layout:{'line-join':'round', 'line-cap':'round'}, paint:{'line-color':RUTA.linea, 'line-width':W([10, 3.5, 16, 9, 19, 18])}},
  {id:'route-traf', type:'line', source:'route-traf', layout:{'line-join':'round', 'line-cap':'round'}, paint:{'line-color':['match', ['get', 'c'], 'severe', TRAF.parado, 'heavy', TRAF.lento, TRAF.normal], 'line-width':W([10, 3.5, 16, 9, 19, 18])}},
  {id:'route-core', type:'line', source:'route', layout:{'line-join':'round', 'line-cap':'round'}, paint:{'line-color':RUTA.centro, 'line-width':W([10, 1, 16, 2.6, 19, 5])}},

  // Nombres e íconos (los de más abajo en la lista tienen prioridad)
  {id:'l-water', type:'symbol', source:'omt', 'source-layer':'water_name', layout:{'text-field':NAME, 'text-font':['Noto Sans Italic'], 'text-size':13, 'text-max-width':8}, paint:{'text-halo-width':1.2}},
  {id:'l-road', type:'symbol', source:'omt', 'source-layer':'transportation_name', minzoom:14, layout:{'symbol-placement':'line', 'text-field':NAME, 'text-font':['Noto Sans Regular'], 'text-size':['interpolate', ['linear'], ['zoom'], 14, 10.5, 18, 14], 'text-max-angle':30}, paint:{'text-halo-width':1.6}},
  {id:'poi', type:'symbol', source:'omt', 'source-layer':'poi', minzoom:13, filter:['has', 'name'], layout:{'icon-image':['concat', 'b-', GEXP], 'icon-size':['interpolate', ['linear'], ['zoom'], 13, .55, 15, .8, 18, 1], 'icon-padding':2, 'symbol-sort-key':['coalesce', ['get', 'rank'], 99], 'text-field':['step', ['zoom'], '', 15.5, NAME], 'text-font':['Noto Sans Bold'], 'text-size':11.5, 'text-offset':[0, 1.3], 'text-anchor':'top', 'text-optional':true, 'text-max-width':9}, paint:{'text-halo-width':1.6}},
  {id:'l-suburb', type:'symbol', source:'omt', 'source-layer':'place', minzoom:11.5, filter:inCls(['suburb', 'neighbourhood', 'quarter']), layout:{'text-field':NAME, 'text-font':['Noto Sans Bold'], 'text-size':['interpolate', ['linear'], ['zoom'], 12, 11, 16, 14], 'text-transform':'uppercase', 'text-letter-spacing':.1, 'text-max-width':8}, paint:{'text-halo-width':1.6, 'text-opacity':.8}},
  {id:'l-city', type:'symbol', source:'omt', 'source-layer':'place', filter:inCls(['city', 'town', 'village']), layout:{'text-field':NAME, 'text-font':['Noto Sans Bold'], 'text-size':['interpolate', ['linear'], ['zoom'], 8, ['match', ['get', 'class'], 'city', 15, 'town', 12, 10], 14, ['match', ['get', 'class'], 'city', 24, 'town', 19, 15]], 'text-transform':'uppercase', 'text-letter-spacing':.12, 'text-max-width':8}, paint:{'text-halo-width':2.2}},

  // Marcas propias: guardados, destino, lugar elegido y tu ubicación
  {id:'fav', type:'symbol', source:'fav', layout:{'icon-image':'b-fav', 'icon-size':.8, 'icon-allow-overlap':true}},
  {id:'dest', type:'symbol', source:'dest', layout:{'icon-image':'b-dest', 'icon-size':1, 'icon-allow-overlap':true, 'icon-ignore-placement':true}},
  {id:'sel', type:'circle', source:'sel', paint:{'circle-radius':24, 'circle-color':'rgba(255,62,165,.15)', 'circle-stroke-color':'#ff3ea5', 'circle-stroke-width':3}},
  {id:'me-halo', type:'circle', source:'me', paint:{'circle-radius':20, 'circle-color':'#22e3ff', 'circle-opacity':.22}},
  {id:'me', type:'circle', source:'me', paint:{'circle-radius':7.5, 'circle-color':'#22e3ff', 'circle-stroke-color':'#ffffff', 'circle-stroke-width':2.6}}
];

/* Qué color de la paleta pinta cada capa: [capa, propiedad, color de paletas.js] */
export const PINTURA = [
  ['bg', 'background-color', 'land'], ['lc-wood', 'fill-color', 'wood'], ['lc-grass', 'fill-color', 'park'],
  ['lu-res', 'fill-color', 'res'], ['lu-ind', 'fill-color', 'ind'], ['lu-green', 'fill-color', 'park'], ['park', 'fill-color', 'park'],
  ['water', 'fill-color', 'water'], ['water-edge', 'line-color', 'waterEdge'], ['waterway', 'line-color', 'water'], ['aeroway', 'fill-color', 'minor'],
  ['rail', 'line-color', 'rail'], ['r-minor', 'line-color', 'minor'], ['r-glow', 'line-color', 'glow'], ['r-glow', 'line-opacity', 'glowOp'],
  ['r-sec', 'line-color', 'main'], ['r-prim', 'line-color', 'major'], ['r-hwy', 'line-color', 'hwy'],
  ['bnd-dept', 'line-color', 'bnd'], ['bnd-country', 'line-color', 'bnd'],
  ['bld', 'fill-extrusion-color', 'bld'], ['bld', 'fill-extrusion-opacity', 'bldOp'],
  ['l-water', 'text-color', 'label'], ['l-water', 'text-halo-color', 'water'], ['l-road', 'text-color', 'label'], ['l-road', 'text-halo-color', 'halo'],
  ['poi', 'text-color', 'label'], ['poi', 'text-halo-color', 'halo'], ['l-suburb', 'text-color', 'label'], ['l-suburb', 'text-halo-color', 'halo'],
  ['l-city', 'text-color', 'city'], ['l-city', 'text-halo-color', 'halo']
];

// Arma el estilo completo con los colores de una paleta
export function crearEstilo(paleta) {
  const layers = CAPAS.map(l => Object.assign({}, l, {paint:Object.assign({}, l.paint)}));
  const porId = {}; layers.forEach(l => porId[l.id] = l);
  PINTURA.forEach(([id, prop, key]) => { porId[id].paint[prop] = paleta[key]; });
  return {
    version: 8,
    glyphs: 'ofm://' + CONFIG.servicios.letras,
    sources: {
      omt: {type:'vector', url:'ofm://' + CONFIG.servicios.mapa},
      sel: {type:'geojson', data:EMPTY}, me: {type:'geojson', data:EMPTY}, fav: {type:'geojson', data:EMPTY},
      route: {type:'geojson', data:EMPTY}, dest: {type:'geojson', data:EMPTY},
      'route-alt': {type:'geojson', data:EMPTY}, 'route-traf': {type:'geojson', data:EMPTY}
    },
    transition: {duration:1400, delay:0},
    layers
  };
}
