// Draws every texture of the modelled façades and pavings, 32 pixels for each metre. Nothing is copied from photographs.
// Usage: node tools/real-map/facade_textures.mjs [sheet.png]
// Grey textures are tinted by the game with the colour of each building (RealFacadeModel).
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
const OUT = path.join(here, '../../src/features/world/main/resources/assets/napuli/textures/block/facciata');
fs.mkdirSync(OUT, { recursive: true });

// ------------------------------------------------------------------ helpers
const crcT = Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ n >>> 1 : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (const v of b) c = crcT[(c ^ v) & 255] ^ c >>> 8; return ~c >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(8 + b.length); o.writeUInt32BE(d.length, 0); b.copy(o, 4); o.writeUInt32BE(crc(b), 4 + b.length); return o; };
function encode(w, h, px) {
  const raw = Buffer.alloc(h * (w * 4 + 1)); for (let y = 0; y < h; y++) px.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  const ih = Buffer.alloc(13); ih.writeUInt32BE(w, 0); ih.writeUInt32BE(h, 4); ih[8] = 8; ih[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}
const rnd = (x, y, s) => { let h = Math.imul(x, 374761393) ^ Math.imul(y, 668265263) ^ Math.imul(s, 2147483647 - 58); h = Math.imul(h ^ h >>> 13, 1274126177); return ((h ^ h >>> 16) >>> 0) / 4294967296; };
/** periodic value noise: cells across the whole picture */
const noise = (x, y, w, h, cx, cy, s) => {
  const u = x / w * cx, v = y / h * cy, i = Math.floor(u), j = Math.floor(v), f = u - i, g = v - j, q = t => t * t * (3 - 2 * t), p = (a, b) => rnd(((a % cx) + cx) % cx, ((b % cy) + cy) % cy, s);
  const a = p(i, j) + (p(i + 1, j) - p(i, j)) * q(f), b = p(i, j + 1) + (p(i + 1, j + 1) - p(i, j + 1)) * q(f); return a + (b - a) * q(g);
};
const all = {};
const clamp = v => Math.max(0, Math.min(255, Math.round(v)));
/** f(x, y) gives [r, g, b, a] or a grey */
function make(name, w, h, f) {
  const px = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { let c = f(x, y); if (typeof c === 'number') c = [c, c, c]; if (!c) c = [0, 0, 0, 0]; px[(y * w + x) * 4] = clamp(c[0]); px[(y * w + x) * 4 + 1] = clamp(c[1]); px[(y * w + x) * 4 + 2] = clamp(c[2]); px[(y * w + x) * 4 + 3] = c[3] ?? 255; }
  fs.writeFileSync(path.join(OUT, name + '.png'), encode(w, h, px)); all[name] = { w, h, px };
}
const mul = (c, k) => c.map(v => v * k);
const grain = (x, y, s, a) => (rnd(x, y, s) - .5) * a;

// ------------------------------------------------------------------ walls
make('intonaco', 128, 128, (x, y) => {           // lime plaster, 4 m: soft patches, fine grain, a few hairline cracks and damp runs
  const a = noise(x, y, 128, 128, 4, 4, 1), b = noise(x, y, 128, 128, 11, 9, 2), c = noise(x, y, 128, 128, 32, 32, 3), run = noise(x, y, 128, 128, 26, 3, 4);
  let v = 236 + (a - .5) * 18 + (b - .5) * 11 + (c - .5) * 7 + grain(x, y, 5, 5); if (run > .78) v -= (run - .78) * 42;
  const k = Math.abs(noise(x, y, 128, 128, 5, 4, 8) - .5); if (k < .006 && noise(x, y, 128, 128, 4, 3, 9) > .62) v -= 20;
  return [v, v * .995, v * .985];
});
make('intonaco_vecchio', 128, 128, (x, y) => {   // plaster coming off, the tuff shows
  const m = noise(x, y, 128, 128, 6, 5, 20) * .62 + noise(x, y, 128, 128, 17, 15, 21) * .38, a = noise(x, y, 128, 128, 4, 4, 22);
  if (m > .64) { const row = Math.floor(y / 10), bx = (x + (row % 2) * 10) % 20, j = bx < 1 || y % 10 < 1; const t = 1 + (rnd(Math.floor((x + (row % 2) * 10) / 20), row, 23) - .5) * .16 + grain(x, y, 24, .1); return mul([188, 160, 112], (j ? .78 : 1) * t); }
  let v = 226 + (a - .5) * 34 + grain(x, y, 25, 7); if (m > .615) v -= 26; return [v, v * .985, v * .96];
});
const ashlar = (x, y, w, h, bw, bh, g) => { const row = Math.floor(y / bh), ox = (x + (row % 2) * bw / 2) % w, bx = ox % bw, by = y % bh; return { row, col: Math.floor(ox / bw), bx, by, edge: Math.min(bx, bw - 1 - bx, by, bh - 1 - by), joint: bx < g || by < g, lit: bx < g + 1 || by < g + 1, dark: bx >= bw - 1 || by >= bh - 1 }; };
make('bugnato', 64, 64, (x, y) => {              // rusticated ashlar, 2 m, blocks of 1 x 0.5 m
  const b = ashlar(x, y, 64, 64, 32, 16, 2), t = 1 + (rnd(b.col, b.row, 31) - .5) * .07 + (noise(x, y, 64, 64, 9, 9, 32) - .5) * .07 + grain(x, y, 33, .035);
  return (b.joint ? 148 : b.lit ? 248 : b.dark ? 188 : 224) * t;
});
make('pietra', 64, 64, (x, y) => 228 * (1 + (noise(x, y, 64, 64, 5, 5, 41) - .5) * .07 + (noise(x, y, 64, 64, 18, 16, 42) - .5) * .05 + grain(x, y, 43, .035)));
make('piperno', 64, 64, (x, y) => {              // grey lava stone with its dark streaks
  const s = noise(x, y, 64, 64, 4, 18, 51), v = 126 * (1 + (noise(x, y, 64, 64, 7, 7, 52) - .5) * .16 + grain(x, y, 53, .1)); return s > .72 ? [v * .74, v * .73, v * .74] : [v, v * .985, v * .97];
});
make('piperno_bugnato', 64, 64, (x, y) => {
  const b = ashlar(x, y, 64, 64, 32, 16, 2), s = noise(x, y, 64, 64, 5, 22, 55), v = (b.joint ? 70 : b.lit ? 142 : b.dark ? 96 : 122) * (1 + (rnd(b.col, b.row, 56) - .5) * .12 + grain(x, y, 57, .09) - (s > .74 ? .16 : 0)); return [v, v * .985, v * .97];
});
make('tufo', 64, 64, (x, y) => {                 // yellow tuff, blocks of 37 x 25 cm
  const row = Math.floor(y / 8), bw = 64 / 5, ox = (x + (row % 2) * bw / 2) % 64, bx = ox % bw, by = y % 8, t = 1 + (rnd(Math.floor(ox / bw), row, 61) - .5) * .22 + (noise(x, y, 64, 64, 14, 14, 62) - .5) * .16 + grain(x, y, 63, .09), hole = rnd(x >> 1, y >> 1, 64) > .965;
  return mul([196, 166, 112], (bx < 1 || by < 1 ? .76 : hole ? .8 : 1) * t);
});
make('mattoni', 64, 64, (x, y) => { const row = y >> 2, bx = (x + (row % 2) * 4) % 8, j = bx < 1 || y % 4 < 1, t = 1 + (rnd(Math.floor((x + (row % 2) * 4) / 8) % 8, row, 71) - .5) * .28 + grain(x, y, 72, .08); return mul(j ? [186, 168, 148] : [168, 92, 68], t); });
make('cemento', 64, 64, (x, y) => { const v = 190 * (1 + (noise(x, y, 64, 64, 5, 4, 81) - .5) * .12 + grain(x, y, 82, .05)) - (y % 32 < 1 ? 22 : 0); return [v, v, v * .98]; });
make('lamiera', 64, 64, (x, y) => { const p = x % 8, v = (p < 1 ? 158 : p < 4 ? 218 : p < 5 ? 244 : 200) * (1 + (noise(x, y, 64, 64, 6, 3, 85) - .5) * .12); return v; });
make('marmo', 64, 64, (x, y) => { const k = Math.abs(noise(x, y, 64, 64, 4, 5, 91) + .35 * noise(x, y, 64, 64, 12, 11, 92) - .66), v = 236 - (k < .02 ? 26 : 0) + grain(x, y, 93, 5); return [v, v, v * .99]; });
make('interno', 64, 64, (x, y) => 240 + (noise(x, y, 64, 64, 4, 4, 95) - .5) * 9 + grain(x, y, 96, 3));

// ------------------------------------------------------------------ iron
const IRON = [38, 40, 42], IRON2 = [62, 64, 66];
const stroke = []; const S = (w, h) => Array.from({ length: h }, () => new Uint8Array(w));
function iron(name, w, h, draw) { const m = S(w, h), dot = (x, y) => { x = ((Math.round(x) % w) + w) % w; y = Math.round(y); if (y >= 0 && y < h) m[y][x] = 1; }; draw(dot, (x0, y0, x1, y1) => { const n = Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))) * 2 + 1; for (let i = 0; i <= n; i++) dot(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n); }, (cx, cy, r0, r1, a0, a1) => { const n = 60; for (let i = 0; i <= n; i++) { const a = a0 + (a1 - a0) * i / n, r = r0 + (r1 - r0) * i / n; dot(cx + Math.cos(a) * r, cy + Math.sin(a) * r); } });
  make(name, w, h, (x, y) => m[y][x] ? (x && m[y][x - 1] ? IRON : IRON2) : null); }
