// The androni: the vaulted passages that join the closed courtyards of the real map to the street.
// The plan of the city has no such passage, so a palazzo whose only door looks at a courtyard could not be left.
// Reads the tiles, finds the pieces of open ground that do not touch the street and opens the best way through the buildings.
// Run from the root of the repository: node --max-old-space-size=9000 tools/citta/androni.mjs
import fs from 'node:fs'; import zlib from 'node:zlib';
const ROOT = 'src/features/world/main/resources/data/napuli/', DIR = ROOT + 'real_map/';
const tiles = fs.readdirSync(DIR).map(f => f.match(/^t_(-?\d+)_(-?\d+)\.gz$/)).filter(Boolean).map(m => [+m[1], +m[2]]);
const X0 = Math.min(...tiles.map(t => t[0])), Z0 = Math.min(...tiles.map(t => t[1])), W = (Math.max(...tiles.map(t => t[0])) - X0 + 1) * 1024, H = (Math.max(...tiles.map(t => t[1])) - Z0 + 1) * 1024, OX = X0 * 1024, OZ = Z0 * 1024;
const surf = new Uint8Array(W * H).fill(1), wall = new Uint8Array(W * H), id = new Int32Array(W * H), g = new Uint16Array(W * H), fronts = new Map(), shops = [], things = [];
const at = (x, z) => (z - OZ) * W + x - OX, X = i => i % W + OX, Z = i => Math.floor(i / W) + OZ;
const city = JSON.parse(zlib.gunzipSync(fs.readFileSync(DIR + 'city.gz')).toString());
const B = i => city.buildings[i - 1];                       // base, height, levels, colour, kind, style, name, use, stairX, stairZ, way
for (const [tx, tz] of tiles) {
  const b = zlib.gunzipSync(fs.readFileSync(DIR + 't_' + tx + '_' + tz + '.gz')); let o = 4; const len = b.readInt32BE(o), json = JSON.parse(b.subarray(8, 8 + len).toString()); o += 4 + len;
  const n = b.readInt32BE(o), pal = []; o += 4; for (let i = 0; i < n; i++, o += 4) pal.push(b.readInt32BE(o));
  for (const s of json.furniture) things.push([s[1], s[2]]); for (let k = b.readInt32BE(o), q = o + 4; k > 0; k--, q += 5) things.push([tx * 1024 + b.readUInt16BE(q), tz * 1024 + b.readUInt16BE(q + 2)]); o += 4 + b.readInt32BE(o) * 5;
  const C = 1 << 20; for (const s of json.shops) shops.push(s);
  for (let z = 0; z < 1024; z++) { const r = at(tx * 1024, tz * 1024 + z); for (let x = 0; x < 1024; x++) { const i = z << 10 | x, k = r + x; surf[k] = b[o + i]; g[k] = b[o + C + i] | b[o + 2 * C + i] << 8; id[k] = pal[b[o + 3 * C + i] | b[o + 4 * C + i] << 8]; wall[k] = b[o + 5 * C + i]; } }
  o += 8 * C; const count = b.readInt32BE(o); o += 4;
  for (let i = 0; i < count; i++) {
    const who = pal[b.readUInt16BE(o)], p = [2, 4, 6, 8].map(k => b.readInt16BE(o + k)), holes = b[o + 11]; o += 12;
    const f = { x: tx * 1024 + p[0] / 16, z: tz * 1024 + p[1] / 16, x2: tx * 1024 + p[2] / 16, z2: tz * 1024 + p[3] / 16, holes: [] };
    for (let k = 0; k < holes; k++, o += 4) f.holes.push([b.readUInt16BE(o + 1) / 16, b[o + 3] / 16]);
    f.L = Math.hypot(f.x2 - f.x, f.z2 - f.z); f.dx = (f.x2 - f.x) / f.L; f.dz = (f.z2 - f.z) / f.L; f.nx = f.dz; f.nz = -f.dx; f.key = f.x + ' ' + f.z;
    if (!fronts.has(who)) fronts.set(who, []); const l = fronts.get(who), same = l.find(q => q.key === f.key && Math.abs(q.L - f.L) < .1); if (!same) l.push(f);
  }
}

