// The coats of the street dogs, 64 x 64, one box at a time: run from the root of the repository.
import fs from 'node:fs'; import { write } from '../real-map/png_out.mjs';
const N = 64, OUT = 'src/features/animali/main/resources/assets/napuli/textures/entity/cane', hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16));
fs.mkdirSync(OUT, { recursive: true });
const BOX = { skull: [0, 0, 6, 6, 5], snout: [24, 0, 3, 3, 3], nose: [38, 0, 2, 1, 1], floppy: [46, 0, 1, 4, 3], pointed: [38, 3, 2, 3, 1], body: [0, 12, 6, 6, 13], leg: [40, 12, 2, 8, 2], tail: [40, 23, 2, 2, 7], mane: [0, 32, 8, 8, 6], curl: [30, 33, 4, 5, 4], collar: [0, 48, 7, 7, 1] };
const faces = ([u, v, w, h, d]) => ({ top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] });
function dog(id, coat) {
  const b = new Uint8Array(N * N * 4), rnd = (x, y, s = 1) => { const n = Math.sin(x * 127.1 + y * 311.7 + s * 74.7 + id.length * 13.3) * 43758.5453; return n - Math.floor(n); };
  const set = (x, y, c) => b.set([...hex(c), 255], (y * N + x) * 4), mix = (p, x, y) => p[Math.min(p.length - 1, Math.floor(rnd(x, y) * p.length))];
  for (const [name, box] of Object.entries(BOX)) for (const [face, [fx, fy, fw, fh]] of Object.entries(faces(box))) for (let j = 0; j < fh; j++) for (let i = 0; i < fw; i++) set(fx + i, fy + j, name === 'nose' ? '#1a1412' : name === 'collar' ? j % 7 === 3 ? '#8f1a15' : '#c4281f' : mix(coat({ name, face, i, j, fw, fh }), fx + i, fy + j));
  // the eyes, the mouth and the medal of the collar
  for (const x of [6, 9]) { set(x, 7, '#140e0b'); set(x, 6, mix(coat({ name: 'brow', face: 'front', i: 0, j: 0, fw: 1, fh: 1 }), x, 6)); }
  const s = faces(BOX.snout); for (let i = 0; i < 3; i++) { set(s.front[0] + i, s.front[1] + 2, '#3a2420'); set(s.right[0] + i, s.right[1] + 2, i > 0 ? '#3a2420' : '#5a3a30'); set(s.left[0] + i, s.left[1] + 2, i < 2 ? '#3a2420' : '#5a3a30'); }
  const c = faces(BOX.collar).front; set(c[0] + 3, c[1] + 6, '#ffd84d'); write(`${OUT}/${id}.png`, N, N, b);
}
const TAN = ['#b5834c', '#bd8b52', '#c69660', '#ad7a44'], CREAM = ['#e2cba3', '#ead6b1', '#dcc296'], BLACK = ['#231f1e', '#2a2624', '#1d1a19', '#312c2a'], RUST = ['#a5602c', '#b06a33', '#99572a'], WHITE = ['#efeae0', '#f6f2ea', '#e4ddd0'], GREY = ['#6d6a66', '#7a7772', '#605d5a', '#85827c'], SMOKE = ['#c9c2b4', '#d5cebf', '#bbb3a4'], CHOC = ['#5f3520', '#6b3d26', '#54301d'], SNOW = ['#fbf8f1', '#f3eee3', '#ffffff', '#ebe4d5'];
const low = b => b.name === 'leg' && ['front', 'back', 'left', 'right'].includes(b.face) && b.j > b.fh - 3, belly = b => b.name === 'body' && (b.face === 'bottom' || ['left', 'right'].includes(b.face) && b.j > 4), chest = b => b.name === 'body' && b.face === 'front';
dog('fulvo', b => b.name === 'snout' || belly(b) || chest(b) || low(b) ? CREAM : b.name === 'floppy' ? RUST : TAN);
dog('focato', b => b.name === 'snout' && b.face !== 'top' || b.name === 'brow' || low(b) || chest(b) || b.name === 'skull' && b.face === 'front' && b.j > 3 ? RUST : BLACK);
const spots = [[9, 24, 3.4], [20, 26, 2.8], [30, 27, 3], [8, 6, 0], [36, 26, 2.2]];
dog('pezzato', b => { if (b.name === 'floppy' || b.name === 'pointed') return BLACK; if (b.name === 'skull') return b.i < b.fw / 2 && b.face === 'front' && b.j < 4 || b.face === 'right' || b.face === 'top' && b.i < 3 ? BLACK : WHITE; if (b.name === 'body') { const k = { top: 7, left: 3, right: 11, bottom: 99, front: 99, back: 5 }[b.face]; return Math.hypot(b.i - k, (b.j - (b.face === 'top' ? 4 : 1)) * 1.1) < 3.4 || b.face === 'top' && Math.hypot(b.i - 2, b.j - 10) < 2.6 ? BLACK : WHITE; } return b.name === 'tail' && b.j > 3 ? BLACK : WHITE; });
dog('volpino', b => b.name === 'pointed' && b.face === 'front' && b.j === 1 ? ['#e6b9a6'] : SNOW);
dog('bassotto', b => b.name === 'snout' && b.face !== 'top' || b.name === 'brow' || low(b) || chest(b) ? RUST : CHOC);
dog('lupo', b => b.name === 'snout' && b.face !== 'top' || belly(b) || chest(b) || low(b) || b.name === 'skull' && b.face === 'front' && b.j > 2 ? SMOKE : b.name === 'body' && b.face === 'top' || b.name === 'pointed' ? ['#4b4845', '#565350', '#413e3b'] : GREY);
console.log(fs.readdirSync(OUT).join(' '));
