// Real petrol stations (c) OpenStreetMap contributors, ODbL 1.0, moved to the nearest level forecourt of the block map; plus kerb posts for the speed cameras.
// Usage: node distributori.mjs <osm list: fuel|x|z|...> <real_map dir> <out.json>
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path';
import { X, Z, x0, z0, x1, z1 } from './area.mjs';
const [list, dir, out] = process.argv.slice(2), tiles = new Map(), C = 1 << 20;
function tile(tx, tz) {
  const k = tx + '_' + tz; if (tiles.has(k)) return tiles.get(k);
  const f = path.join(dir, `t_${k}.gz`); if (!fs.existsSync(f)) { tiles.set(k, null); return null; }
  const b = zlib.gunzipSync(fs.readFileSync(f)); let p = 4; const u = () => { const v = b.readInt32BE(p); p += 4; return v; };
  const n = u(), json = JSON.parse(b.toString('utf8', p, p + n)); p += n;
  const pal = []; for (let i = u(); i > 0; i--) pal.push(u());
  const items = json.furniture.map(f => [f[1], f[2]]); for (let i = u(); i > 0; i--) { items.push([(tx << 10) + b.readUInt16BE(p), (tz << 10) + b.readUInt16BE(p + 2)]); p += 5; }
  const a = i => b.subarray(p + i * C, p + i * C + C), busy = new Uint8Array(C);
  for (const [x, z] of items) for (let dx = -1; dx < 2; dx++) for (let dz = -1; dz < 2; dz++) if (x + dx >> 10 === tx && z + dz >> 10 === tz) busy[(z + dz & 1023) << 10 | x + dx & 1023] = 1;
  const t = { s: a(0), lo: a(1), hi: a(2), il: a(3), ih: a(4), wall: a(5), pal, busy }; tiles.set(k, t); return t;
}
const cell = (x, z) => { const t = tile(x >> 10, z >> 10); if (!t) return { s: 1, g: 0, b: 0, w: 0, busy: 0 }; const i = (z & 1023) << 10 | x & 1023; return { s: t.s[i], g: t.lo[i] | t.hi[i] << 8, b: t.pal[t.il[i] | t.ih[i] << 8], w: t.wall[i] & 15, busy: t.busy[i] }; };
const ROAD = 2, road = s => s === 2 || s === 10 || s === 9, FREE = new Set([0, 3, 4, 6, 7, 13]);
function fit(x, z, d, w, deep, room) {
  const fx = d === 1 ? 1 : d === 3 ? -1 : 0, fz = d === 2 ? 1 : d === 0 ? -1 : 0, rx = -fz, rz = fx, g = cell(x, z).g;
  for (let u = -(w >> 1) - room; u <= (w >> 1) + room; u++) for (let v = 0; v < deep + room; v++) { const c = cell(x + rx * u - fx * v, z + rz * u - fz * v); if (c.b) return false; if (Math.abs(u) <= w >> 1 && v < deep && (!FREE.has(c.s) || c.g !== g || c.busy)) return false; }
  let hit = 0; for (let k = 1; k <= 4; k++) { const c = cell(x + fx * k, z + fz * k); if (c.b || c.s === 1 || Math.abs(c.g - g) > 1) return false; if (road(c.s)) { hit = k; break; } }
  if (!hit) return false; for (let k = 0; k < 3; k++) if (!road(cell(x + fx * (hit + k), z + fz * (hit + k)).s)) return false; return true;
}
const stations = []; let no = 0;
for (const l of fs.readFileSync(list, 'utf8').split('\n')) {
  const p = l.trim().split('|'); if (p[0] !== 'fuel') continue; const px = +p[1], pz = +p[2]; let best = null;
  for (const [w, deep, room, reach] of [[9, 5, 1, 24], [7, 4, 1, 28], [5, 3, 1, 32]]) { for (let r = 0; r <= reach && !best; r++) for (let dx = -r; dx <= r && !best; dx++) for (let dz = -r; dz <= r && !best; dz += Math.abs(dx) === r ? 1 : 2 * r) for (let d = 0; d < 4; d++) if (fit(px + dx, pz + dz, d, w, deep, room)) { best = [px + dx, pz + dz, d, w]; break; } if (best) break; }
  if (!best) { no++; continue; } if (stations.some(s => Math.hypot(s[0] - best[0], s[1] - best[1]) < 30)) continue; stations.push(best);
}
const wanted = [['Via Marina', 40.8465, 14.2650], ['Via Caracciolo', 40.8325, 14.2300], ['Viale Kennedy', 40.8205, 14.1880], ['Via Argine', 40.8530, 14.3240], ['Corso Lucci', 40.8505, 14.2740], ['Corso Secondigliano', 40.8900, 14.2650], ['Via Foria', 40.8575, 14.2600], ['Viale Colli Aminei', 40.8670, 14.2450], ['Via Diocleziano', 40.8180, 14.1830], ['Via Cinthia', 40.8330, 14.1910], ['Via Posillipo', 40.8160, 14.2090], ['Corso Malta', 40.8640, 14.2790]];
const cameras = [];
for (const [name, la, lo] of wanted) {
  const px = Math.round(X(lo)), pz = Math.round(Z(la)); let best = null;
  for (let r = 0; r <= 140 && !best; r++) for (let dx = -r; dx <= r && !best; dx++) for (let dz = -r; dz <= r && !best; dz += Math.abs(dx) === r ? 1 : 2 * r) {
    const x = px + dx, z = pz + dz, c = cell(x, z); if (c.b || c.busy || !(c.s === 3 || c.s === 0 || c.s === 6)) continue;
    for (let a = 0; a < 24 && !best; a++) { // the carriageway runs along (sx,sz), its middle 4 m to the side of the post
      const t = a * Math.PI / 12, sx = Math.sin(t), sz = Math.cos(t), nx = sz, nz = -sx; let ok = true, slope = 0;
      if (!road(cell(Math.round(x + nx * 2), Math.round(z + nz * 2)).s) || !road(cell(Math.round(x + nx * 6), Math.round(z + nz * 6)).s)) continue;
      for (let k = -70; k <= 70 && ok; k += 2) { const q = cell(Math.round(x + nx * 4 + sx * k), Math.round(z + nz * 4 + sz * k)); if (!road(q.s) || q.b) ok = false; slope = Math.max(slope, Math.abs(q.g - c.g)); }
      if (ok && slope <= 4) best = [name, x, z, Math.round(a * 15)];
    }
  }
  console.log(name, best); if (best) cameras.push(best);
}
console.log('distributori', stations.length, 'senza posto', no, 'misure', [9, 7, 5].map(w => w + ':' + stations.filter(s => s[3] === w).length).join(' '));
fs.writeFileSync(out, JSON.stringify({ stations, cameras }));
