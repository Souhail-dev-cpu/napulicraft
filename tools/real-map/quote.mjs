// Height of the paving and free space around every point of the street graph, so that routes are planned without opening the map tiles.
// Usage: node quote.mjs <real_map dir>    Reads strade.gz, city.gz and the tiles, writes quote.gz:
// int 0x51554f54, int nodes, then short height[nodes], byte clear[nodes] (quarters of a metre, 60 at most)
import fs from 'node:fs'; import path from 'node:path'; import zlib from 'node:zlib';
const dir = process.argv[2], read = f => zlib.gunzipSync(fs.readFileSync(path.join(dir, f)));
const city = JSON.parse(read('city.gz')), roads = read('strade.gz'), N = roads.readInt32BE(4);
const X = new Int16Array(N), Z = new Int16Array(N);
for (let i = 0; i < N; i++) { X[i] = roads.readInt16BE(12 + i * 4); Z[i] = roads.readInt16BE(14 + i * 4); }
const tiles = new Map(), C = 1048576;
function tile(tx, tz) {
  const k = tx + '_' + tz;
  if (tiles.has(k)) { const t = tiles.get(k); tiles.delete(k); tiles.set(k, t); return t; }
  let t = null;
  if (fs.existsSync(path.join(dir, `t_${k}.gz`))) {
    const b = read(`t_${k}.gz`); let o = 4;
    const int = () => { o += 4; return b.readInt32BE(o - 4); };
    const n = int(), json = JSON.parse(b.toString('utf8', o, o + n)); o += n;
    const pal = []; for (let j = int(); j > 0; j--) pal.push(int());
    o += 4 + b.readInt32BE(o) * 5;
    const a = {}; for (const f of ['s', 'lo', 'hi', 'il', 'ih']) { a[f] = b.subarray(o, o + C); o += C; }
    const solid = new Uint8Array(C);
    for (const f of json.furniture) if (f[0] !== 'targa_via') solid[(f[2] - tz * 1024) * 1024 + f[1] - tx * 1024] = 1;
    t = { pal, solid, ...a };
  }
  tiles.set(k, t); if (tiles.size > 12) tiles.delete(tiles.keys().next().value);
  return t;
}
const BLOCKED = new Set([1, 5, 12, 14, 16, 17]);
const order = [...Array(N).keys()].sort((a, b) => (Z[a] >> 10) - (Z[b] >> 10) || (X[a] >> 10) - (X[b] >> 10));
const H = new Int16Array(N), R = new Uint8Array(N), ring = [];
for (let a = -9; a <= 9; a++) for (let b = -9; b <= 9; b++) ring.push([a, b, Math.hypot(Math.max(0, Math.abs(a) - .5), Math.max(0, Math.abs(b) - .5))]);
ring.sort((p, q) => p[2] - q[2]);
for (const i of order) {
  const t = tile(X[i] >> 10, Z[i] >> 10); if (!t) continue;
  const at = (X[i] & 1023) + (Z[i] & 1023) * 1024, id = t.pal[t.il[at] | t.ih[at] << 8];
  H[i] = id && city.buildings[id - 1][5] === 'galleria' ? city.buildings[id - 1][0] : t.lo[at] | t.hi[at] << 8;
  let clear = 9;
  for (const [a, b, d] of ring) {
    const x = X[i] + a, z = Z[i] + b, u = tile(x >> 10, z >> 10); if (!u) continue;
    const c = (x & 1023) + (z & 1023) * 1024;
    if (u.pal[u.il[c] | u.ih[c] << 8] || u.solid[c] || BLOCKED.has(u.s[c])) { clear = d; break; }
  }
  R[i] = Math.round(clear * 4);
}
const out = Buffer.alloc(8 + N * 3); out.writeInt32BE(0x51554f54, 0); out.writeInt32BE(N, 4);
for (let i = 0; i < N; i++) { out.writeInt16BE(H[i], 8 + i * 2); out[8 + N * 2 + i] = R[i]; }
fs.writeFileSync(path.join(dir, 'quote.gz'), zlib.gzipSync(out, { level: 9 }));
const hist = Array(10).fill(0); for (const r of R) hist[r >> 2]++;
console.log(N, 'points; metres of free space', hist.join(' '));