// ------------------------------------------------------------------ pieces of open ground
const comp = new Int32Array(W * H), size = [0], doors = [0], first = [0], SIDE = [[0, -1], [1, 0], [0, 1], [-1, 0]];
{
  const st = new Int32Array(9e7); let nc = 0;
  for (let s = 0; s < W * H; s++) { if (comp[s] || id[s] || surf[s] === 1 || surf[s] === 17) continue; nc++; let p = 0, n = 0; st[p++] = s; comp[s] = nc; while (p) { const i = st[--p], x = i % W; n++; for (const d of [1, -1, W, -W]) { const j = i + d; if (j < 0 || j >= W * H || d === 1 && x === W - 1 || d === -1 && !x || comp[j] || id[j] || surf[j] === 1 || surf[j] === 17 || Math.abs(g[j] - g[i]) > 1) continue; comp[j] = nc; st[p++] = j; } } size.push(n); doors.push(0); first.push(s); }
}
// trees, lamps, benches: a passage does not open against them
const taken = new Uint8Array(W * H); for (const [x, z] of things) taken[at(x, z)] = 1;
let main = 1; for (let i = 1; i < size.length; i++) if (size[i] > size[main]) main = i;
const looks = new Map();                                     // building -> the pieces its doors look at
for (let i = 0; i < W * H; i++) if ((wall[i] & 15) === 4 && id[i]) { const [dx, dz] = SIDE[wall[i] >> 4], c = comp[i + dx + dz * W]; if (!c) continue; doors[c]++; if (!looks.has(id[i])) looks.set(id[i], new Set()); looks.get(id[i]).add(c); }

