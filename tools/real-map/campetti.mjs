// Real basketball, volleyball and tennis courts (c) OpenStreetMap contributors, ODbL 1.0: centre, direction of the long side and size, only where the block map has level free ground.
// Usage: node campetti.mjs <osm tile dir> <real_map dir> <out.json>
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path';
import { X, Z, x0, z0, x1, z1 } from './area.mjs';
// sport in the map, key in the file, least and greatest length and width kept
const KINDS = [['basket', 'campetti', 12, 8, 26, 14], ['volley', 'pallavolo', 17, 8.5, 18, 9], ['tennis', 'tennis', 23, 10.5, 36, 18]];
const [osm, dir, out] = process.argv.slice(2), tiles = new Map(), C = 1 << 20;
function tile(tx, tz) {
  const k = tx + '_' + tz; if (tiles.has(k)) return tiles.get(k);
  const f = path.join(dir, `t_${k}.gz`); if (!fs.existsSync(f)) { tiles.set(k, null); return null; }
  const b = zlib.gunzipSync(fs.readFileSync(f)); let p = 4; const u = () => { const v = b.readInt32BE(p); p += 4; return v; };
  const n = u(), json = JSON.parse(b.toString('utf8', p, p + n)); p += n;
  const pal = []; for (let i = u(); i > 0; i--) pal.push(u());
  const items = json.furniture.map(f => [f[1], f[2]]); for (let i = u(); i > 0; i--) { items.push([(tx << 10) + b.readUInt16BE(p), (tz << 10) + b.readUInt16BE(p + 2)]); p += 5; }
  const a = i => b.subarray(p + i * C, p + i * C + C), busy = new Uint8Array(C);
  for (const [x, z] of items) if (x >> 10 === tx && z >> 10 === tz) busy[(z & 1023) << 10 | x & 1023] = 1;
  const t = { s: a(0), lo: a(1), hi: a(2), il: a(3), ih: a(4), wall: a(5), pal, busy }; tiles.set(k, t); return t;
}
const cell = (x, z) => { const t = tile(x >> 10, z >> 10); if (!t) return { s: 1, g: 0, b: 0, busy: 0 }; const i = (z & 1023) << 10 | x & 1023; return { s: t.s[i], g: t.lo[i] | t.hi[i] << 8, b: t.pal[t.il[i] | t.ih[i] << 8], busy: t.busy[i] }; };
const nodes = new Map(), ways = new Map();
for (const f of fs.readdirSync(osm)) if (f.endsWith('.gz')) for (const e of JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(osm, f))))) {
  if (e.type === 'node') nodes.set(e.id, e);
  else if (e.type === 'way' && /basket|volley|tennis/.test((e.tags?.sport || '').replace('table_tennis', '')) && e.tags.location !== 'roof' && !e.tags.building) ways.set(e.id, e);
}
const taken = [], result = {};
for (const [sport, key, minL, minW, maxL, maxW] of KINDS) {
const courts = [], why = {};
for (const w of ways.values()) {
  if (!w.tags.sport.replace('table_tennis', '').includes(sport)) continue;
  const pts = w.nodes.map(n => nodes.get(n)).filter(Boolean).map(n => [X(n.lon), Z(n.lat)]); if (pts.length < 4) { why.nodes = (why.nodes || 0) + 1; continue; }
  // smallest rectangle around the outline
  let best = null;
  for (let i = 1; i < pts.length; i++) { const a = Math.atan2(pts[i][1] - pts[i - 1][1], pts[i][0] - pts[i - 1][0]), c = Math.cos(a), s = Math.sin(a); let ul = 1e9, uh = -1e9, vl = 1e9, vh = -1e9;
    for (const [x, z] of pts) { const u = x * c + z * s, v = -x * s + z * c; ul = Math.min(ul, u); uh = Math.max(uh, u); vl = Math.min(vl, v); vh = Math.max(vh, v); }
    const area = (uh - ul) * (vh - vl); if (!best || area < best.area) { const u = (ul + uh) / 2, v = (vl + vh) / 2; best = { area, x: u * c - v * s, z: u * s + v * c, a, l: uh - ul, w: vh - vl }; } }
  if (best.w > best.l) { [best.w, best.l] = [best.l, best.w]; best.a += Math.PI / 2; }
  best.a = Math.atan2(Math.sin(best.a), Math.cos(best.a)); if (best.a > Math.PI / 2) best.a -= Math.PI; if (best.a <= -Math.PI / 2) best.a += Math.PI;
  const bad = r => { why[r] = (why[r] || 0) + 1; };
  if (best.l < minL || best.w < minW) { bad('small'); continue; } if (best.x < x0 + 60 || best.x > x1 - 60 || best.z < z0 + 60 || best.z > z1 - 60) { bad('out'); continue; }
  const L = Math.min(maxL, best.l - (sport === 'basket' ? 1 : 0)), H = Math.min(maxW, best.w - (sport === 'basket' ? 1 : 0)), c = Math.cos(best.a), s = Math.sin(best.a), levels = new Map(); let built = 0, busy = 0, n = 0; const surf = {};
  for (let u = -L / 2; u <= L / 2; u += .5) for (let v = -H / 2; v <= H / 2; v += .5) { const q = cell(Math.floor(best.x + u * c - v * s), Math.floor(best.z + u * s + v * c)); n++; if (q.b) built++; if (q.busy) busy++; levels.set(q.g, (levels.get(q.g) || 0) + 1); surf[q.s] = (surf[q.s] || 0) + 1; }
  const [g, count] = [...levels].sort((a, b) => b[1] - a[1])[0];
  if (built) { bad('built'); continue; } if (count < n * .999) { bad('slope'); if (process.env.V) console.log(Math.round(best.x), Math.round(best.z), 'slope', count / n, JSON.stringify([...levels])); continue; } if (busy) { bad('busy'); continue; }
  if (taken.some(o => Math.hypot(o[0] - best.x, o[1] - best.z) < 12)) { bad('double'); continue; }
  taken.push([best.x, best.z]); courts.push([+best.x.toFixed(1), +best.z.toFixed(1), +(best.a * 180 / Math.PI).toFixed(1), +L.toFixed(1), +H.toFixed(1)]); if (process.env.V) console.log(courts.at(-1).join(' '), JSON.stringify(surf), w.id, JSON.stringify(w.tags));
}
result[key] = courts; console.log(key, courts.length, 'kept', JSON.stringify(why));
}
if (out) fs.writeFileSync(out, JSON.stringify(result));
