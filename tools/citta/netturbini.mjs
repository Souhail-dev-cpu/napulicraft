// The orange clothes of the street sweepers, over two faces of the roster; the hat follows from the number of the look (look % 24, NapoliResidentModel). Run from the root of the repository.
import fs from 'node:fs'; import { read, write } from '../real-map/png_out.mjs';
const ROSTER = 'src/features/residents/main/resources/assets/napuli/textures/entity/roster/', OUT = 'src/features/rifiuti/main/resources/assets/napuli/textures/entity/rifiuti/'; fs.mkdirSync(OUT, { recursive: true });
const rnd = (x, y) => { const n = Math.sin(x * 127.1 + y * 311.7) * 43758.5453; return n - Math.floor(n); };
const faces = (u, v, w, h, d) => ({ top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] });
const LOOKS = [34, 60]; LOOKS.forEach((look, k) => {
  const { data, w } = read(ROSTER + look + '.png'), b = Uint8Array.from(data), set = (x, y, c) => b.set([...c, 255], (y * w + x) * 4);
  const box = (f, how) => { for (const [n, [x, y, fw, fh]] of Object.entries(f)) for (let j = 0; j < fh; j++) for (let i = 0; i < fw; i++) { const c = how(n, i, j, fw, fh); if (c) set(x + i, y + j, c); } };
  const cloth = (r, g, l, n, i, j) => { const s = (n === 'front' ? 1 : n === 'back' ? .94 : .87) * (.95 + rnd(i + k * 9, j) * .08); return [r * s | 0, g * s | 0, l * s | 0]; }, band = (n, i) => cloth(214, 220, 214, n, i, 3);
  box(faces(16, 16, 8, 12, 4), (n, i, j) => n === 'bottom' ? [30, 74, 52] : n === 'top' ? cloth(238, 112, 28, n, i, j) : n === 'front' && j < 2 && (i === 3 || i === 4) ? [226, 222, 210] : (n === 'front' || n === 'back') && (i === 1 || i === 6) && j < 6 ? band(n, i) : j === 6 || j === 9 ? band(n, i) : n === 'front' && i === 4 && j > 1 ? [168, 72, 16] : j > 10 ? [44, 44, 46] : cloth(238, 112, 28, n, i, j));
  box(faces(40, 16, 4, 12, 4), (n, i, j) => n === 'bottom' ? [58, 60, 62] : j > 9 ? [66, 68, 70] : j === 5 ? band(n, i) : cloth(238, 112, 28, n, i, j)); // the hands wear work gloves
  box(faces(0, 16, 4, 12, 4), (n, i, j) => n === 'bottom' || j > 9 ? [34, 32, 32] : j === 6 ? band(n, i) : cloth(34, 84, 58, n, i, j)); write(OUT + 'netturbino_' + k + '.png', w, w, b);
});
