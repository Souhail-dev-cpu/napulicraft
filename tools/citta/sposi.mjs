// The clothes of the wedding: the brides (the five girls repainted in white, 128 x 128) and the suit and dress a player wears over his own skin (64 x 64). Run from the root of the repository.
import fs from 'node:fs'; import { read, write } from '../real-map/png_out.mjs';
const SRC = 'src/features/residents/main/resources/assets/napuli/textures/entity/', OUT = 'src/features/matrimonio/main/resources/assets/napuli/textures/entity/nozze/'; fs.mkdirSync(OUT, { recursive: true });
const hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16)), rnd = (x, y, s = 1) => { const n = Math.sin(x * 127.1 + y * 311.7 + s * 74.7) * 43758.5453; return n - Math.floor(n); };
const faces = (u, v, w, h, d) => ({ top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] });
// folds of white cloth: light in front, a little grey at the sides
const cloth = (x, y, face, folds = 3) => { const k = (face === 'front' ? 0 : face === 'back' ? -9 : -17) + (x % folds === 0 ? -14 : 0) + Math.round(rnd(x, y) * 7) - 3; return [246 + k, 243 + k, 238 + k].map(v => Math.max(0, Math.min(255, v))); };
for (const who of ['teresa', 'lucia', 'carmela', 'giusy', 'sofia']) {
  const { data, w } = read(SRC + who + '.png'), b = Uint8Array.from(data), set = (x, y, c) => b.set([...c, 255], (y * w + x) * 4), skin = (() => { const l = []; for (let y = 11; y < 16; y++) for (let x = 8; x < 16; x++) l.push([...b.slice((y * w + x) * 4, (y * w + x) * 4 + 3)]); const n = {}; for (const c of l) n[c] = (n[c] || 0) + 1; return l.sort((p, q) => n[q] - n[p])[0]; })();
  const box = (f, how) => { for (const [n, [x, y, fw, fh]] of Object.entries(f)) for (let j = 0; j < fh; j++) for (let i = 0; i < fw; i++) { const c = how(n, i, j, fw, fh); if (c) set(x + i, y + j, c); } };
  const dark = skin.map(v => v * .9 | 0), lace = (i, j) => (i + j) % 2 ? [255, 253, 247] : [226, 219, 208];
  // the bodice: bare shoulders, a heart neckline, lace and a satin belt
  box(faces(16, 16, 8, 12, 4), (n, i, j, fw) => n === 'top' ? skin : n === 'bottom' ? [236, 233, 228] : j < (n === 'front' ? (i === 3 || i === 4 ? 4 : i === 2 || i === 5 ? 3 : 2) : n === 'back' ? 4 : 2) ? (j === 0 ? skin : rnd(i, j) > .7 ? dark : skin) : j < (n === 'front' ? 5 : 5) ? lace(i, j) : j === 9 ? [214, 190, 142] : j === 10 ? [196, 170, 120] : cloth(i, j, n, 4));
  // the sleeves are bare arms with gloves of lace to the elbow
  box(faces(40, 16, 4, 12, 4), (n, i, j) => n === 'top' ? skin : n === 'bottom' ? [240, 236, 230] : j < 6 ? (rnd(i, j, 3) > .75 ? dark : skin) : j === 6 ? lace(i, j) : [240 - (i % 2) * 8, 237 - (i % 2) * 8, 230 - (i % 2) * 8]);
  box(faces(0, 16, 4, 12, 4), (n, i, j) => n === 'bottom' || j > 9 ? [238, 232, 222] : [232, 228, 222]);
  // the gown: two tiers, lace at the hem; the veil: a comb of flowers and a sheet down the back
  box(faces(40, 104, 10, 5, 6), (n, i, j) => cloth(i, j, n, 3)); box(faces(0, 104, 11, 9, 7), (n, i, j, fw, fh) => n === 'top' || n === 'bottom' ? [232, 228, 222] : j > fh - 2 ? lace(i, j) : j === fh - 3 ? [224, 219, 210] : cloth(i, j, n, 3));
  box(faces(80, 104, 10, 18, 1), (n, i, j) => j > 15 ? lace(i, j) : [250 - (i % 3 ? 0 : 12), 249 - (i % 3 ? 0 : 12), 247 - (i % 3 ? 0 : 10)]); box(faces(36, 90, 10, 1, 7), (n, i, j) => n === 'top' ? [250 - (i % 3 ? 0 : 10), 249 - (i % 3 ? 0 : 10), 246 - (i % 3 ? 0 : 10)] : n === 'front' ? (i % 3 === 1 ? [232, 150, 160] : i % 3 ? [255, 250, 244] : [120, 158, 98]) : [240, 238, 234]);
  write(OUT + 'sposa_' + who + '.png', w, w, b);
}
for (const slim of [false, true]) for (const white of [false, true]) {
  const N = 64, b = new Uint8Array(N * N * 4), set = (x, y, c) => b.set([...(typeof c === 'string' ? hex(c) : c), 255], (y * N + x) * 4), arm = slim ? 3 : 4;
  const box = (f, how) => { for (const [n, [x, y, fw, fh]] of Object.entries(f)) for (let j = 0; j < fh; j++) for (let i = 0; i < fw; i++) { const c = how(n, i, j, fw, fh); if (c) set(x + i, y + j, c); } };
  const wool = (i, j, n) => { const k = Math.round(rnd(i, j, 5) * 5) + (n === 'front' ? 4 : n === 'back' ? 0 : -3); return [27 + k, 30 + k, 40 + k]; };
  const coat = (n, i, j, fw) => { if (n === 'top') return wool(i, j, n); if (n === 'bottom') return [18, 19, 26]; if (n !== 'front') return wool(i, j, n); const half = Math.max(0, 2.6 - j * .3), d = Math.abs(i - 3.5);
    if (j === 0 && d < 2) return d < 1 ? '#0c0d12' : '#e9e7e0'; if (j === 1 && d < 2) return d < 1 ? '#1c1d25' : '#f4f2ec'; if (d < half) return j % 3 === 2 && i === 3 ? '#1b1c22' : '#f4f2ec'; if (d < half + 1) return '#0e0f15'; if (j === 3 && i === 6) return '#c9333f'; if (j === 4 && i === 6) return '#4f8a44'; if (j === 8 && i === 4) return '#0b0c10'; return wool(i, j, n); };
  const dress = (n, i, j) => n === 'top' ? null : n === 'bottom' ? [236, 233, 228] : j < 3 ? null : j === 3 ? ((i + j) % 2 ? [255, 253, 247] : [226, 219, 208]) : j === 9 ? [214, 190, 142] : cloth(i, j, n, 4);
  for (const v of [16, 32]) box(faces(16, v, 8, 12, 4), white ? dress : coat); // the coat and the layer above it
  for (const [u, v] of [[40, 16], [40, 32], [32, 48], [48, 48]]) box(faces(u, v, arm, 12, 4), (n, i, j) => white ? n === 'top' || j < 6 && n !== 'bottom' ? null : j === 6 ? [226, 219, 208] : [242 - (i % 2) * 8, 239 - (i % 2) * 8, 232 - (i % 2) * 8] : n === 'bottom' ? null : j < 9 ? wool(i, j, n) : j === 9 ? '#f1efe8' : null);
  for (const [u, v] of [[0, 16], [0, 32], [16, 48], [0, 48]]) box(faces(u, v, 4, 12, 4), (n, i, j) => white ? n === 'bottom' ? [230, 226, 218] : j > 10 ? [226, 219, 208] : cloth(i, j, n, 3) : n === 'bottom' || j > 9 ? [12 + (j === 10 ? 14 : 0), 12 + (j === 10 ? 14 : 0), 14 + (j === 10 ? 14 : 0)] : wool(i, j, n));
  write(OUT + 'abito_' + (white ? 'bianco' : 'scuro') + (slim ? '_sottile' : '') + '.png', N, N, b);
}