iron('ringhiera_ricca', 64, 64, (dot, line, curl) => {     // 1 m of wrought iron: bars, scrolls and a rosette
  for (const y of [1, 2, 10, 60, 61]) line(0, y, 63, y);
  for (let x = 0; x < 64; x += 16) { line(x, 2, x, 61); line(x + 1, 2, x + 1, 61); }
  for (let x = 0; x < 64; x += 16) { curl(x + 8, 20, 6, 1, Math.PI, Math.PI * 3.6); curl(x + 8, 51, 6, 1, 0, Math.PI * 2.6); line(x + 8, 26, x + 8, 45); dot(x + 7, 35); dot(x + 9, 35); dot(x + 7, 36); dot(x + 9, 36); curl(x + 8, 6, 3, 3, 0, Math.PI * 2); }
});
iron('ringhiera_dritta', 64, 64, (dot, line) => { for (const y of [1, 2, 57, 58]) line(0, y, 63, y); for (let x = 3; x < 64; x += 8) { line(x, 2, x, 58); dot(x - 1, 30); dot(x + 1, 30); dot(x - 1, 31); dot(x + 1, 31); } });
iron('ringhiera_liberty', 64, 64, (dot, line, curl) => { for (const y of [1, 2, 60, 61]) line(0, y, 63, y); for (let x = 0; x < 64; x += 32) { line(x, 2, x, 61); line(x + 1, 2, x + 1, 61); curl(x + 16, 18, 12, 4, Math.PI * .9, Math.PI * 2.7); curl(x + 16, 46, 12, 4, -Math.PI * .1, Math.PI * 1.7); line(x + 16, 4, x + 16, 60); line(x + 8, 2, x + 8, 12); line(x + 24, 2, x + 24, 12); line(x + 8, 52, x + 8, 60); line(x + 24, 52, x + 24, 60); } });
iron('grata', 64, 64, (dot, line) => { for (let x = 4; x < 64; x += 8) { line(x, 0, x, 63); line(x + 1, 0, x + 1, 63); } for (let y = 6; y < 64; y += 13) { line(0, y, 63, y); line(0, y + 1, 63, y + 1); } });
make('ferro', 16, 16, (x, y) => mul([46, 48, 50], 1 + grain(x, y, 101, .16)));