// ------------------------------------------------------------------ where a passage cannot go
const busy = new Uint8Array(W * H);                          // 1 = never, 2 = not with side aisles
const block = (x1, z1, x2, z2, v) => { for (let z = z1; z <= z2; z++) for (let x = x1; x <= x2; x++) { const i = at(x, z); if (busy[i] !== 1) busy[i] = v; } };
const wells = (i) => { const b = B(i); if (b[10] === 1) { block(b[8] - 2, b[9] - 2, b[8] + 7, b[9] + 7, 2); block(b[8] - 1, b[9] - 1, b[8] + 6, b[9] + 6, 1); } else if (b[10] >= 2 && b[10] < 6) { block(b[8] - 3, b[9] - 3, b[8] + 3, b[9] + 3, 2); block(b[8] - 2, b[9] - 2, b[8] + 2, b[9] + 2, 1); } };
const seen = new Uint8Array(city.buildings.length + 1); for (let i = 0; i < W * H; i++) if (id[i] && !seen[id[i]]) { seen[id[i]] = 1; wells(id[i]); }
for (const s of shops) { const [dx, dz] = SIDE[s[3]], a = s[1] - dx * 9, c = s[2] - dz * 9, w = 5; block(Math.min(a, s[1]) - Math.abs(dz) * w, Math.min(c, s[2]) - Math.abs(dx) * w, Math.max(a, s[1]) + Math.abs(dz) * w, Math.max(c, s[2]) + Math.abs(dx) * w, 1); }
const places = JSON.parse(fs.readFileSync(DIR + 'luoghi.json'));
for (const u of Object.values(places.units)) if (u.storey === 0) { const w = u.size[0] * 7 - 1, d = u.size[1] * 7 - 1; block(u.at[0] - 4, u.at[2] - 4, u.at[0] + w + 3, u.at[2] + d + 3, 2); block(u.at[0] - 2, u.at[2] - 2, u.at[0] + w + 1, u.at[2] + d + 1, 1); }
// where one already walks indoors: the halls, the ways to the homes, the steps behind the doors
const hall = new Uint8Array(W * H); for (let i = 0; i < W * H; i++) if (wall[i] === 16) hall[i] = 1;
for (const u of Object.values(places.units)) for (let k = 1; k < u.path.length; k++) {
  const [ax, ay, az] = u.path[k - 1], [bx, by, bz] = u.path[k], n = Math.max(Math.abs(bx - ax), Math.abs(bz - az), 1);
  for (let e = 0; e <= n; e++) { const i = at(Math.round(ax + (bx - ax) * e / n), Math.round(az + (bz - az) * e / n)); if (id[i] && Math.min(ay, by) <= 62 + B(id[i])[0] + 2) hall[i] = 1; }
}
for (let i = 0; i < W * H; i++) if ((wall[i] & 15) === 4 && id[i]) {
  const [dx, dz] = SIDE[wall[i] >> 4], o = i + dx + dz * W; if (id[o]) continue; const rise = B(id[i])[0] - g[o]; if (!rise || rise > 5 || rise < -3) continue;
  for (let e = 0; e <= Math.abs(rise) + 1; e++) busy[i - (dx + dz * W) * e] = 1;
}
{ // the passages drawn by hand in the Quartieri keep their place
  const text = fs.readFileSync('src/features/world/main/java/dev/napuli/QuartieriPassages.java', 'utf8');
  for (const m of text.matchAll(/passage\(c,(-?\d+),(-?\d+),\d+,"([^"]+)"\)/g)) { let x = +m[1], z = +m[2]; for (const k of m[3]) { if ('E<'.includes(k)) x++; if (k === 'W') x--; if ('Nn'.includes(k)) z--; if ('Ss-'.includes(k)) z++; block(x - 2, z - 2, x + 2, z + 2, 1); } }
}
const plain = i => { const b = B(id[i]); return b[4] === 0 && !b[5] && b[1] >= 4; };
const gf = b => b[1] >= 9 ? 5 : 3;

// ------------------------------------------------------------------ one passage
const wanted = new Set(); const why = {};
for (let c = 1; c < size.length; c++) if (c !== main && doors[c] && size[c] >= 60) wanted.add(c);
for (const cs of looks.values()) if (!cs.has(main)) for (const c of cs) wanted.add(c);
for (const u of Object.values(places.units)) wanted.add(comp[at(u.path[0][0], u.path[0][2])]);
for (const s of shops) wanted.add(comp[at(s[1], s[2])]);
for (const s of Object.values(places.shops)) wanted.add(comp[at(s.street[0], s.street[2])]);
for (const p of Object.values(places.points)) wanted.add(comp[at(p[0], p[2])]);
wanted.delete(main); wanted.delete(0);
const joined = new Uint8Array(size.length); joined[main] = 1;
const cells = new Map(); // of each wanted piece
for (let i = 0; i < W * H; i++) if (comp[i] && wanted.has(comp[i])) { if (!cells.has(comp[i])) cells.set(comp[i], []); cells.get(comp[i]).push(i); }

/** the place of the arch on the façade, or null */
function arch(who, cx, cz, nx, nz, half) {
  let best = null, bd = 1.7;
  for (const f of fronts.get(who) || []) {
    if (f.nx * nx + f.nz * nz < .72 || f.L < half * 2 + .7) continue;
    // along the axis of the passage, not to the nearest point: a slanted wall is met further on
    const t = ((f.x - cx) * f.nx + (f.z - cz) * f.nz) / (nx * f.nx + nz * f.nz), px = cx + nx * t, pz = cz + nz * t, s = (px - f.x) * f.dx + (pz - f.z) * f.dz;
    if (Math.abs(t) > 2.2 || s < half + .3 || s > f.L - half - .3 || f.holes.some(h => Math.abs(h[0] - s) < h[1] + half + .5)) continue;
    if (Math.abs(t) < bd + .5) { bd = Math.abs(t); best = { f, s }; }
  }
  return best;
}
const air = (p, y) => { const b = B(id[p.i]); return y + 4 < b[0] || y <= b[0] + gf(b) - 4; };
/** heights along the way: as close as possible to the floors of the buildings, never a step at a turn; null when there is no room */
function profile(path, g0, g1, strict) {
  const lo = Math.min(g0, g1, ...path.map(p => B(id[p.i])[0])) - 1, hi = Math.max(g0, g1, ...path.map(p => B(id[p.i])[0])) + 1, n = hi - lo + 1;
  let cost = new Array(n).fill(Infinity); cost[g0 - lo] = 0; const back = [];
  for (let k = 0; k < path.length; k++) {
    const b = B(id[path[k].i]), lim = gf(b) === 5 ? b[0] + 1 : b[0], next = new Array(n).fill(Infinity), from = new Array(n).fill(-1), flat = k > 0 && path[k].d !== path[k - 1].d || k + 1 < path.length && path[k + 1].d !== path[k].d;
    for (let h = 0; h < n; h++) { const y = h + lo; if (y > lim) continue; if (path[k].hall && y !== b[0]) continue;
      for (const q of flat ? [0] : [0, -1, 1]) { const p = h - q; if (p < 0 || p >= n || strict && k === 0 && q === -1) continue;
        // the lower of two steps needs three metres of air
        if (q === 1 && k > 0 && !air(path[k - 1], y - 1) || q === -1 && !air(path[k], y + (k ? 0 : 1))) continue; const c = cost[p] + (q ? .6 : 0) + Math.abs(y - b[0]); if (c < next[h]) { next[h] = c; from[h] = p; } } }
    back.push(from); cost = next;
  }
  if (cost[g1 - lo] === Infinity) return null;
  const out = []; let h = g1 - lo; for (let k = path.length - 1; k >= 0; k--) { out[k] = h + lo; h = back[k][h]; } return out;
}
class Heap { constructor() { this.a = []; } push(k, v) { const a = this.a; a.push([k, v]); let i = a.length - 1; while (i) { const p = i - 1 >> 1; if (a[p][0] <= a[i][0]) break; [a[p], a[i]] = [a[i], a[p]]; i = p; } } pop() { const a = this.a, r = a[0], l = a.pop(); if (a.length) { a[0] = l; let i = 0; for (;;) { let c = i * 2 + 1; if (c >= a.length) break; if (c + 1 < a.length && a[c + 1][0] < a[c][0]) c++; if (a[i][0] <= a[c][0]) break; [a[c], a[i]] = [a[i], a[c]]; i = c; } } return r; } }

function way(c, w, reach) {
  const ok = i => { if (!id[i]) return true; if (!plain(i) || busy[i] === 1 || w && busy[i] === 2) return false; return true; };
  const wide = new Map(), room = i => { let v = wide.get(i); if (v !== undefined) return v; v = id[i] !== 0; for (let a = -w; a <= w && v; a++) for (let b = -w; b <= w && v; b++) v = ok(i + a * W + b); wide.set(i, v); return v; };
  const half = w ? 1.25 : .7, heap = new Heap(), dist = new Map(), from = new Map(), STEP = SIDE.map(([a, b]) => a + b * W);
  for (const i of cells.get(c)) for (let d = 0; d < 4; d++) { const j = i + STEP[d]; if (!id[j] || !room(j) || !(wall[j] & 15) || taken[i] || taken[i - STEP[d]]) continue;
    const a = arch(id[j], X(j) + .5, Z(j) + .5, -SIDE[d][0], -SIDE[d][1], half); if (!a) continue; const k = j * 4 + d; dist.set(k, 1); from.set(k, { start: i, a }); heap.push(1, k); }
  let tries = 0;
  while (heap.a.length) {
    const [q, k] = heap.pop(); if (q > dist.get(k)) continue; if (q > reach) return null; const i = Math.floor(k / 4), d = k % 4;
    const o = i + STEP[d];
    if (!id[o]) {
      const to = comp[o]; if (!to || !joined[to] || taken[o] || taken[o + STEP[d]]) continue; if (![2, 3].every(e => comp[o + STEP[d] * (e - 1)] === to)) continue;
      const a = arch(id[i], X(i) + .5, Z(i) + .5, SIDE[d][0], SIDE[d][1], half); if (!a) continue;
      const path = []; let e = k, s; for (;;) { const f = from.get(e), c2 = Math.floor(e / 4); let walk = false; for (let u = -w - 1; u <= w + 1; u++) for (let v = -w - 1; v <= w + 1; v++) if (hall[c2 + u * W + v]) walk = true; path.unshift({ i: c2, d: e % 4, hall: walk }); if (typeof f !== 'number') { s = f; break; } e = f; }
      if (path.length < 2) continue;
      const y = profile(path, g[s.start], g[o], true) || profile(path, g[s.start], g[o], false); if (!y) { if (++tries > 400) return null; continue; }
      return { path, y, w, start: s.a, end: a, g0: g[s.start], g1: g[o], who0: id[path[0].i], who1: id[i], half };
    }
    for (let e = 0; e < 4; e++) { if (e === (d + 2) % 4) continue; const j = i + STEP[e]; if (e !== d && (wall[i] & 15 || !id[j])) continue; if (id[j] && !room(j)) continue; if (!id[j]) continue;
      const n = q + 1 + (e !== d ? 7 : 0) + (wall[j] === 16 ? .5 : 0), m = j * 4 + e; if (n < (dist.get(m) ?? Infinity)) { dist.set(m, n); from.set(m, k); heap.push(n, m); } }
  }
  return null;
}

const out = []; let left = [...wanted].filter(c => !joined[c]); console.log('pieces to join', left.length);
for (const [w, reach] of [[1, 34], [1, 60], [0, 40], [1, 90], [0, 90]]) for (let again = true; again;) {
  again = false; const rest = [];
  for (const c of left) {
    const p = way(c, w, reach); if (!p) { rest.push(c); continue; }
    joined[c] = 1; again = true; p.yard = c; out.push(p); const mark = (a, r) => a.f.holes.push([a.s, r]); mark(p.start, p.half); mark(p.end, p.half);
    for (const q of p.path) block(X(q.i) - 2 - w, Z(q.i) - 2 - w, X(q.i) + 2 + w, Z(q.i) + 2 + w, 1);
  }
  left = rest; console.log('width', w ? 3 : 1, 'reach', reach, 'passages', out.length, 'left', left.length);
}
const NAME = 'NESW', key = a => [Math.round(a.f.x * 16), Math.round(a.f.z * 16), Math.round(a.s * 16), 0];
const box = c => { const l = cells.get(c); let a = Infinity, b = Infinity, d = -Infinity, e = -Infinity; for (const i of l) { a = Math.min(a, X(i)); d = Math.max(d, X(i)); b = Math.min(b, Z(i)); e = Math.max(e, Z(i)); } return [a, b, d, e, l.length]; };
const text = out.map(p => { const c = p.path, a = key(p.start), b = key(p.end); a[3] = p.who0; b[3] = p.who1; return JSON.stringify([X(c[0].i), Z(c[0].i), p.g0, p.w, c.map(q => NAME[q.d]).join(''), p.y.map((y, k) => '-=+'[y - (k ? p.y[k - 1] : p.g0) + 1]).join(''), a, b, box(p.yard)]); });
fs.writeFileSync(ROOT + 'androni.json', '[' + text.join(',\n') + ']\n');
let lost = 0; for (const cs of looks.values()) if (![...cs].some(c => joined[c])) lost++;
console.log('written', out.length, 'buildings still cut off', lost, 'longest', Math.max(...out.map(p => p.path.length)), 'with steps', out.filter(p => new Set(p.y).size > 1).length);
for (const [k, u] of Object.entries(places.units)) { const c = comp[at(u.path[0][0], u.path[0][2])]; if (!joined[c]) console.log('unit still closed', k, u.path[0], size[c]); }
console.log('left', left.sort((a, b) => size[b] - size[a]).slice(0, 25).map(c => size[c] + '@' + X(first[c]) + ',' + Z(first[c]) + ' d' + doors[c]).join('  '));
