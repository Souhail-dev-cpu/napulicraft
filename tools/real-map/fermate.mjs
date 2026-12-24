// Where the public transport of the game stops: the kerb, and for the metro a free patch of pavement for the lift.
// Usage: node fermate.mjs <real_map dir>    Reads luoghi.json, strade.gz, quote.gz and the tiles, writes fermate.json
import fs from 'node:fs'; import path from 'node:path'; import zlib from 'node:zlib';
const dir = process.argv[2], read = f => zlib.gunzipSync(fs.readFileSync(path.join(dir, f)));
const P = JSON.parse(fs.readFileSync(path.join(dir, 'luoghi.json'))).points, SEA = 62;
const METRO = new Set('scampia_m1 chiaiano frullone colli_aminei policlinico rione_alto montedonzelli medaglie vanvitelli quattro_giornate salvator_rosa materdei mann dante toledo_metro municipio universita duomo_metro garibaldi direzionale mostra_metro augusto lala mergellina_metro arco_mirelli san_pasquale chiaia_metro'.split(' '));
const roads = read('strade.gz'), N = roads.readInt32BE(4), E = roads.readInt32BE(8), quote = read('quote.gz');
const X = i => roads.readInt16BE(12 + i * 4), Z = i => roads.readInt16BE(14 + i * 4), clear = i => (quote[8 + N * 2 + i]&127) / 4;
const net = Array.from({ length: N }, () => []);
for (let i = 0, o = 12 + N * 4; i < E; i++, o += 9) if (roads[o + 8] & 1) { const a = roads.readInt32BE(o), b = roads.readInt32BE(o + 4); net[a].push(b); net[b].push(a); }
let main = []; { const seen = new Uint8Array(N); for (let s = 0; s < N; s++) if (!seen[s] && net[s].length) { const part = [s]; seen[s] = 1; for (let i = 0; i < part.length; i++) for (const n of net[part[i]]) if (!seen[n]) { seen[n] = 1; part.push(n); } if (part.length > main.length) main = part; } }
const tiles = new Map(), C = 1048576;
function tile(tx, tz) {
  const k = tx + '_' + tz; if (tiles.has(k)) return tiles.get(k);
  let t = null;
  if (fs.existsSync(path.join(dir, `t_${k}.gz`))) {
    const b = read(`t_${k}.gz`); let o = 4; const int = () => { o += 4; return b.readInt32BE(o - 4); };
    const n = int(), json = JSON.parse(b.toString('utf8', o, o + n)); o += n;
    const pal = []; for (let j = int(); j > 0; j--) pal.push(int());
    const solid = new Uint8Array(C), put = (x, z, r) => { for (let a = -r; a <= r; a++) for (let c = -r; c <= r; c++) if (x + a >= 0 && z + c >= 0 && x + a < 1024 && z + c < 1024) solid[(z + c) * 1024 + x + a] = 1; };
    for (const f of json.furniture) put(f[1] - tx * 1024, f[2] - tz * 1024, f[0] === 'targa_via' ? 0 : 1);
    for (let j = int(); j > 0; j--, o += 5) put(b.readUInt16BE(o), b.readUInt16BE(o + 2), 1);
    const a = {}; for (const f of ['s', 'lo', 'hi', 'il', 'ih']) { a[f] = b.subarray(o, o + C); o += C; }
    t = { pal, solid, ...a };
  }
  tiles.set(k, t); if (tiles.size > 10) tiles.delete(tiles.keys().next().value);
  return t;
}
const at = (x, z) => { const t = tile(x >> 10, z >> 10); if (!t) return { s: 1, g: 0, id: 0, solid: 1 }; const c = (x & 1023) + (z & 1023) * 1024; return { s: t.s[c], g: t.lo[c] | t.hi[c] << 8, id: t.pal[t.il[c] | t.ih[c] << 8], solid: t.solid[c] }; };
const FOOT = new Set([0, 3, 7, 11]), LOOSE = new Set([0, 3, 4, 6, 7, 11]);
const free = (x, z, kinds) => { const a = at(x, z); return !a.id && !a.solid && kinds.has(a.s); };
const around = (x, z, r) => { const l = []; for (let a = -r; a <= r; a++) for (let b = -r; b <= r; b++) { const d = Math.hypot(a, b); if (d <= r) l.push([x + a, z + b, d]); } return l.sort((p, q) => p[2] - q[2]); };
const out = {}, bad = [];
for (const [key, p] of Object.entries(P)) {
  if (!key.startsWith('luogo_')) continue;
  const id = key.slice(6), [px, , pz] = p;
  // a street with room for a bus, if there is one a few steps further
  let street = -1, best = 1e9;
  for (const n of main) { const d = Math.hypot(X(n) - px, Z(n) - pz); if (d > best + 60) continue; const s = d + (clear(n) < 3.5 ? 40 : 0); if (s < best) { best = s; street = n; } }
  const sx = X(street), sz = Z(street), roadAway = (x, z) => net[street].concat(street).reduce((m, n) => { const ax = sx, az = sz, dx = X(n) - ax, dz = Z(n) - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz || 1))); return Math.min(m, Math.hypot(x - ax - t * dx, z - az - t * dz)); }, 99);
  // where the paving rises by half a block (halfStep in RealNaplesGenerator) one stands a cell higher
  const half = (x, z) => Math.max(...[[1, 0], [-1, 0], [0, 1], [0, -1]].map(([a, b]) => at(x + a, z + b)).filter(n => !n.id && n.s !== 1).map(n => n.g), 0) === at(x, z).g + 1 && ![6, 14, 15].includes(at(x, z).s);
  const height = (x, z) => SEA + at(x, z).g + (half(x, z) ? 2 : 1), level = at(sx, sz).g;
  let lift = null;
  if (METRO.has(id)) {
    const near = main.filter(n => Math.hypot(X(n) - px, Z(n) - pz) < 110);
    const lines = near.flatMap(a => net[a].map(b => [X(a), Z(a), X(b), Z(b)]));
    const away = (x, z) => lines.reduce((m, [ax, az, bx, bz]) => { const dx = bx - ax, dz = bz - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz || 1))); return Math.min(m, Math.hypot(x - ax - t * dx, z - az - t * dz)); }, 99);
    const spot = around(px, pz, 80).find(([x, z]) => { const g = at(x, z).g; for (let a = -2; a <= 3; a++) for (let b = -4; b <= 2; b++) if (!free(x + a, z + b, LOOSE) || at(x + a, z + b).g !== g) return false; return away(x, z) >= 5; });
    if (spot) lift = [spot[0], height(spot[0], spot[1]), spot[1]]; else bad.push(id);
  }
  const taken = (x, z) => lift && x >= lift[0] - 3 && x <= lift[0] + 4 && z >= lift[2] - 5 && z <= lift[2] + 3;
  const kerb = kinds => around(sx, sz, 13).find(([x, z]) => roadAway(x, z) >= 3 && !taken(x, z) && free(x, z, kinds) && free(x + 1, z, kinds) && free(x, z + 1, kinds) && Math.abs(at(x, z).g - level) <= 2);
  const k = kerb(FOOT) || kerb(LOOSE) || around(sx, sz, 8).find(([x, z]) => roadAway(x, z) >= 2 && !taken(x, z) && !at(x, z).id && at(x, z).s !== 1);
  const post = around(k[0], k[1], 3).find(([x, z, d]) => d >= 1 && !taken(x, z) && free(x, z, LOOSE) && roadAway(x, z) >= 2.5 && at(x, z).g === at(k[0], k[1]).g) || [k[0] + 1, k[1]];
  const e = { strada: [sx, height(sx, sz), sz], marciapiede: [k[0], height(k[0], k[1]), k[1]], palina: [post[0], height(post[0], post[1]), post[1]] };
  if (lift) e.ascensore = lift;
  out[id] = e;
}
fs.writeFileSync(path.join(dir, 'fermate.json'), '{\n' + Object.entries(out).map(([k, v]) => JSON.stringify(k) + ':' + JSON.stringify(v)).join(',\n') + '\n}\n');
console.log(Object.keys(out).length, 'stops; no room for a lift:', bad.join(' ') || 'none');
for (const id of METRO) if (out[id]?.ascensore) console.log(id, out[id].ascensore.join(' '), Math.round(Math.hypot(out[id].ascensore[0] - P['luogo_' + id][0], out[id].ascensore[2] - P['luogo_' + id][2])) + ' m');

// a place whose arrival point is now the lift shaft or the post of its stop: one arrives on the pavement of the stop instead
{
  const file = dir + path.sep;
  const stops = JSON.parse(fs.readFileSync(file + 'fermate.json', 'utf8'));
  let text = fs.readFileSync(file + 'luoghi.json', 'utf8');
  const { points } = JSON.parse(text);
  for (const [id, p] of Object.entries(points)) {
    if (!id.startsWith('luogo_')) continue;
    for (const s of Object.values(stops)) {
      const a = s.ascensore;
      const taken = a && Math.max(Math.abs(p[0] - a[0]), Math.abs(p[2] - a[2])) <= 1 || s.palina[0] === p[0] && s.palina[2] === p[2];
      if (taken) { text = text.replace(`"${id}":[${p}]`, `"${id}":[${s.marciapiede}]`); console.log(id, 'spostato sul marciapiede', s.marciapiede.join()); break; }
    }
  }
  fs.writeFileSync(file + 'luoghi.json', text);
}