// ------------------------------------------------------------------ shutters, frames, doors
make('persiana', 32, 128, (x, y) => {            // one leaf: 0.55 x 2.3 m, slats in three panels
  const t = 1 + grain(x, y, 111, .05), edge = x < 4 || x > 27 || y < 5 || y > 122 || Math.abs(y - 44) < 3 || Math.abs(y - 86) < 3; if (edge) return (x === 4 || x === 27 ? 120 : x < 1 || y < 1 ? 236 : 206) * t;
  const s = y % 5; return (s === 0 ? 92 : s === 1 ? 232 : s === 2 ? 212 : s === 3 ? 186 : 148) * t;
});
make('infisso', 64, 128, (x, y) => {             // two wooden casements of 1.15 x 2.3 m, glass left open
  const m = Math.min(x, 63 - x), bar = m < 5 || y < 5 || y > 121 || Math.abs(x - 31.5) < 4 || Math.abs(y - 34) < 2 || Math.abs(y - 78) < 2; if (!bar) return null;
  const v = x === 31 || x === 32 ? 150 : m === 4 || Math.abs(Math.abs(x - 31.5) - 3.5) < .1 ? 176 : 226; return v * (1 + grain(x, y, 121, .04));
});
make('infisso_moderno', 64, 64, (x, y) => { const m = Math.min(x, 63 - x, y, 63 - y); if (m > 2 && Math.abs(x - 31.5) > 2) return null; return (m === 2 ? 150 : 214) * (1 + grain(x, y, 123, .04)); });
make('tapparella', 64, 64, (x, y) => { const s = y % 4; return (s === 0 ? 150 : s === 1 ? 232 : 214) * (1 + grain(x, y, 125, .04)); });
make('vetro', 32, 64, (x, y) => { const g = y / 64, b = noise(x, y, 32, 64, 3, 4, 127); return [92 + 70 * (1 - g) + b * 18, 112 + 78 * (1 - g) + b * 18, 128 + 84 * (1 - g) + b * 16, 150]; });
make('vetrina', 64, 64, (x, y) => { const d = (x + y) % 64, s = d > 14 && d < 22 || d > 27 && d < 30 ? 1 : 0; return [200 + s * 40, 216 + s * 34, 222 + s * 30, s ? 70 : 38]; });
make('tenda', 64, 128, (x, y) => { const f = Math.sin(x / 64 * Math.PI * 14) * .5 + .5, open = Math.abs(x - 31.5) < 5 + y * .13; if (open) return null; return [222 + f * 24, 218 + f * 24, 204 + f * 24]; });
const panel = (x, y, w, h, x0, y0, x1, y1) => { if (x < x0 || x > x1 || y < y0 || y > y1) return 0; const m = Math.min(x - x0, x1 - x, y - y0, y1 - y); if (m < 1) return -1; if (m < 3) return x - x0 < 3 || y - y0 < 3 ? .74 : 1.22; return 1.04; };
make('portone', 48, 128, (x, y) => {             // one leaf of a carriage door: four raised panels, studs, a ring
  const g = 1 + (noise(x, y, 48, 128, 22, 4, 131) - .5) * .18 + grain(x, y, 132, .05); let k = .96;
  for (const [a, b] of [[5, 30], [35, 62], [67, 92], [97, 122]]) { const p = panel(x, y, 48, 128, 6, a, 41, b); if (p) k = p < 0 ? .6 : p; }
  if (x < 1 || x > 46) k = .6; if (Math.hypot(x - 40, y - 64) < 2.6) return [196, 160, 70]; return 205 * k * g;
});
make('porta_legno', 32, 64, (x, y) => { const g = 1 + (noise(x, y, 32, 64, 16, 3, 135) - .5) * .16; let k = .97; for (const q of [[4, 4, 27, 28], [4, 33, 27, 60]]) { const p = panel(x, y, 32, 64, ...q); if (p) k = p < 0 ? .66 : p; } if (x > 25 && x < 29 && y > 30 && y < 33) return [206, 180, 96]; return 214 * k * g; });
make('serranda', 64, 64, (x, y) => { const s = y % 4, v = (s === 0 ? 128 : s === 1 ? 222 : s === 2 ? 204 : 176) * (1 + (noise(x, y, 64, 64, 5, 4, 141) - .5) * .1 + grain(x, y, 142, .04)); return [v, v, v * 1.01]; });
make('legno', 64, 64, (x, y) => 214 * (1 + (noise(x, y, 64, 64, 4, 26, 145) - .5) * .2 + grain(x, y, 146, .05)) * (y % 16 < 1 ? .72 : 1));
make('tendone', 64, 64, (x, y) => (x >> 3) % 2 ? [244, 240, 228] : [200, 200, 200, 254]);
make('insegna', 64, 32, (x, y) => { const m = Math.min(x, 63 - x, y, 31 - y); return m < 1 ? 120 : m < 2 ? 250 : 220 + grain(x, y, 151, 6); });
make('condizionatore', 32, 32, (x, y) => { const r = Math.hypot(x - 11.5, y - 15.5), v = Math.min(x, 31 - x, y, 31 - y) < 1 ? 168 : 226; if (r < 10) return r > 9 || Math.floor(r) % 3 === 0 ? 92 : 44; if (x > 24 && y > 4 && y < 27 && y % 3 === 0) return 150; return v; });
make('fregio', 64, 32, (x, y) => {               // a shell between two garlands
  const a = Math.atan2(26 - y, x - 32), r = Math.hypot(x - 32, 26 - y), m = Math.min(x, 63 - x, y, 31 - y); if (m < 1) return 168; if (r < 19 && y < 27) return (Math.cos(a * 11) > -.25 ? 244 : 158) - (r > 17 ? 40 : 0); if (r < 22 && y < 28) return 130;
  const w = 17 + Math.sin(x / 3.2) * 5; return Math.abs(y - w) < 2.5 ? 246 : Math.abs(y - w) < 4 ? 150 : 206;
});
make('dentelli', 64, 16, (x, y) => y < 3 ? 240 : x % 8 < 5 ? y > 13 ? 170 : 232 : 120);
make('rosone', 128, 128, (x, y) => {
  const dx = x - 63.5, dy = y - 63.5, r = Math.hypot(dx, dy), a = Math.atan2(dy, dx); if (r > 63) return null; if (r > 52) return (r > 60 || r < 54 ? 190 : 232); const p = Math.abs(((a / Math.PI * 6 + 12.5) % 1) - .5) * r * .52;
  if (r < 10) return r > 8 ? 220 : [150, 60, 60]; if (p < 1.6 || Math.abs(r - 33) < 1.6) return 214; const c = [[60, 92, 150], [160, 62, 52], [196, 150, 60], [70, 120, 92]][(Math.floor((a / Math.PI * 6 + 12)) + (r > 33 ? 1 : 0)) % 4]; return mul(c, 1 + grain(x, y, 161, .16));
});
make('vetrata', 32, 128, (x, y) => { const lead = x % 8 < 1 || y % 12 < 1 || x > 30 || y > 126; if (lead) return 52; const c = [[168, 188, 196], [186, 196, 182], [196, 186, 160], [150, 172, 190]][Math.floor(rnd(x >> 3, Math.floor(y / 12), 165) * 4)]; return mul(c, 1 + grain(x, y, 166, .08)); });

