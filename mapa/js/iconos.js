/* Íconos redondos estilo "blip" de juego, dibujados con código.
   Para un dibujo nuevo: agregá un "case" en glyph() y usá su nombre
   en el campo g de la categoría (categorias.js). Lienzo de 64×64. */
import { grupo } from './categorias.js';

function glyph(x, k, fg, bg) {
  x.fillStyle = fg; x.strokeStyle = fg; x.lineWidth = 3.4; x.lineCap = 'round'; x.lineJoin = 'round';
  const P = () => x.beginPath();
  switch (k) {
    case 'food': P(); x.moveTo(25,19); x.lineTo(25,45); x.moveTo(21,19); x.lineTo(21,27); x.moveTo(29,19); x.lineTo(29,27); x.stroke(); P(); x.moveTo(21,27); x.quadraticCurveTo(25,32,29,27); x.stroke(); P(); x.moveTo(39,19); x.quadraticCurveTo(46,26,39,34); x.closePath(); x.fill(); P(); x.moveTo(39,20); x.lineTo(39,45); x.stroke(); break;
    case 'cup': P(); x.moveTo(19,25); x.lineTo(39,25); x.lineTo(37,40); x.quadraticCurveTo(36,44,32,44); x.lineTo(26,44); x.quadraticCurveTo(22,44,21,40); x.closePath(); x.fill(); P(); x.arc(40,32,5,-Math.PI/2,Math.PI/2); x.stroke(); P(); x.moveTo(26,15); x.quadraticCurveTo(23,18,26,21); x.moveTo(32,15); x.quadraticCurveTo(29,18,32,21); x.stroke(); break;
    case 'glass': P(); x.moveTo(19,20); x.lineTo(45,20); x.lineTo(32,34); x.closePath(); x.fill(); P(); x.moveTo(32,33); x.lineTo(32,44); x.moveTo(25,45); x.lineTo(39,45); x.stroke(); break;
    case 'bed': x.fillRect(17,31,30,8); P(); x.moveTo(17,22); x.lineTo(17,45); x.moveTo(47,39); x.lineTo(47,45); x.stroke(); P(); x.arc(24,27,3.6,0,7); x.fill(); x.fillRect(29,25,17,6); break;
    case 'cart': P(); x.moveTo(16,21); x.lineTo(21,21); x.lineTo(25,36); x.lineTo(42,36); x.lineTo(46,25); x.lineTo(22,25); x.stroke(); P(); x.arc(27,42,2.8,0,7); x.arc(40,42,2.8,0,7); x.fill(); break;
    case 'bag': P(); x.moveTo(21,27); x.lineTo(43,27); x.lineTo(45,46); x.lineTo(19,46); x.closePath(); x.fill(); P(); x.arc(32,27,6.5,Math.PI,0); x.stroke(); break;
    case 'cross': x.fillRect(27.5,17,9,30); x.fillRect(17,27.5,30,9); break;
    case 'pill': x.save(); x.translate(32,32); x.rotate(-Math.PI/4); P(); x.moveTo(-6,-13); x.lineTo(6,-13); x.arc(0,-13,6,0,Math.PI,true); x.lineTo(-6,13); x.arc(0,13,6,Math.PI,0,true); x.closePath(); x.lineWidth = 2.6; x.stroke(); P(); x.moveTo(-6,0); x.lineTo(6,0); x.lineTo(6,13); x.arc(0,13,6,0,Math.PI); x.closePath(); x.fill(); x.restore(); break;
    case 'money': x.font = 'bold 32px system-ui, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('$', 32, 33); break;
    case 'fuel': x.fillRect(20,19,15,27); x.fillStyle = bg; x.fillRect(23,22,9,7); x.fillStyle = fg; P(); x.moveTo(35,25); x.lineTo(41,29); x.lineTo(41,40); x.quadraticCurveTo(41,44,44,42); x.lineTo(44,28); x.stroke(); break;
    case 'cap': P(); x.moveTo(32,19); x.lineTo(47,26); x.lineTo(32,33); x.lineTo(17,26); x.closePath(); x.fill(); P(); x.moveTo(23,30); x.lineTo(23,37); x.quadraticCurveTo(32,43,41,37); x.lineTo(41,30); x.lineTo(32,35); x.closePath(); x.fill(); P(); x.moveTo(45,27); x.lineTo(45,36); x.stroke(); break;
    case 'tree': P(); x.arc(32,27,11,0,7); x.fill(); x.fillRect(29.5,34,5,12); break;
    case 'star': P(); for (let i = 0; i < 10; i++) { const r = i % 2 ? 6 : 14, a = -Math.PI/2 + i*Math.PI/5; x.lineTo(32 + r*Math.cos(a), 33 + r*Math.sin(a)); } x.closePath(); x.fill(); break;
    case 'church': x.fillRect(29.5,15,5,32); x.fillRect(22,22,20,5); break;
    case 'bus': P(); x.roundRect ? x.roundRect(20,17,24,26,4) : x.rect(20,17,24,26); x.fill(); x.fillStyle = bg; x.fillRect(23,21,18,9); x.fillRect(23,36,4,3); x.fillRect(37,36,4,3); x.fillStyle = fg; x.fillRect(22,43,5,4); x.fillRect(37,43,5,4); break;
    case 'ball': P(); x.arc(32,32,12,0,7); x.lineWidth = 3; x.stroke(); P(); x.moveTo(20,32); x.lineTo(44,32); x.moveTo(32,20); x.quadraticCurveTo(24,32,32,44); x.moveTo(32,20); x.quadraticCurveTo(40,32,32,44); x.lineWidth = 2.4; x.stroke(); break;
    case 'info': P(); x.arc(32,21,3.6,0,7); x.fill(); x.fillRect(29,27,6,17); break;
    case 'flag': x.fillRect(22,16,4,31); P(); x.moveTo(26,17); x.lineTo(45,17); x.lineTo(40,24); x.lineTo(45,31); x.lineTo(26,31); x.closePath(); x.fill(); break;
    default: P(); x.arc(32,32,6,0,7); x.fill();
  }
}

const CACHE = {};
export function iconCanvas(id) {
  if (CACHE[id]) return CACHE[id];
  const gr = grupo(id), c = document.createElement('canvas');
  c.width = c.height = 64;
  const x = c.getContext('2d'), fg = gr.fg || '#ffffff';
  const ring = gr.bg === '#ffffff' || gr.bg === '#e2e8f0' ? '#1a0628' : '#ffffff';   // borde oscuro en íconos claros
  x.fillStyle = 'rgba(0,0,0,.35)'; x.beginPath(); x.ellipse(32,58,13,3.5,0,0,7); x.fill();   // sombra
  x.beginPath(); x.arc(32,31,26,0,7); x.fillStyle = ring; x.fill();
  x.beginPath(); x.arc(32,31,22.5,0,7); x.fillStyle = gr.bg; x.fill();
  x.save(); x.translate(0,-1); glyph(x, gr.g, fg, gr.bg); x.restore();
  return CACHE[id] = c;
}
export const iconURL = id => iconCanvas(id).toDataURL();

// Cuando el mapa pide un ícono "b-<id>", se dibuja en el momento
export function conectarIconos(map) {
  map.on('styleimagemissing', e => {
    if (!e.id.startsWith('b-')) return;
    const c = iconCanvas(e.id.slice(2));
    if (!map.hasImage(e.id)) map.addImage(e.id, c.getContext('2d').getImageData(0, 0, 64, 64), {pixelRatio:2});
  });
}
