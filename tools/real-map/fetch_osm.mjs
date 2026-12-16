// Cuts the mapped area out of the Geofabrik extract of southern Italy, one file per 1024 m tile with a margin.
// (c) OpenStreetMap contributors, ODbL 1.0
// Usage: curl -L -o sud.osm.pbf https://download.geofabrik.de/europe/italy/sud-latest.osm.pbf
//        node --max-old-space-size=6000 fetch_osm.mjs sud.osm.pbf <tiles dir>
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { x0, x1, z0, z1, X, Z, LAT, LON, TILE, TX0, TX1, TZ0, TZ1 } from './area.mjs';
const [file, out] = process.argv.slice(2), MARGIN = 384, WIDE = 2500;
const W = LON(x0 - WIDE), E = LON(x1 + WIDE), N = LAT(z0 - WIDE), So = LAT(z1 + WIDE);

// ---- just enough protocol buffers
class R {
  constructor(b, p = 0, e = b.length) { this.b = b; this.p = p; this.e = e; }
  get more() { return this.p < this.e; }
  u() { let v = 0, m = 1, c; do { c = this.b[this.p++]; v += (c & 127) * m; m *= 128; } while (c > 127); return v; }
  s() { const v = this.u(); return v % 2 ? -(v + 1) / 2 : v / 2; }
  sub() { const n = this.u(), r = new R(this.b, this.p, this.p + n); this.p += n; return r; }
  bytes() { const n = this.u(), r = this.b.subarray(this.p, this.p + n); this.p += n; return r; }
  skip(w) { if (w === 0) this.u(); else if (w === 1) this.p += 8; else if (w === 2) { const n = this.u(); this.p += n; } else this.p += 4; }
  each(f) { while (this.more) { const k = this.u(), w = k & 7; if (!f(k >>> 3, w)) this.skip(w); } }
}
const nodes = new Map(), ways = new Map(), rels = [];
function block(b) {
  const st = [], groups = []; let gran = 100, la0 = 0, lo0 = 0;
  const r = new R(b);
  r.each(k => {
    if (k === 1) { r.sub().eachString(st); return true; }
    if (k === 2) { groups.push(r.sub()); return true; }
    if (k === 17) { gran = r.u(); return true; } if (k === 19) { la0 = r.u(); return true; } if (k === 20) { lo0 = r.u(); return true; }
    return false;
  });
  const str = i => typeof st[i] === 'string' ? st[i] : (st[i] = st[i].toString('utf8'));
  for (const g of groups) g.each(k => {
    if (k === 2) { dense(g.sub()); return true; } if (k === 3) { way(g.sub()); return true; } if (k === 4) { relation(g.sub()); return true; } return false;
  });
  function dense(d) {
    let ids, lat, lon, kv; d.each(k => { if (k === 1) ids = d.sub(); else if (k === 8) lat = d.sub(); else if (k === 9) lon = d.sub(); else if (k === 10) kv = d.sub(); else return false; return true; });
    let id = 0, la = 0, lo = 0;
    while (ids.more) {
      id += ids.s(); la += lat.s(); lo += lon.s();
      const a = (la0 + gran * la) * 1e-9, o = (lo0 + gran * lo) * 1e-9, hit = a > So && a < N && o > W && o < E;
      let tags; if (kv?.more) for (let i; (i = kv.u());) { const v = kv.u(); if (hit) (tags ??= {})[str(i)] = str(v); }
      if (hit) nodes.set(id, { type: 'node', id, lat: +a.toFixed(7), lon: +o.toFixed(7), tags });
    }
  }
  function tagged(o, K, V) { if (!K) return; o.tags = {}; while (K.more) o.tags[str(K.u())] = str(V.u()); }
  function way(w) {
    const o = { type: 'way', id: 0, nodes: [] }; let K, V;
    w.each(k => { if (k === 1) o.id = w.u(); else if (k === 2) K = w.sub(); else if (k === 3) V = w.sub(); else if (k === 8) { const r = w.sub(); let n = 0; while (r.more) { n += r.s(); o.nodes.push(n); } } else return false; return true; });
    if (!o.nodes.some(n => nodes.has(n))) return;
    tagged(o, K, V); ways.set(o.id, o);
  }
  function relation(w) {
    const o = { type: 'relation', id: 0, members: [] }; let K, V, L, I, T;
    w.each(k => { if (k === 1) o.id = w.u(); else if (k === 2) K = w.sub(); else if (k === 3) V = w.sub(); else if (k === 8) L = w.sub(); else if (k === 9) I = w.sub(); else if (k === 10) T = w.sub(); else return false; return true; });
    tagged(o, K, V); if (o.tags?.type !== 'multipolygon' && !o.tags?.building) return;
    let id = 0; while (I?.more) { id += I.s(); const role = str(L.u()), t = T.u(); if (t === 1) o.members.push({ type: 'way', ref: id, role }); }
    if (o.members.some(m => ways.has(m.ref))) rels.push(o);
  }
}
R.prototype.eachString = function (st) { this.each(k => { if (k === 1) { st.push(this.bytes()); return true; } return false; }); };