make('pianta', 32, 32, (x, y) => {                // a leafy pot plant with a few red flowers
  const r = Math.hypot((x - 15.5) / 14, (y - 13) / 12); if (y > 24) return Math.abs(x - 15.5) < 1.5 ? [92, 74, 48] : null; if (r > 1 || rnd(x >> 1, y >> 1, 181) < r * .55) return null; const q = rnd(x >> 1, y >> 1, 182); return q > .9 ? [206, 60, 52] : mul([74, 124, 58], .7 + q * .6 - y / 70); });

// ------------------------------------------------------------------ roofs
make('coppi', 64, 64, (x, y) => {                // curved tiles, 2 m
  const c = x >> 3, p = x % 8, row = Math.floor(y / 16), r = y % 16, t = 1 + (rnd(c, row, 171) - .5) * .3 + grain(x, y, 172, .08), v = [.62, .84, 1.04, 1.16, 1.1, .96, .78, .56][p] * (r < 2 ? .7 : r > 13 ? 1.08 : 1); const moss = noise(x, y, 64, 64, 6, 6, 173) > .8; return mul(moss ? [150, 128, 92] : [196, 112, 74], v * t);
});
make('lastrico', 128, 128, (x, y) => { const s = x % 32 < 1 || y % 128 < 1, v = 168 * (1 + (noise(x, y, 128, 128, 6, 6, 175) - .5) * .18 + grain(x, y, 176, .05)) * (s ? .84 : 1); return [v, v * .99, v * .96]; });
make('cotto', 64, 64, (x, y) => { const j = x % 16 < 1 || y % 8 < 1, t = 1 + (rnd(x >> 4, y >> 3, 177) - .5) * .2 + grain(x, y, 178, .06); return mul([186, 110, 78], j ? .74 : t); });

