/* =========================================================
   CATEGORÍAS DE LUGARES
   Cada categoría tiene: id, nombre, color de fondo (bg), color del
   dibujo (fg, opcional), dibujo del ícono (g, ver iconos.js) y las
   clases de OpenStreetMap que entran en ella (c, separadas por espacio).
   El orden de la lista es el orden de la barra de abajo.
   ========================================================= */
export const CATEGORIAS = [
  {id:'comida',     n:'Comida',              bg:'#ff4757',             g:'food',   c:'restaurant fast_food food_court ice_cream bakery confectionery deli bbq'},
  {id:'cafe',       n:'Cafés',               bg:'#c0814f',             g:'cup',    c:'cafe coffee tea'},
  {id:'noche',      n:'Bares y noche',       bg:'#9b5cff',             g:'glass',  c:'bar pub beer biergarten nightclub music casino alcohol_shop'},
  {id:'hotel',      n:'Hoteles',             bg:'#3a7bff',             g:'bed',    c:'lodging hotel motel hostel guest_house apartment campsite camp_site'},
  {id:'super',      n:'Súper',               bg:'#19c37d',             g:'cart',   c:'grocery supermarket convenience greengrocer butcher marketplace wholesale'},
  {id:'compras',    n:'Compras',             bg:'#ff8a1f',             g:'bag',    c:'shop mall department_store clothing_store clothes shoes jewelry mobile_phone electronics computer hardware doityourself furniture florist books gift cosmetics beauty hairdresser optician sports toys stationery variety_store kiosk bag boutique garden_centre pet'},
  {id:'salud',      n:'Salud',               bg:'#ffffff', fg:'#e8203a', g:'cross',  c:'hospital clinic doctors dentist veterinary nursing_home laboratory'},
  {id:'farmacia',   n:'Farmacias',           bg:'#00bfa6',             g:'pill',   c:'pharmacy chemist'},
  {id:'banco',      n:'Bancos y cajeros',    bg:'#e6b800', fg:'#2a1f00', g:'money',  c:'bank atm bureau_de_change money_transfer payment_centre'},
  {id:'auto',       n:'Combustible y autos', bg:'#7f8ea3',             g:'fuel',   c:'fuel charging_station car car_repair car_wash car_parts tyres motorcycle'},
  {id:'edu',        n:'Educación',           bg:'#f7a1c4', fg:'#3a0f24', g:'cap',    c:'school college university kindergarten library'},
  {id:'parque',     n:'Parques y plazas',    bg:'#6ad13b', fg:'#0f2a05', g:'tree',   c:'park garden playground dog_park nature_reserve picnic_site'},
  {id:'turismo',    n:'Turismo y cultura',   bg:'#ff4fd8',             g:'star',   c:'attraction museum art_gallery gallery monument memorial castle theatre cinema arts_centre zoo viewpoint artwork ruins'},
  {id:'iglesia',    n:'Iglesias',            bg:'#b39b7a',             g:'church', c:'place_of_worship'},
  {id:'transporte', n:'Transporte',          bg:'#262636',             g:'bus',    c:'bus bus_stop bus_station railway aerialway harbor harbour ferry_terminal airport aerodrome parking bicycle bicycle_rental taxi'},
  {id:'deporte',    n:'Deportes',            bg:'#00d5ff', fg:'#002a33', g:'ball',   c:'stadium sports_centre pitch swimming swimming_pool golf golf_course fitness_centre ice_rink'},
  {id:'servicio',   n:'Servicios públicos',  bg:'#e2e8f0', fg:'#1e293b', g:'info',   c:'town_hall townhall post post_office police fire_station courthouse embassy toilets information laundry office community_centre social_facility'}
];

// Íconos especiales que no son categorías de la barra
export const OTROS = {id:'otros', n:'Otros lugares', bg:'#64748b', g:'dot'};
const ESPECIALES = [
  OTROS,
  {id:'fav',  n:'Guardado', bg:'#ffd23f', fg:'#3a2400', g:'star'},
  {id:'dest', n:'Destino',  bg:'#ff3ea5', fg:'#1a0628', g:'flag'}
];

/* Nombres en español de los tipos de lugar de OpenStreetMap.
   Si falta uno, se muestra el nombre en inglés con espacios. */
