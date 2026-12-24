// Models, textures, blockstates, items and names of the furniture and building materials of the 1:1 map.
// Usage: node tools/real-map/furniture_models.mjs      (the list of blocks is RealDecor.java; the front of every model looks north)
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), R = path.join(here, '../..');
const A = path.join(R, 'src/features/world/main/resources/assets/napuli/'), OUT = A + 'textures/block/interni/';
fs.mkdirSync(OUT, { recursive: true });
const w = (f, o) => { fs.mkdirSync(path.dirname(A + f), { recursive: true }); fs.writeFileSync(A + f, JSON.stringify(o) + '\n'); };

// ------------------------------------------------------------------ textures, 32 pixels for each metre
const crcT = Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ n >>> 1 : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (const v of b) c = crcT[(c ^ v) & 255] ^ c >>> 8; return ~c >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(8 + b.length); o.writeUInt32BE(d.length, 0); b.copy(o, 4); o.writeUInt32BE(crc(b), 4 + b.length); return o; };
const rnd = (x, y, s) => { let h = Math.imul(x, 374761393) ^ Math.imul(y, 668265263) ^ Math.imul(s, 2147483589); h = Math.imul(h ^ h >>> 13, 1274126177); return ((h ^ h >>> 16) >>> 0) / 4294967296; };
const noise = (x, y, n, cx, cy, s) => { const u = x / n * cx, v = y / n * cy, i = Math.floor(u), j = Math.floor(v), f = u - i, g = v - j, q = t => t * t * (3 - 2 * t), p = (a, b) => rnd(((a % cx) + cx) % cx, ((b % cy) + cy) % cy, s), a = p(i, j) + (p(i + 1, j) - p(i, j)) * q(f), b = p(i, j + 1) + (p(i + 1, j + 1) - p(i, j + 1)) * q(f); return a + (b - a) * q(g); };
let seed = 1; const mul = (c, k) => [c[0] * k, c[1] * k, c[2] * k];
function make(name, n, f) {
  seed += 7; const raw = Buffer.alloc(n * (n * 4 + 1)), s = seed;
  for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { let c = f(x, y, s); if (typeof c === 'number') c = [c, c, c]; if (!c) c = [0, 0, 0, 0]; const o = y * (n * 4 + 1) + 1 + x * 4; for (let k = 0; k < 3; k++) raw[o + k] = Math.max(0, Math.min(255, Math.round(c[k]))); raw[o + 3] = c[3] ?? 255; }
  const ih = Buffer.alloc(13); ih.writeUInt32BE(n, 0); ih.writeUInt32BE(n, 4); ih[8] = 8; ih[9] = 6;
  fs.writeFileSync(OUT + name + '.png', Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
}
const wood = c => (x, y, s) => mul(c, 1 + (noise(x, y, 32, 3, 16, s) - .5) * .22 + (rnd(x, y, s) - .5) * .05);
const plain = (c, g = .06) => (x, y, s) => mul(c, 1 + (noise(x, y, 32, 4, 4, s) - .5) * g + (rnd(x, y, s) - .5) * g);
const cloth = c => (x, y, s) => mul(c, ((x + y) % 2 ? .95 : 1.03) * (1 + (noise(x, y, 32, 4, 4, s) - .5) * .12));
for (const [k, c] of Object.entries({ noce: [98, 62, 40], rovere: [168, 126, 80], chiaro: [204, 176, 132], laccato: [226, 222, 212], scuro: [60, 42, 32] })) make(k, 32, wood(c));
for (const [k, c] of Object.entries({ bianco: [238, 236, 230], grigio: [150, 152, 154], nero: [34, 35, 38], acciaio: [186, 190, 194], ottone: [196, 158, 82], rame: [176, 104, 66], terracotta: [186, 104, 72], verde: [70, 110, 74], rosso: [170, 48, 44], blu: [52, 82, 138], giallo: [222, 184, 84], rosa: [214, 150, 152], crema: [232, 218, 188], marmo_scuro: [86, 82, 84], terra: [70, 50, 38], cartone: [186, 146, 98] })) make(k, 32, plain(c));
for (const [k, c] of Object.entries({ lenzuolo: [242, 240, 234], coperta_blu: [78, 104, 150], coperta_rossa: [160, 58, 52], coperta_verde: [92, 124, 96], coperta_sabbia: [206, 184, 146] })) make(k, 32, cloth(c));
make('marmo', 32, (x, y, s) => { const v = Math.abs(noise(x, y, 32, 3, 4, s) - .5); return mul([236, 232, 226], (v < .03 ? .84 : 1) * (1 + (rnd(x, y, s) - .5) * .03)); });
make('luce', 16, () => [255, 240, 200]);
make('schermo', 32, (x, y) => y > 27 ? [40, 60, 110] : x < 10 && y > 3 && y < 24 ? [226, 228, 232] : mul([86, 130, 190], 1 + (y / 32 - .5) * .4));
make('lavagna', 32, (x, y, s) => { const v = mul([38, 62, 52], 1 + (noise(x, y, 32, 4, 5, s) - .5) * .3); return (y === 8 && x > 4 && x < 24) || (y === 14 && x > 4 && x < 18) || (y === 20 && x > 8 && x < 27) && rnd(x, y, s) > .2 ? [214, 220, 214] : v; });
make('foglie', 32, (x, y, s) => { const a = Math.abs(((x + y * .4) % 8) - 4), r = Math.hypot((x - 15.5) / 15.5, (y - 14) / 15); return r > 1 || a > 2.6 || rnd(x, y, s) > .93 ? null : mul([62, 118, 60], .72 + (4 - a) * .1 + rnd(x >> 2, y >> 2, s) * .25); });
make('palma', 32, (x, y, s) => { const c = Math.abs(x - 15.5), d = 14 - Math.abs(y - 15.5) * .35; if (c < 1) return [96, 120, 62]; return c < d && (y + Math.floor(c * .6)) % 4 < 2 ? mul([70, 128, 66], .75 + c / 30 + rnd(x, y, s) * .15) : null; });
make('fiori', 32, (x, y, s) => { const g = rnd(x >> 1, y >> 1, s); if (y > 18) return rnd(x, y >> 2, s) > .55 ? [66, 112, 58] : null; if (g < .28) return null; return [[216, 70, 80], [236, 196, 80], [232, 226, 232], [196, 110, 180]][Math.floor(rnd(x >> 2, y >> 2, s + 1) * 4)]; });
make('tappeto_rosso', 32, (x, y, s) => { const m = Math.min(x % 16, y % 16), d = Math.abs(x % 16 - 7.5) + Math.abs(y % 16 - 7.5); return mul(d < 3 ? [214, 180, 112] : d < 5 ? [44, 52, 84] : m < 1 ? [98, 28, 32] : [142, 40, 42], (x + y) % 2 ? .94 : 1.03); });
make('tappeto_blu', 32, (x, y) => { const d = Math.abs(x % 16 - 7.5) + Math.abs(y % 16 - 7.5); return mul(d < 3 ? [222, 208, 176] : d < 5 ? [150, 66, 52] : [52, 78, 112], (x + y) % 2 ? .94 : 1.03); });
make('tappeto_lana', 32, (x, y, s) => mul([204, 192, 168], ((y >> 1) % 2 ? .95 : 1.03) * (1 + (rnd(x, y, s) - .5) * .08)));
make('listelli', 32, (x, y, s) => { const t = 1 + (rnd(0, y >> 3, s) - .5) * .24 + (noise(x, y, 32, 3, 16, s) - .5) * .18; return mul([176, 138, 92], y % 8 < 1 ? .45 : t); });
make('libri', 32, (x, y, s) => { let i = 0, a = 0; while (a <= x) { a += 2 + Math.floor(rnd(i, y >> 4, s) * 3); i++; } const c = [[132, 42, 40], [44, 66, 104], [56, 92, 62], [176, 142, 78], [86, 54, 78], [206, 196, 172], [60, 60, 64]][Math.floor(rnd(i, y >> 4, s + 1) * 7)], q = y % 16; return mul(c, a - 1 === x ? .62 : q === 4 || q === 12 ? 1.5 : 1); });
make('barattoli', 32, (x, y, s) => { const i = x >> 2, q = y % 16, c = [[186, 46, 40], [226, 190, 70], [60, 112, 66], [216, 214, 206], [52, 88, 148], [214, 120, 52]][Math.floor(rnd(i, y >> 4, s) * 6)]; return x % 4 === 3 ? mul(c, .5) : q === 0 || q === 15 ? [168, 170, 172] : q > 5 && q < 10 ? [238, 232, 218] : mul(c, x % 4 ? 1 : 1.15); });
make('scatole', 32, (x, y, s) => { const i = x >> 3, q = y % 16, c = [[232, 236, 236], [206, 228, 214], [204, 220, 238], [240, 226, 206]][Math.floor(rnd(i, y >> 4, s) * 4)], d = [[46, 128, 84], [40, 92, 160], [196, 56, 52]][Math.floor(rnd(i, y >> 4, s + 1) * 3)]; return x % 8 === 7 || q === 0 ? mul(c, .7) : q > 3 && q < 7 ? d : c; });
make('piastrelle', 32, (x, y, s) => { const j = x % 16 < 1 || y % 16 < 1, d = Math.abs(x % 16 - 8) + Math.abs(y % 16 - 8); return j ? [176, 168, 154] : mul(d < 4 ? [70, 98, 140] : d > 11 ? [190, 130, 70] : [230, 222, 204], 1 + (rnd(x >> 4, y >> 4, s) - .5) * .08); });
make('parquet', 64, (x, y, s) => { const r = y >> 3, o = (x + (r % 3) * 21) % 64, i = Math.floor(o / 32), t = 1 + (rnd(i, r, s) - .5) * .3 + (noise(x, y, 64, 4, 32, s) - .5) * .18; return mul([162, 116, 72], y % 8 < 1 || o % 32 < 1 ? .62 : t); });
make('parquet_scuro', 64, (x, y, s) => { const r = y >> 3, o = (x + (r % 2) * 16) % 64, i = Math.floor(o / 32), t = 1 + (rnd(i, r, s) - .5) * .3 + (noise(x, y, 64, 4, 32, s) - .5) * .18; return mul([112, 74, 48], y % 8 < 1 || o % 32 < 1 ? .6 : t); });
make('graniglia', 64, (x, y, s) => { const j = x % 32 < 1 || y % 32 < 1, g = rnd(x >> 1, y >> 1, s); return mul(g > .86 ? [120, 70, 60] : g > .72 ? [92, 92, 90] : [206, 196, 180], j ? .8 : 1 + (rnd(x, y, s) - .5) * .06); });
make('cementine', 64, (x, y, s) => { const u = x % 32, v = y % 32, d = Math.hypot(u - 15.5, v - 15.5), e = Math.hypot(Math.min(u, 31 - u), Math.min(v, 31 - v)), st = Math.abs(u - 15.5) * Math.abs(v - 15.5) < 14 && d < 14; return mul(u < 1 || v < 1 ? [150, 140, 126] : st ? [150, 72, 58] : e < 9 ? e > 7 ? [222, 212, 190] : [72, 92, 108] : [216, 204, 180], 1 + (rnd(x, y, s) - .5) * .06); });
make('gres', 64, (x, y, s) => mul([196, 194, 188], x % 32 < 1 || y % 32 < 1 ? .84 : 1 + (noise(x, y, 64, 8, 8, s) - .5) * .05));
make('marmo_scacchi', 64, (x, y, s) => { const d = (x >> 5) + (y >> 5) & 1, v = Math.abs(noise(x, y, 64, 6, 7, s + d) - .5) < .025 ? d ? 1.3 : .86 : 1; return mul(d ? [74, 72, 76] : [230, 226, 218], x % 32 < 1 || y % 32 < 1 ? .82 : v); });
make('scanalato', 32, (x, y, s) => 226 * [.82, .98, 1.04, 1, .9, .74, .82, .98][x % 8] * (1 + (rnd(x, y, s) - .5) * .04));
make('chiosco', 64, (x, y, s) => { const p = Math.min(x % 32, 31 - x % 32, y % 64, 63 - y % 64); return mul([48, 92, 72], (p < 1 ? .6 : p < 3 ? 1.2 : p < 4 ? .75 : 1) * (1 + (rnd(x, y, s) - .5) * .06)); });
make('bronzo', 32, (x, y, s) => mul([98, 92, 70], 1 + (noise(x, y, 32, 5, 5, s) - .5) * .4));
make('sedile_blu', 32, plain([56, 108, 178])); make('sedile_celeste', 32, plain([122, 176, 218]));
make('lamina', 64, (x, y, s) => { const r = x % 32 < 2 || y % 32 < 2; return r ? [150, 154, 158] : [196, 214, 222, 110]; });

// ------------------------------------------------------------------ models
const T = t => t.includes(':') ? t : t.startsWith('/') ? 'napuli:block/facciata/' + t.slice(1) : 'napuli:block/interni/' + t;
const M = {};                                     // id -> list of boxes [x1, y1, z1, x2, y2, z2, texture, rotation?]
const CUT = new Set(['foglie', 'palma', 'fiori', '/ringhiera_dritta', '/ringhiera_ricca', '/vetro', '/pianta']);
const uvOf = (f, a, b) => {                      // the texture runs with the block, 16 units a metre
  const [x1, y1, z1] = a, [x2, y2, z2] = b, r = (p, q) => { let s = ((p % 16) + 16) % 16; const l = Math.min(16, q - p); if (s + l > 16) s = 16 - l; return [s, s + l]; };
  const X = r(x1, x2), Y = r(16 - y2, 16 - y1), Z = r(z1, z2); return f === 'up' || f === 'down' ? [X[0], Z[0], X[1], Z[1]] : f === 'north' || f === 'south' ? [X[0], Y[0], X[1], Y[1]] : [Z[0], Y[0], Z[1], Y[1]];
};
function model(boxes) {
  const tex = {}, names = new Map();
  const elements = boxes.map(b => {
    const a = b.slice(0, 3), c = b.slice(3, 6), t = b[6]; if (!names.has(t)) { names.set(t, 't' + names.size); tex['t' + (names.size - 1)] = T(t); }
    const e = { from: a, to: c, faces: {} }, flat = a[0] === c[0] ? ['west', 'east'] : a[2] === c[2] ? ['north', 'south'] : null;
    for (const f of flat ?? ['north', 'south', 'west', 'east', 'up', 'down']) e.faces[f] = { uv: flat || b[8] ? [0, 0, 16, 16] : uvOf(f, a, c), texture: '#' + names.get(t) };
    if (b[7]) e.rotation = b[7]; if (t === 'luce') e.light_emission = 15; return e;
  });
  tex.particle = T(boxes[0][6]); return { textures: tex, elements, display: { gui: { rotation: [30, 225, 0], scale: [.6, .6, .6] }, ground: { scale: [.3, .3, .3] }, fixed: { scale: [.5, .5, .5] }, thirdperson_righthand: { rotation: [75, 45, 0], scale: [.375, .375, .375] }, firstperson_righthand: { rotation: [0, 45, 0], scale: [.4, .4, .4] } } };
}
const spin = (angle, o = [8, 8, 8], axis = 'y') => ({ origin: o, axis, angle });
const round = (r, y1, y2, t) => { const s = +(r * .4142).toFixed(2); return [0, 45].flatMap(a => [[8 - r, y1, 8 - s, 8 + r, y2, 8 + s, t, a ? spin(a) : null], [8 - s, y1, 8 - r, 8 + s, y2, 8 + r, t, a ? spin(a) : null]]); };
const legs = (t, y, i = 1, s = 1.5) => [[i, 0, i, i + s, y, i + s, t], [16 - i - s, 0, i, 16 - i, y, i + s, t], [i, 0, 16 - i - s, i + s, y, 16 - i, t], [16 - i - s, 0, 16 - i - s, 16 - i, y, 16 - i, t]];
const shelf = (t, goods, back = t) => [[0, 0, 15, 16, 16, 16, back], [0, 0, 4, 1, 16, 15, t], [15, 0, 4, 16, 16, 15, t], [1, 0, 4, 15, 1, 15, t], [1, 8, 4, 15, 9, 15, t], ...goods];
const row = (y, hs, t, z = 6) => hs.map((h, i) => [1.2 + i * 13.6 / hs.length, y, z + (i % 3) * .4, 1.2 + (i + 1) * 13.6 / hs.length - .15, y + h, 14.5, t]);

M.libreria = shelf('noce', [...row(1, [6, 5.4, 6.4, 5.8], 'libri'), ...row(9, [5.6, 6.2, 5], 'libri')]);
M.armadio = [[0, 1.5, 2, 16, 16, 16, 'rovere'], [.5, 0, 3, 15.5, 1.5, 16, 'noce'], [.6, 2.4, 1.4, 7.7, 16, 2, 'rovere'], [8.3, 2.4, 1.4, 15.4, 16, 2, 'rovere'], [1.8, 4, 1.1, 6.5, 14.6, 1.4, 'chiaro'], [9.5, 4, 1.1, 14.2, 14.6, 1.4, 'chiaro'], [6.9, 13, .6, 7.3, 15.4, 1.1, 'ottone'], [8.7, 13, .6, 9.1, 15.4, 1.1, 'ottone']];
M.armadio_alto = [[0, 0, 2, 16, 13, 16, 'rovere'], [.6, 0, 1.4, 7.7, 12.2, 2, 'rovere'], [8.3, 0, 1.4, 15.4, 12.2, 2, 'rovere'], [1.8, 1, 1.1, 6.5, 11, 1.4, 'chiaro'], [9.5, 1, 1.1, 14.2, 11, 1.4, 'chiaro'], [-.4, 13, 1, 16.4, 14.4, 16, 'noce']];
M.comodino = [[2, 2, 3, 14, 9, 16, 'noce'], ...legs('noce', 2, 2.2), [2.6, 2.8, 2.6, 13.4, 5.4, 3, 'rovere'], [2.6, 5.9, 2.6, 13.4, 8.5, 3, 'rovere'], [7.4, 3.8, 2.1, 8.6, 4.4, 2.6, 'ottone'], [7.4, 6.9, 2.1, 8.6, 7.5, 2.6, 'ottone'], [1.6, 9, 2.6, 14.4, 10, 16, 'marmo']];
M.tavolo = [[0, 11.4, 0, 16, 12.6, 16, 'rovere'], [0, 10, 2, 16, 11.4, 14, 'noce'], [7, 1, 5, 9, 10, 11, 'noce'], [7, 0, 2, 9, 1.2, 14, 'noce']];
M.scrivania = [[0, 11, 0, 16, 12, 16, 'chiaro'], [.5, 0, 1, 5.5, 11, 15, 'laccato'], [.9, 7.6, .6, 5.1, 10.6, 1, 'laccato'], [.9, 4.2, .6, 5.1, 7.2, 1, 'laccato'], [.9, .8, .6, 5.1, 3.8, 1, 'laccato'], [2.4, 9, .2, 3.6, 9.4, .6, 'acciaio'], [2.4, 5.6, .2, 3.6, 6, .6, 'acciaio'], [2.4, 2.2, .2, 3.6, 2.6, .6, 'acciaio'], [14.5, 0, 1, 15.5, 11, 15, 'laccato'], [5.5, 5, 14, 14.5, 11, 14.6, 'laccato']];
M.banco_scuola = [[.5, 11, 1, 15.5, 11.8, 13, 'verde'], [.5, 10.4, 1, 15.5, 11, 13, 'chiaro'], [1, 0, 2, 1.8, 10.4, 2.8, 'grigio'], [14.2, 0, 2, 15, 10.4, 2.8, 'grigio'], [1, 0, 11.2, 1.8, 10.4, 12, 'grigio'], [14.2, 0, 11.2, 15, 10.4, 12, 'grigio'], [1.8, 2, 11.3, 14.2, 2.7, 11.9, 'grigio']];
M.fornelli = [[0, 1, 1, 16, 14, 16, 'bianco'], [0, 0, 2.5, 16, 1, 16, 'nero'], [0, 14, .6, 16, 15, 16, 'acciaio'], [2, 3, .5, 14, 10, 1, 'nero'], [2, 10.4, 0, 14, 10.9, .5, 'acciaio'], ...[3, 6, 9, 12].map(x => [x, 12, .4, x + 1.4, 13.2, 1, 'nero']), ...[[2.5, 3], [9.5, 3], [2.5, 9.5], [9.5, 9.5]].map(([x, z]) => [x, 15, z, x + 4, 15.5, z + 4, 'nero'])];
M.lampadario = [[7.7, 8, 7.7, 8.3, 16, 8.3, 'ottone'], [6.6, 15.2, 6.6, 9.4, 16, 9.4, 'ottone'], ...round(1.2, 5.5, 8, 'ottone'), ...[[0, 1], [0, -1], [1, 0], [-1, 0]].flatMap(([a, b]) => [[8 + Math.min(0, a * 5) - (a ? 0 : .3), 5.6, 8 + Math.min(0, b * 5) - (b ? 0 : .3), 8 + Math.max(0, a * 5) + (a ? 0 : .3), 6.2, 8 + Math.max(0, b * 5) + (b ? 0 : .3), 'ottone'], [8 + a * 5 - 1.5, 6.2, 8 + b * 5 - 1.5, 8 + a * 5 + 1.5, 9, 8 + b * 5 + 1.5, 'luce']])];
M.plafoniera = [[1, 14.4, 5, 15, 15, 11, 'luce'], [.6, 15, 4.6, 15.4, 16, 11.4, 'acciaio']];
M.lampadario_chiesa = [[7.7, 5, 7.7, 8.3, 16, 8.3, 'ottone'], ...round(6.5, 3.4, 4.2, 'ottone'), ...[0, 45, 90, 135].flatMap(a => [[1.4, 4.2, 7.5, 2.4, 6, 8.5, 'bianco', a ? spin(a) : null], [13.6, 4.2, 7.5, 14.6, 6, 8.5, 'bianco', a ? spin(a) : null], [1.6, 6, 7.7, 2.2, 7, 8.3, 'luce', a ? spin(a) : null], [13.8, 6, 7.7, 14.4, 7, 8.3, 'luce', a ? spin(a) : null]])];
for (const c of ['rosso', 'blu', 'lana']) M['tappeto_' + c] = [[0, 0, 0, 16, .5, 16, 'tappeto_' + c]];
const pot = [[5, 0, 5, 11, 5, 11, 'terracotta'], [4.5, 5, 4.5, 11.5, 6.2, 11.5, 'terracotta'], [5.2, 6.2, 5.2, 10.8, 6.4, 10.8, 'terra']], cross = (y, h, r, t) => [[8 - r, y, 8, 8 + r, y + h, 8, t, spin(45)], [8, y, 8 - r, 8, y + h, 8 + r, t, spin(45)]];
M.pianta_in_vaso = [...pot, ...cross(5.5, 12, 6, 'foglie')]; M.fiori_in_vaso = [...pot, ...cross(5.5, 8, 4.5, 'fiori')];
M.palma_in_vaso = [...pot, [7.4, 6, 7.4, 8.6, 18, 8.6, 'cartone'], ...[0, 90, 180, 270].flatMap(a => { const d = [[0, -1], [1, 0], [0, 1], [-1, 0]][a / 90], s = a % 180 === 0; return [[s ? 4 : d[0] > 0 ? 8 : -4, 18, s ? d[1] > 0 ? 8 : -4 : 4, s ? 12 : d[0] > 0 ? 20 : 8, 18.01, s ? d[1] > 0 ? 20 : 8 : 12, 'palma', { origin: [8, 18, 8], axis: s ? 'x' : 'z', angle: (s ? d[1] : -d[0]) * 22.5 }, true]]; }), ...cross(15, 12, 8, 'palma')]; CUT.add('palma');
M.lavagna = [[0, 2, 15, 16, 15, 16, 'lavagna'], [0, 1, 14.4, 16, 2, 16, 'rovere'], [0, 15, 14.6, 16, 16, 16, 'rovere'], [4, 2, 14.2, 6, 2.4, 14.8, 'bianco']];
M.cassa = [[1, 1, 1, 15, 15, 15, 'listelli'], ...[[0, 0], [14, 0], [0, 14], [14, 14]].map(([x, z]) => [x, 0, z, x + 2, 16, z + 2, 'rovere']), [2, 0, .2, 14, 2, 1, 'rovere'], [2, 14, .2, 14, 16, 1, 'rovere'], [2, 0, 15, 14, 2, 15.8, 'rovere'], [2, 14, 15, 14, 16, 15.8, 'rovere'], [.2, 0, 2, 1, 2, 14, 'rovere'], [.2, 14, 2, 1, 16, 14, 'rovere'], [15, 0, 2, 15.8, 2, 14, 'rovere'], [15, 14, 2, 15.8, 16, 14, 'rovere']];
M.scatolone = [[1.5, 0, 1.5, 14.5, 11, 14.5, 'cartone'], [7, 11, 1.5, 9, 11.1, 14.5, 'chiaro'], [7, 6, 1.4, 9, 11, 1.5, 'chiaro']];
M.scaffale_cibo = shelf('laccato', [...row(1, [6, 6, 6], 'barattoli'), ...row(9, [6, 6], 'scatole')], 'bianco');
M.scaffale_frutta = [[0, 0, 4, 16, 6, 16, 'rovere'], ...[[.5, 'rosso'], [5.6, 'giallo'], [10.7, 'verde']].flatMap(([x, t]) => [[x, 6, 4.5, x + 4.8, 8.5, 15.5, 'chiaro'], ...[0, 1, 2].flatMap(i => [0, 1].map(j => [x + .4 + j * 2, 8, 5 + i * 3.5, x + 2.3 + j * 2, 9.8 + (i + j) % 2 * .4, 8 + i * 3.5, t]))])];
M.scaffale_farmacia = shelf('bianco', [...row(1, [6, 5, 6], 'scatole'), ...row(9, [5, 6, 5, 6], 'scatole')]);
M.scaffale_elettronica = shelf('nero', [[1.5, 1.4, 8, 14.5, 7.6, 9, 'nero'], [2, 1.9, 7.9, 14, 7.2, 8, 'schermo'], [1.6, 9, 7, 5, 14, 13, 'scatole'], [6, 9.2, 8, 14.4, 15.2, 9, 'nero'], [6.4, 9.7, 7.9, 14, 14.8, 8, 'schermo']], 'grigio');
M.scaffale_bottiglie = shelf('noce', [1, 9].flatMap(y => [0, 1, 2, 3, 4].flatMap(i => { const t = ['verde', 'rosso', 'rame', 'verde', 'giallo'][(i + (y > 1 ? 2 : 0)) % 5], x = 2 + i * 2.6; return [[x, y, 9, x + 1.8, y + 4, 10.8, t], [x + .6, y + 4, 9.6, x + 1.2, y + 6, 10.2, t]]; })), 'scuro');
M.appendiabiti_negozio = [[1, 0, 7.4, 2, 15, 8.4, 'acciaio'], [14, 0, 7.4, 15, 15, 8.4, 'acciaio'], [.5, 0, 4, 2.5, .8, 12, 'acciaio'], [13.5, 0, 4, 15.5, .8, 12, 'acciaio'], [1, 14.2, 7.5, 15, 15, 8.3, 'acciaio'], ...['rosso', 'blu', 'crema', 'nero', 'rosa', 'verde'].map((t, i) => [2.6 + i * 1.9, 3 + i % 2, 4, 3.8 + i * 1.9, 14, 12, t])];
M.scaffale_vestiti = shelf('chiaro', ['coperta_blu', 'lenzuolo', 'coperta_rossa'].flatMap((t, i) => [[1.5 + i * 4.5, 1, 5.5, 5.5 + i * 4.5, 2.6, 14, t], [1.5 + i * 4.5, 2.7, 5.5, 5.5 + i * 4.5, 4.2, 14, ['coperta_verde', 'coperta_sabbia', 'lenzuolo'][i]], [1.5 + i * 4.5, 9, 5.5, 5.5 + i * 4.5, 10.8, 14, ['coperta_sabbia', 'coperta_rossa', 'coperta_blu'][i]], [1.5 + i * 4.5, 10.9, 5.5, 5.5 + i * 4.5, 12.4, 14, t]]));
M.scaffale_fiori = [[0, 0, 8, 16, 5, 16, 'rovere'], [0, 0, 1, 16, 1.5, 8, 'rovere'], ...[[4, 1.5, 4.5], [11.5, 1.5, 4.5], [4, 5, 12], [11.5, 5, 12]].flatMap(([x, y, z]) => [[x - 2, y, z - 2, x + 2, y + 4, z + 2, 'acciaio'], [x - 3, y + 3.5, z, x + 3, y + 10, z, 'fiori', spin(45, [x, 8, z])], [x, y + 3.5, z - 3, x, y + 10, z + 3, 'fiori', spin(45, [x, 8, z])]])];
M.scaffale_attrezzi = shelf('grigio', [[2, 1, 6, 8, 5, 13, 'rosso'], [3, 5, 9, 7, 6, 10, 'nero'], [9, 1, 7, 14, 6, 13, 'cartone'], [2, 9, 7, 5, 14, 12, 'blu'], [6, 9, 7, 9, 13, 12, 'giallo'], [10, 9, 7, 14, 12, 13, 'nero']], 'acciaio');
M.scaffale_ceramiche = shelf('chiaro', [[2, 1, 7, 6, 6, 11, 'terracotta'], [3, 6, 8, 5, 7.4, 10, 'terracotta'], [8, 1, 7, 13, 4, 12, 'blu'], [2, 9, 8, 5, 13, 11, 'giallo'], [6.5, 9, 8, 9, 14.6, 10.5, 'bianco'], [10.5, 9, 7, 14, 12, 11, 'verde']]);
M.bancone = [[0, 0, 2, 16, 14, 15, 'noce'], [0, 14, .5, 16, 15.4, 16, 'marmo'], [1, 2, 1.5, 7.4, 12.4, 2, 'rovere'], [8.6, 2, 1.5, 15, 12.4, 2, 'rovere'], [0, 0, 1.6, 16, 1, 2, 'scuro']];
M.bancone_vetrina = [[0, 0, 2, 16, 7, 15, 'laccato'], [0, 7, 2, 16, 7.8, 15, 'marmo'], [0, 10.8, 5, 16, 11.1, 14, '/vetro'], [1, 7.8, 4, 7, 9.2, 8, 'rame'], [9, 7.8, 4, 15, 9.4, 8, 'crema'], [1, 7.8, 9, 5, 9, 13, 'rosso'], [6, 7.8, 9, 10, 9.4, 13, 'giallo'], [11, 7.8, 9, 15, 9, 13, 'bianco'], [2, 11.1, 6, 7, 12, 11, 'rame'], [9, 11.1, 6, 14, 12.2, 11, 'crema'], [0, 7.8, 2, 16, 15, 2.2, '/vetro'], [0, 14.8, 2, 16, 15.4, 15, 'acciaio']];
M.teca = [[1, 0, 1, 15, 10, 15, 'noce'], [.5, 10, .5, 15.5, 11, 15.5, 'rovere'], [1.5, 11, 1.5, 14.5, 11.2, 14.5, 'coperta_rossa'], [4, 11.2, 5, 7, 14, 8, 'terracotta'], [9, 11.2, 6, 13, 12, 11, 'ottone'], [1, 11, 1, 15, 18, 15, '/vetro'], [.7, 18, .7, 15.3, 18.6, 15.3, 'ottone']];
M.busto = [...round(5.5, 0, 1.5, 'marmo'), [3.5, 1.5, 3.5, 12.5, 13, 12.5, 'marmo'], [3, 13, 3, 13, 14, 13, 'marmo'], [6, 14, 6, 10, 15.5, 10, 'marmo'], [3.5, 15.5, 5.5, 12.5, 20, 10.5, 'marmo'], [6.8, 20, 6.8, 9.2, 22, 9.6, 'marmo'], [5.5, 22, 5.5, 10.5, 28, 10.8, 'marmo'], [7.4, 24, 4.6, 8.6, 25.6, 5.5, 'marmo'], [5, 26, 6.5, 11, 29, 11.4, 'marmo']];
M.vaso_antico = [...round(5.5, 0, 1.5, 'marmo'), [3.5, 1.5, 3.5, 12.5, 13, 12.5, 'marmo'], [3, 13, 3, 13, 14, 13, 'marmo'], ...round(2, 14, 15, 'terracotta'), ...round(4.4, 16, 22, 'nero'), ...round(3.2, 15, 16, 'terracotta'), ...round(4.5, 18, 20, 'terracotta'), ...round(2, 22, 25, 'nero'), ...round(3, 25, 26, 'terracotta')];
M.panca_chiesa = [[0, 6.4, 3, 16, 7.6, 12, 'noce'], [0, 7, 12, 16, 16, 13.4, 'noce'], [0, 15, 11.4, 16, 16, 14.4, 'scuro'], [0, 1, 11, 16, 6.4, 12, 'noce'], [0, 2.4, 14.6, 16, 3.4, 18, 'scuro'], [7, 0, 3.4, 8.6, 6.4, 12.4, 'scuro']];
M.altare = [[0, 0, 2, 16, 13, 14, 'marmo'], [-.3, 13, 1, 16.3, 15, 15, 'marmo'], [1, 1.4, 1.6, 15, 12, 2, 'marmo_scuro'], [2.4, 2.6, 1.3, 13.6, 10.8, 1.6, 'marmo'], [0, 15, 1, 16, 15.2, 15, 'lenzuolo']];
M.tabernacolo = [[2, 0, 4, 14, 2, 12, 'marmo'], [4, 2, 5, 12, 11, 11, 'ottone'], [5.4, 3, 4.6, 10.6, 9.6, 5, 'bronzo'], [3, 11, 4, 13, 12.4, 12, 'marmo'], [5.6, 12.4, 6, 10.4, 14, 10, 'ottone'], [7.6, 14, 7.6, 8.4, 22, 8.4, 'ottone'], [5.6, 18.4, 7.6, 10.4, 19.2, 8.4, 'ottone']];
M.candelabro = [...[3.5, 8, 12.5].flatMap(x => [[x - 1.4, 0, 6.6, x + 1.4, .8, 9.4, 'ottone'], [x - .4, .8, 7.6, x + .4, 5, 8.4, 'ottone'], [x - 1, 5, 7, x + 1, 5.6, 9, 'ottone'], [x - .5, 5.6, 7.5, x + .5, x === 8 ? 13 : 11, 8.5, 'bianco'], [x - .3, x === 8 ? 13 : 11, 7.7, x + .3, x === 8 ? 14.6 : 12.6, 8.3, 'luce']])];
M.gradino_altare = [[0, 0, 0, 16, 8, 16, 'marmo']];
M.ringhiera_scala = [[0, 0, 8, 16, 14, 8, '/ringhiera_dritta'], [0, 14, 7.2, 16, 15, 8.8, 'noce']];
M.porta_interna = [[0, 0, 0, 1.2, 16, 16, 'laccato'], [1.2, 1, 2, 1.5, 7.5, 14, 'crema'], [1.2, 9, 2, 1.5, 16, 14, 'crema'], [1.2, 14, 14, 2.4, 15, 15, 'ottone']];
M.porta_interna_alta = [[0, 0, 0, 1.2, 15.4, 16, 'laccato'], [1.2, 0, 2, 1.5, 6, 14, 'crema'], [1.2, 7.5, 2, 1.5, 14, 14, 'crema']];
M.antenna = [[7.6, 0, 7.6, 8.4, 32, 8.4, 'acciaio'], [7.8, 27, -2, 8.2, 27.5, 18, 'acciaio'], ...[-1, 3, 7, 11, 15].map((z, i) => [4 + i * .5, 27.5, z, 12 - i * .5, 27.8, z + .4, 'acciaio']), [6.5, 0, 6.5, 9.5, 1, 9.5, 'grigio']];
M.parabola = [[7.4, 0, 7.4, 8.6, 9, 8.6, 'acciaio'], [3, 7, 5.4, 13, 17, 6, 'bianco', spin(-22.5, [8, 12, 6], 'x')], [4.6, 5.8, 5.5, 11.4, 18.2, 6, 'bianco', spin(-22.5, [8, 12, 6], 'x')], [1.8, 8.6, 5.5, 14.2, 15.4, 6, 'bianco', spin(-22.5, [8, 12, 6], 'x')], [7.7, 8, 0, 8.3, 8.6, 6, 'grigio'], [7.2, 8, -1, 8.8, 9.8, .6, 'nero']];
M.serbatoio = [...round(7, 1.5, 15, 'sedile_blu'), ...round(7.3, 5, 5.8, 'blu'), ...round(7.3, 10, 10.8, 'blu'), ...round(5.5, 15, 16.4, 'sedile_blu'), [1.5, 0, 3, 14.5, 1.5, 5, 'grigio'], [1.5, 0, 11, 14.5, 1.5, 13, 'grigio']];
M.comignolo = [[3, 0, 3, 13, 18, 13, '/mattoni'], [2, 18, 2, 14, 19.4, 14, 'grigio'], ...[[3, 3], [11.4, 3], [3, 11.4], [11.4, 11.4]].map(([x, z]) => [x, 19.4, z, x + 1.6, 23, z + 1.6, 'grigio']), [1.6, 23, 1.6, 14.4, 24.4, 14.4, 'terracotta']];
M.stendino = [[0, 13.6, 7.9, 16, 13.8, 8.1, 'bianco'], [1.4, 3, 7.7, 7, 13.8, 8.2, 'lenzuolo'], [8.4, 7, 7.7, 11.4, 13.8, 8.2, 'coperta_rossa'], [12.4, 5.4, 7.7, 15.4, 13.8, 8.2, 'coperta_blu']];
M.palo_stendino = [[7.4, 0, 7.4, 8.6, 16, 8.6, 'acciaio'], [7.6, 13.4, 2, 8.4, 14, 14, 'acciaio'], [5.5, 0, 5.5, 10.5, 1, 10.5, 'grigio']];
M.sedile_stadio = [[1, 0, 4, 15, 4.4, 14, 'sedile_blu'], [1, 4.4, 12.6, 15, 11, 14, 'sedile_blu'], [4, 0, 7, 12, 2, 10, 'grigio']];
M.sedile_stadio_celeste = [[1, 0, 4, 15, 4.4, 14, 'sedile_celeste'], [1, 4.4, 12.6, 15, 11, 14, 'sedile_celeste'], [4, 0, 7, 12, 2, 10, 'grigio']];
M.banco_lavoro = [[0, 12, 0, 16, 14, 16, 'rovere'], ...legs('noce', 12, .8, 2.4), [1.5, 3, 1.5, 14.5, 4.2, 14.5, 'noce'], [2, 14, 9, 6, 16.4, 13, 'rosso'], [9, 14, 3, 14, 14.6, 4, 'acciaio'], [9, 14, 6, 10.4, 15, 12, 'noce']];
M.ponte_officina = [[0, 0, 3, 16, 10, 14, 'rosso'], [0, 10, 2, 16, 11, 15, 'acciaio'], [1, 1, 2.6, 15, 3.6, 3, 'grigio'], [1, 4, 2.6, 15, 6.6, 3, 'grigio'], [1, 7, 2.6, 15, 9.6, 3, 'grigio'], [3, 11, 6, 8, 13, 9, 'nero'], [10, 11, 5, 14, 14, 12, 'blu']];
M.poltrona_barbiere = [...round(4.5, 0, 1, 'acciaio'), ...round(1.2, 1, 5, 'acciaio'), [3, 5, 3, 13, 8, 12.6, 'rosso'], [3, 8, 11.2, 13, 18, 13.4, 'rosso'], [5, 18, 11.6, 11, 21, 13.2, 'rosso'], [1.8, 7, 3.4, 3, 10.6, 12, 'acciaio'], [13, 7, 3.4, 14.2, 10.6, 12, 'acciaio'], [4, 2, 0, 12, 3, 2, 'acciaio'], [7, 2.2, 2, 9, 2.8, 8, 'acciaio']];
for (const [c, n] of [['blu', 'coperta_blu'], ['rosso', 'coperta_rossa'], ['verde', 'coperta_verde'], ['sabbia', 'coperta_sabbia']]) {
  // the head lies towards the side the block faces (north in the model)
  M['letto_' + c + '_testa'] = [[0, 3, 0, 16, 6, 16, 'noce'], [.6, 6, 1, 15.4, 9, 16, 'lenzuolo'], [0, 0, 0, 16, 16, 1.2, 'noce'], [1.6, 2, 1.2, 14.4, 14.6, 1.6, 'rovere'], [2, 9, 1.8, 14, 11, 7, 'lenzuolo'], [.3, 8.6, 9, 15.7, 9.6, 16, n], [.3, 5, 9, .6, 8.6, 16, n], [15.4, 5, 9, 15.7, 8.6, 16, n], [.4, 0, .4, 2, 3, 2, 'noce'], [14, 0, .4, 15.6, 3, 2, 'noce']];
  M['letto_' + c + '_piedi'] = [[0, 3, 0, 16, 6, 16, 'noce'], [.6, 6, 0, 15.4, 9, 15, 'lenzuolo'], [.3, 8.6, 0, 15.7, 9.6, 15.2, n], [.3, 5, 0, .6, 8.6, 15.2, n], [15.4, 5, 0, 15.7, 8.6, 15.2, n], [0, 0, 15, 16, 10.4, 16, 'noce'], [.4, 0, 14, 2, 3, 15.6, 'noce'], [14, 0, 14, 15.6, 3, 15.6, 'noce']];
}

const rot = { north: 0, east: 90, south: 180, west: 270 };
for (const [id, boxes] of Object.entries(M)) w(`models/block/${id}.json`, model(boxes.map(b => b.filter((v, i) => i !== 7 || v))));
const NAMES = {
  libreria: ['Libreria', 'Bookcase'], armadio: ['Armadio', 'Wardrobe'], armadio_alto: ['Armadio, parte alta', 'Wardrobe top'], comodino: ['Comodino', 'Bedside table'], tavolo: ['Tavolo', 'Table'], scrivania: ['Scrivania', 'Desk'], banco_scuola: ['Banco di scuola', 'School desk'], fornelli: ['Cucina a gas', 'Gas cooker'],
  lampadario: ['Lampadario', 'Chandelier'], plafoniera: ['Plafoniera', 'Ceiling light'], lampadario_chiesa: ['Lampadario da chiesa', 'Church chandelier'], tappeto_rosso: ['Tappeto persiano', 'Persian rug'], tappeto_blu: ['Tappeto blu', 'Blue rug'], tappeto_lana: ['Tappeto di lana', 'Wool rug'], pianta_in_vaso: ['Pianta in vaso', 'Potted plant'], fiori_in_vaso: ['Fiori in vaso', 'Potted flowers'], palma_in_vaso: ['Palma in vaso', 'Potted palm'],
  lavagna: ['Lavagna', 'Blackboard'], cassa: ['Cassa di legno', 'Wooden crate'], scatolone: ['Scatolone', 'Cardboard box'], scaffale_cibo: ['Scaffale di alimentari', 'Grocery shelf'], scaffale_frutta: ['Banco della frutta', 'Fruit stand'], scaffale_farmacia: ['Scaffale di medicine', 'Medicine shelf'], scaffale_elettronica: ['Scaffale di elettronica', 'Electronics shelf'], scaffale_bottiglie: ['Scaffale di bottiglie', 'Bottle shelf'], appendiabiti_negozio: ['Stender dei vestiti', 'Clothes rail'], scaffale_vestiti: ['Scaffale di vestiti', 'Clothes shelf'], scaffale_fiori: ['Banco dei fiori', 'Flower stand'], scaffale_attrezzi: ['Scaffale di attrezzi', 'Tool shelf'], scaffale_ceramiche: ['Scaffale di ceramiche', 'Pottery shelf'],
  bancone: ['Bancone', 'Counter'], bancone_vetrina: ['Banco a vetrina', 'Display counter'], teca: ['Teca da museo', 'Museum case'], busto: ['Busto di marmo', 'Marble bust'], vaso_antico: ['Vaso antico', 'Ancient vase'], panca_chiesa: ['Panca da chiesa', 'Church pew'], altare: ['Altare', 'Altar'], tabernacolo: ['Tabernacolo', 'Tabernacle'], candelabro: ['Candelabro', 'Candelabrum'], gradino_altare: ['Predella di marmo', 'Marble step'], ringhiera_scala: ['Ringhiera delle scale', 'Stair rail'], porta_interna: ['Porta interna', 'Inner door'], porta_interna_alta: ['Porta interna, parte alta', 'Inner door top'],
  antenna: ['Antenna TV', 'TV aerial'], parabola: ['Parabola', 'Satellite dish'], serbatoio: ["Serbatoio dell'acqua", 'Water tank'], comignolo: ['Comignolo', 'Chimney'], stendino: ['Panni stesi', 'Laundry line'], palo_stendino: ['Palo dei panni', 'Laundry pole'], sedile_stadio: ['Sedile blu dello stadio', 'Blue stadium seat'], sedile_stadio_celeste: ['Sedile celeste dello stadio', 'Light blue stadium seat'], banco_lavoro: ['Banco da lavoro', 'Workbench'], ponte_officina: ['Carrello degli attrezzi', 'Tool trolley'], poltrona_barbiere: ['Poltrona del barbiere', 'Barber chair'],
};
const names = { it_it: {}, nap_it: {}, en_us: {} }, name = (id, it, en) => { names.it_it['block.napuli.' + id] = names.nap_it['block.napuli.' + id] = it; names.en_us['block.napuli.' + id] = en; };
const item = (id, m = id) => w(`items/${id}.json`, { model: { type: 'minecraft:model', model: 'napuli:block/' + m } });
const turned = f => Object.fromEntries(Object.entries(rot).map(([d, y]) => [d, { model: 'napuli:block/' + f, ...(y ? { y } : {}) }]));
for (const id of Object.keys(M)) {
  if (id.startsWith('letto_')) continue;
  if (!NAMES[id]) throw new Error('no name for ' + id);
  w(`blockstates/${id}.json`, { variants: Object.fromEntries(Object.entries(turned(id)).map(([d, v]) => ['facing=' + d, v])) }); item(id); name(id, ...NAMES[id]);
}
for (const [c, it, en] of [['blu', 'Letto blu', 'Blue bed'], ['rosso', 'Letto rosso', 'Red bed'], ['verde', 'Letto verde', 'Green bed'], ['sabbia', 'Letto sabbia', 'Sand bed']]) {
  const v = {}; for (const [d, y] of Object.entries(rot)) for (const [part, f] of [['head', 'testa'], ['foot', 'piedi']]) v[`facing=${d},part=${part}`] = { model: `napuli:block/letto_${c}_${f}`, ...(y ? { y } : {}) };
  w(`blockstates/letto_${c}.json`, { variants: v }); item('letto_' + c, `letto_${c}_testa`); name('letto_' + c, it, en);
}
// ---- materials whose drawing runs over several metres (RealGround); the model here is what a hand or a slab shows
const G = { basolato: ['/basoli', 'Basolato vesuviano', 'Vesuvian paving slabs'], marciapiede: ['/marciapiede', 'Marciapiede in pietra', 'Stone pavement'], lastricato: ['/piazza', 'Lastricato di piazza', 'Square paving'], asfalto: ['/asfalto', 'Asfalto', 'Asphalt'], striscia_stradale: ['/striscia', 'Striscia stradale', 'Road marking'], cubetti_di_porfido: ['/cubetti', 'Sampietrini', 'Cobblestones'], banchina: ['/banchina', 'Banchina del porto', 'Quay paving'], pietra_di_scala: ['/scala_pietra', 'Gradino in pietra', 'Stone step'], massicciata: ['/ghiaia', 'Massicciata', 'Railway ballast'], lastrico_solare: ['/lastrico', 'Lastrico solare', 'Roof terrace paving'], pavimento_di_cotto: ['/cotto', 'Pavimento di cotto', 'Terracotta floor'], tetto_di_coppi: ['/coppi', 'Tetto di coppi', 'Roof tiles'], muro_intonacato: ['/intonaco', 'Muro intonacato', 'Plastered wall'],
  parete: ['/interno', 'Parete interna', 'Inner wall'], parquet: ['parquet', 'Parquet di rovere', 'Oak parquet'], parquet_scuro: ['parquet_scuro', 'Parquet di noce', 'Walnut parquet'], graniglia: ['graniglia', 'Pavimento di graniglia', 'Terrazzo tiles'], cementine: ['cementine', 'Cementine napoletane', 'Neapolitan cement tiles'], gres: ['gres', 'Pavimento di gres', 'Stoneware floor'], marmo_a_scacchi: ['marmo_scacchi', 'Marmo a scacchi', 'Chequered marble'],
  marmo_bianco: ['/marmo', 'Marmo bianco', 'White marble'], piperno_levigato: ['/piperno', 'Piperno levigato', 'Smooth piperno'], piperno_bugnato: ['/piperno_bugnato', 'Piperno bugnato', 'Rusticated piperno'], pietra_calcarea: ['/pietra', 'Pietra calcarea', 'Limestone'], blocchi_di_tufo: ['/tufo', 'Blocchi di tufo', 'Tuff masonry'], cemento_a_vista: ['/cemento', 'Cemento a vista', 'Bare concrete'], parete_di_chiosco: ['chiosco', 'Parete di chiosco', 'Kiosk panel'], lastra_di_lega: ['/lamiera', 'Lamiera grigia', 'Grey sheet metal'], intonaco_crema: ['/intonaco', 'Intonaco crema', 'Cream plaster'], copertura_di_vetro: ['lamina', 'Copertura di ferro e vetro', 'Iron and glass roof'], cupola: ['/pietra', 'Cupola di pietra', 'Stone dome'], colonna: ['scanalato', 'Colonna scanalata', 'Fluted column'] };
for (const [id, [t, it, en]] of Object.entries(G)) {
  const tex = T(t), m = id + '_mezzo', tx = { bottom: tex, top: tex, side: tex };
  const vanilla = { copertura_di_vetro: 'glass', colonna: 'quartz_pillar', cupola: 'quartz_bricks' }[id];
  w(`blockstates/${id}.json`, { variants: { '': { model: 'napuli:block/' + id } } });
  w(`models/block/${id}.json`, vanilla ? { parent: 'minecraft:block/' + vanilla } : { parent: 'minecraft:block/cube_all', textures: { all: tex } });
  item(id); name(id, it, en);
  if (vanilla) continue;
  w(`blockstates/${m}.json`, { variants: { 'type=bottom': { model: 'napuli:block/' + m }, 'type=top': { model: 'napuli:block/' + m + '_alto' }, 'type=double': { model: 'napuli:block/' + id } } });
  w(`models/block/${m}.json`, { parent: 'minecraft:block/slab', textures: tx }); w(`models/block/${m}_alto.json`, { parent: 'minecraft:block/slab_top', textures: tx }); item(m); name(m, it + ' (mezzo blocco)', en + ' (half block)');
}
{ // the stairs of the palazzi
  const tx = { bottom: T('marmo'), top: T('marmo'), side: T('marmo') }, v = {};
  for (const k of ['stairs', 'inner_stairs', 'outer_stairs']) w(`models/block/scala_di_marmo${k === 'stairs' ? '' : k === 'inner_stairs' ? '_interna' : '_esterna'}.json`, { parent: 'minecraft:block/' + k, textures: tx });
  const base = { east: 0, south: 90, west: 180, north: 270 };
  for (const [d, y] of Object.entries(base)) for (const half of ['bottom', 'top']) for (const shape of ['straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right']) {
    const m = shape === 'straight' ? '' : shape.startsWith('inner') ? '_interna' : '_esterna', left = shape.endsWith('left'), right = shape.endsWith('right'); let a = y; if (half === 'bottom' && left) a += 270; if (half === 'top' && right) a += 90; a %= 360;
    v[`facing=${d},half=${half},shape=${shape}`] = { model: 'napuli:block/scala_di_marmo' + m, ...(half === 'top' ? { x: 180 } : {}), ...(a ? { y: a } : {}), ...(a || half === 'top' ? { uvlock: true } : {}) };
  }
  w('blockstates/scala_di_marmo.json', { variants: v }); item('scala_di_marmo'); name('scala_di_marmo', 'Scala di marmo', 'Marble stairs');
}
w('blockstates/facciata.json', { variants: { 'tipo=muro': { model: 'napuli:block/facciata' }, 'tipo=finestra': { model: 'minecraft:block/glass' }, 'tipo=varco': { model: 'minecraft:block/air' } } });
w('models/block/facciata.json', { parent: 'minecraft:block/cube_all', textures: { all: T('/intonaco') } }); item('facciata'); name('facciata', 'Facciata', 'Façade');
for (const l in names) {                         // the language files keep their own order and indentation; new names go at the end
  const f = path.join(R, `src/features/core/main/resources/assets/napuli/lang/${l}.json`); let t = fs.readFileSync(f, 'utf8'); const crlf = t.includes('\r\n'); t = t.replace(/\r\n/g, '\n').replace(/\s*\}\s*$/, '');
  const add = Object.entries(names[l]).filter(([k]) => !t.includes('"' + k + '"')).map(([k, v]) => '\t' + JSON.stringify(k) + ': ' + JSON.stringify(v)).join(',\n'); t += (add ? ',\n' + add : '') + '\n}\n'; JSON.parse(t); fs.writeFileSync(f, crlf ? t.replace(/\n/g, '\r\n') : t);
}
fs.writeFileSync(path.join(R, 'src/features/world/main/resources/data/minecraft/tags/block/beds.json').replace(/beds.json$/, m => { fs.mkdirSync(path.join(R, 'src/features/world/main/resources/data/minecraft/tags/block'), { recursive: true }); return m; }), JSON.stringify({ values: ['blu', 'rosso', 'verde', 'sabbia'].map(c => 'napuli:letto_' + c) }) + '\n');
console.log(Object.keys(M).length, 'models');