// ------------------------------------------------------------------ streets
function slabs(w, h, rowH, seed, minW, maxW) {   // courses of slabs of different length, as they are laid across a street
  const id = [], joint = []; for (let y = 0, r = 0; y < h; r++) { const rh = Math.min(rowH[r % rowH.length], h - y), cuts = []; let x = Math.floor(rnd(r, 0, seed) * minW); const start = x; while (x < w + start - minW * .6) { cuts.push(x); x += minW + Math.floor(rnd(r, cuts.length, seed + 1) * (maxW - minW)); } for (let k = 0; k < rh; k++) { id[y + k] = []; joint[y + k] = []; for (let q = 0; q < w; q++) { let i = cuts.length - 1; const u = q < cuts[0] ? q + w : q; for (let c = 0; c < cuts.length; c++) if (u >= cuts[c]) i = c; id[y + k][q] = r * 64 + i; joint[y + k][q] = k < 1 || cuts.some(c => c % w === q); } } y += rh; }
  return { id, joint };
}
const bas = slabs(128, 128, [12, 11, 13, 12, 11, 13, 12, 12, 11, 13, 8], 181, 16, 26);
make('basoli', 128, 128, (x, y) => { const i = bas.id[y][x], t = 1 + (rnd(i, 1, 182) - .5) * .24 + (noise(x, y, 128, 128, 20, 20, 183) - .5) * .14 + grain(x, y, 184, .07); return bas.joint[y][x] ? mul([48, 47, 48], 1) : mul([106, 104, 106], t * (y && bas.joint[y - 1][x] ? 1.1 : 1)); });
const pav = slabs(128, 128, [16, 16, 16, 16, 16, 16, 16, 16], 191, 24, 34);
make('marciapiede', 128, 128, (x, y) => { const i = pav.id[y][x], t = 1 + (rnd(i, 1, 192) - .5) * .12 + (noise(x, y, 128, 128, 16, 16, 193) - .5) * .08 + grain(x, y, 194, .05); return pav.joint[y][x] ? [112, 110, 106] : mul([158, 155, 150], t); });
const pia = slabs(128, 128, [18, 14, 18, 14, 18, 14, 18, 14], 201, 22, 38);
make('piazza', 128, 128, (x, y) => { const i = pia.id[y][x], t = 1 + (rnd(i, 1, 202) - .5) * .18 + (noise(x, y, 128, 128, 18, 18, 203) - .5) * .1 + grain(x, y, 204, .05); return pia.joint[y][x] ? [98, 96, 94] : mul([146, 143, 139], t); });
make('asfalto', 128, 128, (x, y) => { const k = Math.abs(noise(x, y, 128, 128, 4, 5, 211) - .5), v = 74 * (1 + (noise(x, y, 128, 128, 4, 4, 212) - .5) * .18 + grain(x, y, 213, .26)) - (k < .006 ? 20 : 0); return [v, v, v * 1.03]; });
make('striscia', 64, 64, (x, y) => { const worn = noise(x, y, 64, 64, 9, 9, 221) * .7 + rnd(x, y, 222) * .3, v = 74 * (1 + grain(x, y, 223, .26)); return worn > .74 ? [v, v, v] : mul([222, 221, 214], 1 + grain(x, y, 224, .06)); });
make('cubetti', 128, 128, (x, y) => { const row = Math.floor(y / 4), ox = (x + (row % 2) * 2) % 128, j = ox % 4 < 1 || y % 4 < 1, t = 1 + (rnd(ox >> 2, row, 231) - .5) * .36 + grain(x, y, 232, .06); return j ? [66, 65, 64] : mul([118, 115, 112], t); });
make('banchina', 128, 128, (x, y) => { const j = x % 64 < 1 || y % 32 < 1, t = 1 + (rnd(x >> 6, y >> 5, 241) - .5) * .12 + (noise(x, y, 128, 128, 10, 10, 242) - .5) * .16 + grain(x, y, 243, .06); return mul([150, 144, 134], j ? .68 : t); });
make('scala_pietra', 64, 64, (x, y) => 128 * (1 + (noise(x, y, 64, 64, 8, 8, 251) - .5) * .12 + grain(x, y, 252, .08)) * (x % 32 < 1 ? .7 : 1));
make('ghiaia', 64, 64, (x, y) => { const a = rnd(x >> 1, y >> 1, 261), v = 108 + a * 62 + grain(x, y, 262, 22); return [v, v * .97, v * .92]; });

if (process.argv[2]) {                           // a contact sheet to look at
  const W = 1180; let x = 6, y = 6, row = 0; const put = [];
  for (const [n, t] of Object.entries(all)) { if (x + t.w * 2 + 6 > W) { x = 6; y += row + 6; row = 0; } put.push([x, y, t]); x += t.w * 2 + 6; row = Math.max(row, t.h * 2); }
  const H = y + row + 6, px = Buffer.alloc(W * H * 4); for (let i = 0; i < W * H; i++) px.set([120, 150, 190, 255], i * 4);
  for (const [a, b, t] of put) for (let j = 0; j < t.h * 2; j++) for (let i = 0; i < t.w * 2; i++) { const k = ((j >> 1) * t.w + (i >> 1)) * 4, o = ((b + j) * W + a + i) * 4, q = t.px[k + 3] / 255; for (let c = 0; c < 3; c++) px[o + c] = t.px[k + c] * q + px[o + c] * (1 - q); }
  fs.writeFileSync(process.argv[2], encode(W, H, px));
}
console.log(Object.keys(all).length, 'textures');
