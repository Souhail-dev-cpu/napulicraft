// Height of the paving and free space around every point of the street graph, so that routes are planned without opening the map tiles.
// Usage: node quote.mjs <real_map dir>    Reads strade.gz, city.gz and the tiles, writes quote.gz:
// int 0x51554f54, int nodes, then short height[nodes], byte clear[nodes] (quarters of a metre,
// bit 7 marks a surveyed bridge or tunnel elevation, independent of the surface underneath).
import fs from 'node:fs'; import path from 'node:path'; import zlib from 'node:zlib';
import { byTile, index } from './packed.mjs';
const dir = process.argv[2], read = f => zlib.gunzipSync(fs.readFileSync(path.join(dir, f)));
const city = JSON.parse(read('city.gz')), roads = read('strade.gz'), N = roads.readInt32BE(4);
const X = new Int16Array(N), Z = new Int16Array(N);
for (let i = 0; i < N; i++) { X[i] = roads.readInt16BE(12 + i * 4); Z[i] = roads.readInt16BE(14 + i * 4); }
const lanes = byTile(read('corsie.gz')), works = read('opere.gz'), decks = new Map(), bores = new Map();
for (let n=works.readUInt32BE(), i=4; n>0; n--) {
  const x=works.readInt16BE(i)*16, z=works.readInt16BE(i+2)*16, count=works.readUInt16BE(i+4);
  i+=6;
  for (let k=0;k<count;k++,i+=4) {
    const v=works.readUInt32BE(i);
    if (v&2) continue;
    const key=index(x+(v>>>28), z+(v>>>24&15));
    (v&1 ? bores : decks).set(key,(v>>>14&1023)-32);
  }
}
const layer = new Uint8Array(N);
for (let i=12+4*N;i<roads.length;i+=9) {
  const flags=roads[i+8]&48;
  layer[roads.readUInt32BE(i)] |= flags;
  layer[roads.readUInt32BE(i+4)] |= flags;
}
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
    const trees = int(), solid = new Uint8Array(C);
    for (let i=0;i<trees;i++,o+=5) solid[b.readUInt16BE(o)+b.readUInt16BE(o+2)*1024]=1;
    const a = {}; for (const f of ['s', 'lo', 'hi', 'il', 'ih']) { a[f] = b.subarray(o, o + C); o += C; }
    for (const f of json.furniture) if (f[0] !== 'targa_via') solid[(f[2] - tz * 1024) * 1024 + f[1] - tx * 1024] = 1;
    const edits=lanes.get(k);
    if (edits) for (let i=0;i<edits.length;i+=4) {
      const v=edits.readUInt32BE(i), c=v>>>8, code=v&255;
      if (code>=128) a.s[c]=code&127;
      else {
        solid[c]=0;
        if (code!==60) solid[c+Math.floor(code/11)-5+(code%11-5)*1024]=1;
      }
    }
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
  if (layer[i]) {
    const road = layer[i]&32 ? bores : decks;
    const h = road.get(index(X[i],Z[i]));
    if (h!==undefined) {
      H[i]=h;
      const edge=ring.find(([a,b])=>Math.abs((road.get(index(X[i]+a,Z[i]+b)) ?? Infinity)-h)>3);
      R[i]=128 | Math.round(Math.min(9,edge?.[2] ?? 9)*4);
      continue;
    }
  }
  let clear = 9;
  for (const [a, b, d] of ring) {
    const x = X[i] + a, z = Z[i] + b, u = tile(x >> 10, z >> 10); if (!u) continue;
    const c = (x & 1023) + (z & 1023) * 1024;
    if (u.pal[u.il[c] | u.ih[c] << 8] || u.solid[c] || BLOCKED.has(u.s[c])) { clear = d; break; }
  }
  R[i] = Math.round(Math.min(9,clear) * 4);
}
const out = Buffer.alloc(8 + N * 3); out.writeInt32BE(0x51554f54, 0); out.writeInt32BE(N, 4);
for (let i = 0; i < N; i++) { out.writeInt16BE(H[i], 8 + i * 2); out[8 + N * 2 + i] = R[i]; }
fs.writeFileSync(path.join(dir, 'quote.gz'), zlib.gzipSync(out, { level: 9 }));
const hist = Array(10).fill(0); for (const r of R) hist[(r&127) >> 2]++;
console.log('Nodes on separate decks',R.filter(r=>r&128).length,'of',layer.filter(Boolean).length);
console.log(N, 'points; metres of free space', hist.join(' '));
