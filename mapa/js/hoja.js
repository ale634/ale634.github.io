/* Hoja inferior: el panel que sube desde abajo con fichas, listas, ambiente y ruta.
   El botón "atrás" de Android la cierra. */
import { $, EMPTY } from './util.js';
import { app } from './estado.js';

const sheet = $('#sheet'), sc = $('#sc');
let pushed = false;

export const sheetOpen = () => sheet.classList.contains('open');
export const sheetKind = () => sheet.dataset.kind || '';

export function openSheet(html, kind) {
  sc.innerHTML = html;
  sheet.dataset.kind = kind;
  sheet.classList.add('open');
  sheet.setAttribute('aria-hidden', 'false');
  sheet.scrollTop = 0;
  if (!pushed) { try { history.pushState({sheet:1}, ''); pushed = true; } catch (e) {} }
}

export function closeSheet(fromPop) {
  sheet.classList.remove('open');
  sheet.setAttribute('aria-hidden', 'true');
  sheet.dataset.kind = '';
  if (app.ready) app.map.getSource('sel').setData(EMPTY);
  if (pushed && !fromPop) { pushed = false; try { history.back(); } catch (e) {} } else pushed = false;
}

$('#sx').onclick = () => closeSheet();
addEventListener('popstate', () => { if (sheetOpen()) closeSheet(true); });
