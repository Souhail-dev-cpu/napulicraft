// Where passengers and tourists walk: shortest ways over the real ground, away from walls and water, checked cell by cell.
// node tools/viaggi/passeggiate.mjs   (after rotte.mjs)
import fs from 'fs'; import zlib from 'zlib';
const dir = 'src/features/world/main/resources/data/napuli/real_map/', cache = {};
function tile(tx, tz) {
  const k = tx + '_' + tz; if (k in cache) return cache[k]; const f = dir + 't_' + k + '.gz'; if (!fs.existsSync(f)) return cache[k] = null;
  const b = zlib.gunzipSync(fs.readFileSync(f)); let o = 4; o += 4 + b.readInt32BE(o); const n = b.readInt32BE(o); o += 4; const pal = []; for (let i = 0; i < n; i++) { pal.push(b.readInt32BE(o)); o += 4; } o += 4 + b.readInt32BE(o) * 5;
  const g = () => { const s = b.subarray(o, o + (1 << 20)); o += 1 << 20; return s; }; return cache[k] = { pal, surface: g(), low: g(), high: g(), idLow: g(), idHigh: g() };
}
const cell = (x, z) => { const t = tile(x >> 10, z >> 10); if (!t) return { s: 1, g: 0, id: 0 }; const i = (z & 1023) << 10 | x & 1023; return { s: t.surface[i], g: t.low[i] | t.high[i] << 8, id: t.pal[t.idLow[i] | t.idHigh[i] << 8] }; };
const free = (x, z) => { const c = cell(x, z); return !c.id && c.s !== 1; };
const room = new Map(), clear = (x, z) => { const k = x + ',' + z; if (room.has(k)) return room.get(k); let r = 0; const g = cell(x, z).g; if (free(x, z)) for (r = 1; r < 4; r++) { let ok = true; for (let a = -r; ok && a <= r; a++) for (const [p, q] of [[a, -r], [a, r], [-r, a], [r, a]]) if (!free(x + p, z + q) || Math.abs(cell(x + p, z + q).g - g) > r) { ok = false; break; } if (!ok) break; } room.set(k, r); return r; };
class Heap { a = []; push(v) { const a = this.a; a.push(v); let i = a.length - 1; while (i && a[i >> 1 ? (i - 1) >> 1 : 0][0] > a[i][0]) { const p = (i - 1) >> 1; [a[p], a[i]] = [a[i], a[p]]; i = p; } } pop() { const a = this.a, t = a[0], l = a.pop(); if (a.length) { a[0] = l; for (let i = 0; ;) { let c = 2 * i + 1; if (c >= a.length) break; if (c + 1 < a.length && a[c + 1][0] < a[c][0]) c++; if (a[c][0] >= a[i][0]) break; [a[c], a[i]] = [a[i], a[c]]; i = c; } } return t; } }
function near(p, r = 6) { let best = null, d = 1e9; for (let a = -r; a <= r; a++) for (let b = -r; b <= r; b++) { const x = Math.floor(p[0]) + a, z = Math.floor(p[1]) + b, h = Math.hypot(a, b) - clear(x, z); if (clear(x, z) && h < d) { d = h; best = [x, z]; } } return best; }
function way(from, to, limit = 3e6) {
  const s = near(from), e = near(to); if (!s || !e) return null; const key = (x, z) => x + ',' + z, g = new Map([[key(...s), 0]]), back = new Map(), q = new Heap(); q.push([0, ...s]); let n = 0;
  while (q.a.length && n++ < limit) {
    const [, x, z] = q.pop(); if (x === e[0] && z === e[1]) { const p = [[x, z]]; let k = key(x, z); while (back.has(k)) { const b = back.get(k); p.unshift(b); k = key(...b); } return p; }
    const here = g.get(key(x, z)), y = cell(x, z).g;
    for (const [a, b] of [[1, 0], [-1, 0], [0, 1], [0, -1], [1, 1], [1, -1], [-1, 1], [-1, -1]]) { const X = x + a, Z = z + b, c = clear(X, Z); if (!c || Math.abs(cell(X, Z).g - y) > 1 || a && b && (!free(x + a, z) || !free(x, z + b))) continue; const cost = here + Math.hypot(a, b) * [0, 4, 1.6, 1.1, 1][c], k = key(X, Z); if (cost < (g.get(k) ?? 1e9)) { g.set(k, cost); back.set(k, [x, z]); q.push([cost + Math.hypot(X - e[0], Z - e[1]), X, Z]); } }
  } return null;
}
const straight = (a, b) => { const n = Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) * 2); let y = cell(...a).g; for (let i = 0; i <= n; i++) { const x = Math.round(a[0] + (b[0] - a[0]) * i / n), z = Math.round(a[1] + (b[1] - a[1]) * i / n), c = cell(x, z); if (clear(x, z) < 2 || Math.abs(c.g - y) > 1) return false; y = c.g; } return true; };
const pull = p => { const o = [p[0]]; for (let i = 0; i < p.length - 1;) { let j = Math.min(p.length - 1, i + 60); while (j > i + 1 && !straight(p[i], p[j])) j--; o.push(p[j]); i = j; } return o; };
const length = p => p.reduce((l, q, i) => i ? l + Math.hypot(q[0] - p[i - 1][0], q[1] - p[i - 1][1]) : 0, 0);
const V = JSON.parse(fs.readFileSync('src/features/viaggi/main/resources/data/napuli/viaggi.json')), P = JSON.parse(fs.readFileSync(dir + 'luoghi.json')).points, xz = id => [P[id][0], P[id][2]];
const local = (b, x, z) => { const y = b[3] * Math.PI / 180, f = [-Math.sin(y), Math.cos(y)], r = [-f[1], f[0]]; return [b[0] - f[0] * z + r[0] * x, b[2] - f[1] * z + r[1] * x]; }, berth = id => V.voyages.find(v => v.id === id).berth;
const walks = {}, sights = [], add = (id, ...stops) => { let all = []; for (let i = 1; i < stops.length; i++) { const p = way(stops[i - 1], stops[i]); if (!p) { console.log('NO WAY', id, stops[i - 1], stops[i]); process.exitCode = 1; return; } all = all.concat(pull(p).slice(all.length ? 1 : 0)); } walks[id] = all; console.log(id, 'length', Math.round(length(all)), 'corners', all.length, JSON.stringify(all[0]), JSON.stringify(all.at(-1))); };
if (process.argv[2] === 'mappa') { const [, , , x0, z0, w, h, st] = process.argv.map(Number); for (let z = z0; z < z0 + h; z += st) { let l = ''; for (let x = x0; x < x0 + w; x += st) { const c = cell(x, z); l += c.id ? '#' : c.s === 1 ? '~' : 'abcdefghijklmnopqrstuvwxyz'[c.s]; } console.log(String(z).padStart(6), l); } process.exit(); }
// from the foot of each gangway to the doors of the terminal and on into town
const N = local(berth('sirena'), -26, 20), S = local(berth('regina'), 26, 20);
add('sirena', N, [830, -322], [794, -303]); add('regina', S, [840, -196], [796, -214]);
add('sirena_citta', N, [800, -330], [780, -290], [560, -262]); add('regina_citta', S, [840, -196], [796, -214], [560, -262]);
add('stazione_piazza', [560, -262], xz('luogo_municipio')); add('aliscafo', local(berth('aliscafo0'), -7, 3), [505, -160], [512, -207]); add('aliscafo_citta', local(berth('aliscafo0'), -7, 3), [540, -262], xz('luogo_municipio'));
add('partenope', local(berth('partenope'), 0, 41), [560, -262]);
add('piazza_castello', xz('luogo_municipio'), xz('luogo_castel_nuovo')); add('municipio_plebiscito', xz('luogo_municipio'), xz('luogo_teatro_san_carlo'), xz('luogo_plebiscito')); add('lungomare', xz('luogo_castel_ovo'), [-300, 655], xz('luogo_vittoria'));
add('aeroporto', [2885, -4660], [2826, -4657], [2796, -4637]); add('aeroporto_taxi', [2850, -4661], [2915, -4653]);
if (process.argv[2]) for (const a of process.argv.slice(2)) { const [id, x, z, u, v] = a.split(','); add(id, [+x, +z], [+u, +v]); }
// three places to stand about each sight
for (const id of ['plebiscito', 'teatro_san_carlo', 'municipio', 'castel_nuovo', 'castel_ovo', 'duomo', 'mann', 'san_martino', 'santelmo', 'dante', 'villa_comunale', 'capodimonte', 'virgiliano', 'marechiaro', 'donnanna', 'mergellina', 'martiri', 'capuana', 'floridiana', 'sanita', 'maradona', 'pietrarsa', 'nisida']) {
  const c = near(xz('luogo_' + id), 10); if (!c) { console.log('no room at', id); continue; } const pts = [c];
  for (let k = 0; k < 2; k++) { let best = null, score = -1; for (let a = 0; a < 48; a++) for (const r of [12, 17, 22]) { const q = [Math.round(c[0] + r * Math.cos(a * Math.PI / 24)), Math.round(c[1] + r * Math.sin(a * Math.PI / 24))]; if (clear(...q) < 3 || !straight(pts.at(-1), q) || !straight(q, c)) continue; const d = Math.min(...pts.map(p => Math.hypot(p[0] - q[0], p[1] - q[1]))) + r * .2; if (d > score) { score = d; best = q; } } if (best) pts.push(best); }
  sights.push({ id, at: pts }); if (pts.length < 3) console.log('few places at', id, pts.length);
}
fs.writeFileSync('src/features/viaggi/main/resources/data/napuli/passeggiate.json', JSON.stringify({ walks, sights })); console.log('written', sights.length, 'sights');
