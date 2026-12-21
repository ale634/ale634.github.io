/* Barra de categorías de abajo: filtra qué lugares se ven en el mapa */
import { app } from './estado.js';
import { $, esc, store, toast } from './util.js';
import { CATEGORIAS, GEXP, grupo, esCategoria } from './categorias.js';
import { iconURL } from './iconos.js';

let cat = 'all';
export const categoriaActual = () => cat;

function setCat(c) {
  const map = app.map, chips = $('#chips');
  cat = esCategoria(c) ? c : 'all';
  store.set('cpy.cat', cat);
  chips.querySelectorAll('.chip').forEach(b => b.classList.toggle('on', b.dataset.c === cat));
  const f = cat === 'all' ? ['has', 'name'] : ['all', ['has', 'name'], ['==', GEXP, cat]];
  const apply = () => map.setFilter('poi', f);
  app.ready ? apply() : map.once('load', apply);
}

export function iniciarFiltros() {
  const map = app.map, chips = $('#chips');
  chips.innerHTML = `<button class="chip all" type="button" data-c="all">Todo</button>`
    + CATEGORIAS.map(g => `<button class="chip" type="button" data-c="${g.id}"><img src="${iconURL(g.id)}" alt="">${esc(g.n)}</button>`).join('');
  chips.addEventListener('click', e => {
    const b = e.target.closest('.chip'); if (!b) return;
    const c = b.dataset.c === cat ? 'all' : b.dataset.c;
    setCat(c);
    if (c !== 'all') {
      if (map.getZoom() < 14) map.easeTo({zoom:14.5});
      toast(grupo(c).n + ': tocá un ícono o abrí la lista', 2200);
    }
  });
  setCat(store.get('cpy.cat', 'all'));
  if (cat !== 'all') { const on = chips.querySelector('.on'); if (on) on.scrollIntoView({inline:'center', block:'nearest'}); }
}