export const TIPOS = {pin:'Punto marcado en el mapa', restaurant:'Restaurante', fast_food:'Comida rápida', cafe:'Café', bar:'Bar', pub:'Pub', nightclub:'Boliche', ice_cream:'Heladería', bakery:'Panadería', supermarket:'Supermercado', convenience:'Despensa / autoservicio', pharmacy:'Farmacia', hospital:'Hospital', clinic:'Clínica', doctors:'Consultorio', dentist:'Dentista', veterinary:'Veterinaria', bank:'Banco', atm:'Cajero automático', fuel:'Estación de servicio', school:'Escuela / colegio', university:'Universidad', college:'Instituto', kindergarten:'Jardín de infantes', library:'Biblioteca', park:'Parque', playground:'Plaza de juegos', garden:'Jardín', place_of_worship:'Templo / iglesia', museum:'Museo', attraction:'Atracción', theatre:'Teatro', cinema:'Cine', hotel:'Hotel', motel:'Motel', hostel:'Hostel', guest_house:'Posada', bus_stop:'Parada de bus', bus_station:'Terminal de buses', police:'Policía', fire_station:'Bomberos', post_office:'Correo', townhall:'Municipalidad', town_hall:'Municipalidad', stadium:'Estadio', sports_centre:'Centro deportivo', pitch:'Cancha', swimming_pool:'Piscina', marketplace:'Mercado', mall:'Shopping', clothes:'Ropa', hardware:'Ferretería', car_repair:'Taller mecánico', car:'Autos', parking:'Estacionamiento', monument:'Monumento', memorial:'Memorial', artwork:'Obra de arte', viewpoint:'Mirador', zoo:'Zoológico', information:'Información', toilets:'Baños', laundry:'Lavandería', hairdresser:'Peluquería', beauty:'Estética', mobile_phone:'Celulares', electronics:'Electrónica', butcher:'Carnicería', greengrocer:'Verdulería', alcohol_shop:'Bebidas', florist:'Florería', furniture:'Muebles', books:'Librería', optician:'Óptica', shoes:'Calzados', jewelry:'Joyería', department_store:'Tienda por departamentos', charging_station:'Carga eléctrica', bicycle:'Bicicletas', harbour:'Puerto', ferry_terminal:'Terminal de balsa', aerodrome:'Aeródromo', golf_course:'Golf', fitness_centre:'Gimnasio', shop:'Tienda', grocery:'Almacén', lodging:'Alojamiento', art_gallery:'Galería de arte', music:'Música en vivo', beer:'Cervecería', railway:'Tren', castle:'Castillo', kiosk:'Kiosco', variety_store:'Bazar', doityourself:'Ferretería', car_wash:'Lavadero', tyres:'Gomería', community_centre:'Centro comunitario', courthouse:'Juzgado'};

/* ---------- De acá para abajo, cálculos automáticos (no hace falta tocar) ---------- */
const POR_ID = {};
CATEGORIAS.concat(ESPECIALES).forEach(x => POR_ID[x.id] = x);
export const grupo = id => POR_ID[id] || OTROS;          // datos de una categoría por su id
export const esCategoria = id => CATEGORIAS.some(c => c.id === id);

const CLASE_A_GRUPO = {};
CATEGORIAS.forEach(gr => gr.c.split(' ').forEach(w => { if (!CLASE_A_GRUPO[w]) CLASE_A_GRUPO[w] = gr.id; }));
export const groupOf = (sub, cls) => CLASE_A_GRUPO[sub] || CLASE_A_GRUPO[cls] || 'otros';

// La misma regla, escrita como expresión para que el mapa la use al dibujar
const pares = () => {
  const by = {};
  Object.keys(CLASE_A_GRUPO).forEach(k => { (by[CLASE_A_GRUPO[k]] = by[CLASE_A_GRUPO[k]] || []).push(k); });
  return Object.keys(by).flatMap(g => [by[g], g]);
};
export const GEXP = ['match', ['get', 'subclass'], ...pares(), ['match', ['get', 'class'], ...pares(), 'otros']];

export const subName = (sub, cls) => TIPOS[sub] || TIPOS[cls] || (sub ? sub.replace(/_/g, ' ').replace(/^./, c => c.toUpperCase()) : 'Lugar');