const fd = fs.openSync(file, 'r'), size = fs.fstatSync(fd).size; let pos = 0, count = 0;
const read = n => { const b = Buffer.allocUnsafe(n); fs.readSync(fd, b, 0, n, pos); pos += n; return b; };
while (pos < size) {
  const h = new R(read(read(4).readUInt32BE(0))); let type = '', len = 0;
  h.each(k => { if (k === 1) type = h.bytes().toString(); else if (k === 3) len = h.u(); else return false; return true; });
  const b = new R(read(len)); if (type !== 'OSMData') continue;
  let data; b.each(k => { if (k === 1) data = b.bytes(); else if (k === 3) data = zlib.inflateSync(b.bytes()); else return false; return true; });
  block(data); if (++count % 1000 === 0) console.log('blocks', count, (100 * pos / size).toFixed(0) + '%', nodes.size, ways.size, rels.length);
}
console.log('nodes', nodes.size, 'ways', ways.size, 'relations', rels.length);

// ---- tiles
const boxOf = list => { let a = Infinity, b = -Infinity, c = Infinity, d = -Infinity; for (const n of list) { const q = nodes.get(n); if (!q) continue; const x = X(q.lon), z = Z(q.lat); a = Math.min(a, x); b = Math.max(b, x); c = Math.min(c, z); d = Math.max(d, z); } return [a, b, c, d]; };
const tiles = new Map();
const over = ([a, b, c, d], f) => { for (let tx = TX0; tx < TX1; tx++) for (let tz = TZ0; tz < TZ1; tz++) { const X0 = tx * TILE - MARGIN, Z0 = tz * TILE - MARGIN, L = TILE + 2 * MARGIN; if (b >= X0 && a < X0 + L && d >= Z0 && c < Z0 + L) f(tx + '_' + tz); } };
const tile = k => { let t = tiles.get(k); if (!t) tiles.set(k, t = { n: new Set(), w: new Set(), r: [] }); return t; };
for (const n of nodes.values()) if (n.tags) { const x = X(n.lon), z = Z(n.lat); over([x, x, z, z], k => tile(k).n.add(n.id)); }
for (const w of ways.values()) over(w.box = boxOf(w.nodes), k => tile(k).w.add(w.id));
for (const r of rels) {
  const m = r.members.map(q => ways.get(q.ref)).filter(Boolean), b = [Math.min(...m.map(w => w.box[0])), Math.max(...m.map(w => w.box[1])), Math.min(...m.map(w => w.box[2])), Math.max(...m.map(w => w.box[3]))];
  over(b, k => { const t = tile(k); t.r.push(r); for (const w of m) t.w.add(w.id); });
}
fs.mkdirSync(out, { recursive: true });
const coast = [...ways.values()].filter(w => w.tags?.natural === 'coastline').map(w => w.nodes.map(i => nodes.get(i)).filter(Boolean).map(q => [X(q.lon), Z(q.lat)]));
fs.writeFileSync(path.join(out, 'coast.json'), JSON.stringify(coast));
for (const [k, t] of tiles) {
  for (const w of t.w) for (const n of ways.get(w).nodes) if (nodes.has(n)) t.n.add(n);
  const all = [...[...t.n].map(i => nodes.get(i)), ...[...t.w].map(i => { const { box, ...w } = ways.get(i); return w; }), ...t.r];
  fs.writeFileSync(path.join(out, k + '.json.gz'), zlib.gzipSync(JSON.stringify(all), { level: 3 }));
}
console.log('tiles', tiles.size, 'coast lines', coast.length);
